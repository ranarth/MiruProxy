package com.ranarth.miruproxy.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val MAX_BODY = 4 * 1024 * 1024
private const val MAX_HEADER_LINE = 16 * 1024

/** Alasan port aktif terpilih saat Automatic Port Selection bekerja. */
enum class PortBindReason { PREFERRED, FALLBACK_RANGE, EPHEMERAL, MANUAL_STRICT }

data class BoundPort(val port: Int, val reason: PortBindReason)

/** Rentang cadangan bila port pilihan sedang dipakai proses lain. */
val PORT_FALLBACK_RANGE: IntRange = 8788..8799

/**
 * HTTP server kecil. Mode local hanya loopback; mode lan bisa dijangkau satu jaringan Wi-Fi.
 * Semua endpoint selain /health wajib token. Request tetap diproses walau klien putus.
 */
class ProxyServer(private val engine: RequestEngine, private val config: () -> AppConfig, private val token: () -> String) {
    private var server: ServerSocket? = null
    private var pool: ThreadPoolExecutor? = null

    val port: Int get() = server?.localPort ?: -1

    /** Alasan port aktif terpilih; null bila server berhenti. */
    @Volatile var bindReason: PortBindReason? = null
        private set

    private var host = ""
    private var boundPreferred = -1
    private var boundAuto = false

    @Synchronized fun isRunning(bindHost: String, bindPort: Int) = server?.isClosed == false && host == bindHost && port == bindPort

    /** true bila server sudah berjalan dengan konfigurasi port yang sama persis. */
    @Synchronized fun isRunningFor(bindHost: String, preferredPort: Int, autoPortSelection: Boolean) =
        server?.isClosed == false && host == bindHost && boundPreferred == preferredPort && boundAuto == autoPortSelection

    /**
     * Mengikat socket langsung (tanpa cek-lalu-buka-ulang, jadi tidak ada celah TOCTOU):
     * port pilihan -> [PORT_FALLBACK_RANGE] -> ephemeral pilihan OS.
     * Bila [autoPortSelection] mati, port pilihan wajib bebas atau gagal.
     * [bindHost] berasal dari [resolveEndpoint]: loopback (mode local) atau 0.0.0.0 (mode lan).
     */
    @Synchronized fun start(preferredPort: Int, bindHost: String, autoPortSelection: Boolean): BoundPort {
        require(isValidPort(preferredPort)) { "Port must be 1024-65535" }
        stop()
        val candidates: List<Pair<Int, PortBindReason>> = if (!autoPortSelection) {
            listOf(preferredPort to PortBindReason.MANUAL_STRICT)
        } else {
            listOf(preferredPort to PortBindReason.PREFERRED) +
                PORT_FALLBACK_RANGE.filter { it != preferredPort }.map { it to PortBindReason.FALLBACK_RANGE } +
                (0 to PortBindReason.EPHEMERAL)
        }
        var lastError: IOException? = null
        for ((candidate, reason) in candidates) {
            val socket = tryBind(candidate, bindHost) { lastError = it } ?: continue
            host = bindHost
            boundPreferred = preferredPort
            boundAuto = autoPortSelection
            bindReason = reason
            serve(socket)
            return BoundPort(socket.localPort, reason)
        }
        throw IOException(
            if (autoPortSelection) "Could not bind preferred, fallback, or ephemeral port"
            else "Port $preferredPort is already in use",
            lastError,
        )
    }

    /** Port 0 = ephemeral (dipakai test); selain itu ikat persis port tersebut. */
    @Synchronized fun start(port: Int, bindHost: String): Int {
        stop()
        val socket = ServerSocket(port, 50, InetAddress.getByName(bindHost))
        host = bindHost
        boundPreferred = port
        boundAuto = false
        bindReason = if (port == 0) PortBindReason.EPHEMERAL else PortBindReason.MANUAL_STRICT
        serve(socket)
        return socket.localPort
    }

    private fun tryBind(port: Int, bindHost: String, onError: (IOException) -> Unit): ServerSocket? {
        val socket = ServerSocket()
        return try {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(InetAddress.getByName(bindHost), port), 50)
            socket
        } catch (e: IOException) {
            onError(e)
            runCatching { socket.close() }
            null
        }
    }

    private fun serve(socket: ServerSocket) {
        val workers = ThreadPoolExecutor(8, 8, 30, TimeUnit.SECONDS, LinkedBlockingQueue(32)).apply { allowCoreThreadTimeOut(true) }
        server = socket
        pool = workers
        thread(name = "miru-accept", isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: continue
                runCatching { workers.execute { handle(client) } }.onFailure { client.close() }
            }
        }
    }

    @Synchronized fun stop() {
        runCatching { server?.close() }
        pool?.shutdown()
        server = null
        pool = null
        bindReason = null
        boundPreferred = -1
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString("ISO-8859-1")
            if (b == '\n'.code) return out.toString("ISO-8859-1").trimEnd('\r')
            require(out.size() < MAX_HEADER_LINE) { "Header terlalu panjang" }
            out.write(b)
        }
    }

    private fun readExactly(input: InputStream, size: Int): ByteArray {
        val data = ByteArray(size)
        var read = 0
        while (read < size) {
            val n = input.read(data, read, size - read)
            require(n >= 0) { "Body terpotong" }
            read += n
        }
        return data
    }

    private fun readBody(input: InputStream, headers: Map<String, String>): String {
        if (headers["transfer-encoding"]?.lowercase() == "chunked") {
            val body = ByteArrayOutputStream()
            while (true) {
                val size = readLine(input)!!.substringBefore(';').trim().toInt(16)
                if (size == 0) break
                require(size in 1..MAX_BODY - body.size()) { "Body terlalu besar" }
                body.write(readExactly(input, size))
                readLine(input)
            }
            return body.toString("UTF-8")
        }
        val length = headers["content-length"]?.toInt() ?: 0
        require(length in 0..MAX_BODY) { "Body terlalu besar" }
        return readExactly(input, length).toString(Charsets.UTF_8)
    }

    private fun handle(client: Socket) {
        client.use { socket ->
            runCatching {
                socket.soTimeout = 15_000
                val input = BufferedInputStream(socket.getInputStream())
                val requestLine = readLine(input)?.split(' ') ?: return
                val method = requestLine[0]
                val path = requestLine.getOrElse(1) { "/" }.substringBefore('?').replace(Regex("/+"), "/").trimEnd('/').ifEmpty { "/" }
                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    require(headers.size < 100)
                    headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':', "").trim()
                }

                fun reply(status: Int, body: String, type: String = "application/json; charset=utf-8") {
                    val bytes = body.toByteArray()
                    val out = socket.getOutputStream()
                    out.write(("HTTP/1.1 $status ${if (status < 400) "OK" else "Error"}\r\nContent-Type: $type\r\n" +
                        "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                    out.write(bytes)
                    out.flush()
                }

                if (method == "GET" && (path == "/" || path == "/health")) return reply(200, "{\"ok\":true}")
                val expected = "Bearer ${token()}".toByteArray()
                if (!MessageDigest.isEqual(expected, (headers["authorization"] ?: "").toByteArray())) {
                    return reply(401, errorJson("Missing or wrong MiruProxy token"))
                }
                if (method == "GET" && (path == "/v1/models" || path == "/models")) {
                    val models = (listOf("miruproxy") + config().route.chain().map { it.model }).distinct()
                    val data = JsonArray().apply { models.forEach { id -> add(JsonObject().apply { addProperty("id", id); addProperty("object", "model") }) } }
                    return reply(200, JsonObject().apply { addProperty("object", "list"); add("data", data) }.toString())
                }
                if (method == "POST" && (path == "/v1/chat/completions" || path == "/chat/completions")) {
                    if (headers["expect"]?.lowercase() == "100-continue") socket.getOutputStream().write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
                    val payload = runCatching {
                        JsonParser.parseString(readBody(input, headers)).asJsonObject.also { require(it.getAsJsonArray("messages") != null) }
                    }.getOrNull() ?: return reply(400, errorJson("Invalid JSON body"))
                    val stream = payload.get("stream")?.asBoolean == true
                    val result = engine.execute(payload, "proxy")
                    return if (stream && result.status == 200) reply(200, asSse(result.body), "text/event-stream") else reply(result.status, result.body)
                }
                reply(404, errorJson("Unknown path: $method $path"))
            }
        }
    }

    /** Upstream selalu non-stream; klien yang meminta stream menerima satu potongan SSE. */
    private fun asSse(body: String): String {
        val root = JsonParser.parseString(body).asJsonObject
        root.addProperty("object", "chat.completion.chunk")
        root.getAsJsonArray("choices").forEach { c ->
            val o = c.asJsonObject
            o.add("delta", o.remove("message"))
        }
        return "data: $root\n\ndata: [DONE]\n\n"
    }
}
