package com.ranarth.miruproxy.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
)

data class HttpResponse(val status: Int, val body: String)

class CancelledException : IOException("Request dibatalkan")

/** Pembatalan yang benar-benar memutus koneksi yang sedang berjalan. */
class CancelToken {
    @Volatile var isCancelled = false
        private set
    private val hooks = mutableListOf<() -> Unit>()

    fun cancel() {
        val run = synchronized(hooks) { isCancelled = true; hooks.toList().also { hooks.clear() } }
        run.forEach { it() }
    }

    fun onCancel(hook: () -> Unit): () -> Unit {
        synchronized(hooks) { if (!isCancelled) { hooks.add(hook); return { synchronized(hooks) { hooks.remove(hook) } } } }
        hook()
        return {}
    }
}

fun interface Transport {
    /** [timeoutMs] adalah batas total satu percobaan, bukan hanya batas baca. */
    fun send(request: HttpRequest, timeoutMs: Long, cancel: CancelToken?): HttpResponse
}

class UrlConnectionTransport : Transport {
    private val watchdog = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "miru-timeout").apply { isDaemon = true } }

    override fun send(request: HttpRequest, timeoutMs: Long, cancel: CancelToken?): HttpResponse {
        if (cancel?.isCancelled == true) throw CancelledException()
        val conn = URL(request.url).openConnection() as HttpURLConnection
        val timedOut = java.util.concurrent.atomic.AtomicBoolean()
        val timer = watchdog.schedule({ timedOut.set(true); conn.disconnect() }, timeoutMs, TimeUnit.MILLISECONDS)
        val unhook = cancel?.onCancel { conn.disconnect() }
        try {
            conn.requestMethod = request.method
            conn.connectTimeout = minOf(timeoutMs, 15_000L).toInt()
            conn.readTimeout = timeoutMs.toInt()
            conn.instanceFollowRedirects = false // jangan teruskan Authorization ke host lain
            request.headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            request.body?.let { body ->
                val bytes = body.toByteArray()
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (cancel?.isCancelled == true) throw CancelledException()
            if (timedOut.get()) throw SocketTimeoutException("timeout")
            return HttpResponse(status, text)
        } catch (e: Exception) {
            if (cancel?.isCancelled == true) throw CancelledException()
            if (timedOut.get()) throw SocketTimeoutException("timeout")
            throw e
        } finally {
            timer.cancel(false)
            unhook?.invoke()
        }
    }
}
