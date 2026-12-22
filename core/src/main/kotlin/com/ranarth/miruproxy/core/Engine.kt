package com.ranarth.miruproxy.core

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

data class EngineResult(val status: Int, val body: String, val log: LogEntry)

private data class ChunkResult(
    val ok: Boolean,
    val status: Int,
    val body: String,
    val ref: ModelRef? = null,
    /** Isi JSON yang sudah dibersihkan, dipakai untuk menggabungkan chunk. */
    val data: JsonElement? = null,
    val cache: String = "OFF",
    val attempts: List<Attempt> = emptyList(),
    val timedOut: Boolean = false,
)

private data class Inspection(val usable: Boolean, val data: JsonElement?, val info: String, val body: String)

/** Request handler + fallback manager, diadaptasi dari gemini-proxy.mjs. */
class RequestEngine(
    private val transport: Transport,
    private val cache: CacheManager,
    private val logs: LogStore,
    private val config: () -> AppConfig,
    private val now: () -> Long = System::currentTimeMillis,
    private val usageCounter: UsageCounter = UsageCounter(null),
) {
    private val cooldownUntil = ConcurrentHashMap<String, Long>()
    private val rateLimitedUntil = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<ChunkResult>>()
    private val chunkPool = Executors.newFixedThreadPool(4) { r -> Thread(r, "miru-chunk").apply { isDaemon = true } }

    fun execute(payload: JsonObject, source: String, cancel: CancelToken? = null): EngineResult {
        val start = now()
        val snapshot = config()
        val chunks = split(payload, snapshot.route.chunkMax)
        val secrets = snapshot.keys.map { it.secret }
        fun safe(text: String) = redact(text, secrets).take(8000)

        val raw = payload.toString()
        val base = LogEntry(
            id = UUID.randomUUID().toString(), timestamp = start, source = source, outcome = Outcome.RUNNING,
            chunks = chunks?.size ?: 1, bytes = raw.toByteArray().size, slot = sha256(raw).take(16), request = safe(raw),
        )
        logs.upsert(base)
        // Dipanggil dari beberapa thread chunk, jadi disinkronkan.
        val live = mutableListOf<Attempt>()
        val report: (Attempt) -> Unit = { a ->
            synchronized(live) { live.add(a.copy(detail = safe(a.detail))); logs.upsert(base.copy(attempts = live.toList())) }
        }

        val results: List<ChunkResult> = if (chunks == null) {
            listOf(runOrJoin(snapshot, payload, emptyList(), "", cancel, report))
        } else {
            chunks.mapIndexed { i, (sub, ids) ->
                chunkPool.submit<ChunkResult> { runOrJoin(snapshot, sub, ids, "${i + 1}/${chunks.size}", cancel, report) }
            }.map { it.get() }
        }

        val failed = results.firstOrNull { !it.ok }
        val status = failed?.status ?: 200
        val body = when {
            failed != null -> failed.body
            chunks == null -> results[0].body
            else -> merge(results, payload)
        }

        val attempts = results.flatMap { it.attempts }
        val used = (failed ?: results.first()).ref ?: snapshot.route.primary
        val key = used?.let { snapshot.key(it.keyId) }
        val usage = if (failed == null) usageOf(body) else null
        val hits = results.count { it.cache == "HIT" }
        val log = base.copy(
            provider = key?.provider?.label ?: "-",
            model = used?.model ?: "-",
            keyLabel = key?.let { "${it.identifier} (${it.masked})" } ?: "-",
            outcome = when {
                failed == null -> Outcome.SUCCESS
                cancel?.isCancelled == true -> Outcome.CANCELLED
                failed.timedOut -> Outcome.TIMEOUT
                else -> Outcome.FAILED
            },
            httpStatus = status,
            durationMs = now() - start,
            promptTokens = usage?.first,
            completionTokens = usage?.second,
            cache = when {
                !snapshot.route.cacheEnabled -> "OFF"
                hits == results.size -> "HIT"
                hits > 0 -> "PARTIAL"
                results.any { it.cache == "JOIN" } -> "JOIN"
                else -> "MISS"
            },
            fallbackUsed = results.any { it.ref != null && it.ref != snapshot.route.primary && it.ok },
            chunks = results.size,
            attempts = attempts.map { it.copy(detail = safe(it.detail)) },
            out = if (failed == null) describeOutput(body) else "",
            usage = usageCounter.snapshot(),
            response = safe(body),
            error = if (failed == null) "" else safe(errorMessage(failed.body)),
        )
        logs.upsert(log)
        return EngineResult(status, body, log)
    }

    /** "7(obj)" untuk objek JSON, angka untuk daftar terjemahan, kosong untuk teks biasa. */
    private fun describeOutput(body: String): String = runCatching {
        val content = JsonParser.parseString(body).asJsonObject.getAsJsonArray("choices")[0].asJsonObject
            .getAsJsonObject("message").get("content").asString
        val json = JsonParser.parseString(content).asJsonObject
        json.get("translations")?.takeIf { it.isJsonArray }?.asJsonArray?.size()?.toString() ?: "${json.size()}(obj)"
    }.getOrDefault("")

    private fun cacheKey(cfg: AppConfig, payload: JsonObject): String {
        val routes = cfg.route.chain().joinToString("\n") { ref ->
            val k = cfg.key(ref.keyId)
            "${ref.id}|${k?.provider}|${k?.effectiveBaseUrl}|${k?.advanced}"
        }
        // Nama model dari klien diabaikan (proxy selalu memakai rute aktif).
        val params = payload.deepCopy().apply { remove("model"); remove("stream") }
        return sha256("$routes\n$params")
    }

    private fun runOrJoin(cfg: AppConfig, payload: JsonObject, ids: List<String>, chunk: String, cancel: CancelToken?, report: (Attempt) -> Unit): ChunkResult {
        if (!cfg.route.cacheEnabled) return runChain(cfg, payload, ids, chunk, cancel, report)
        val key = cacheKey(cfg, payload)
        cache.get(key, cfg.route.cacheTtlHours)?.let { e ->
            val ref = cfg.route.chain().firstOrNull { it.id == e.model }
            return ChunkResult(true, 200, e.body, ref, inspect(e.body, ids, wantsJson(payload)).data, "HIT",
                listOf(Attempt(model = ref?.model ?: "", outcome = "CACHE", status = 200, chunk = chunk, at = now()).also(report)))
        }
        // Request yang bisa dibatalkan tidak dibagi, agar pembatalan tidak menimpa klien lain.
        if (cancel != null) return runAndStore(cfg, payload, ids, chunk, cancel, key, report)

        val mine = CompletableFuture<ChunkResult>()
        val existing = inFlight.putIfAbsent(key, mine)
        if (existing != null) {
            val r = existing.get()
            return r.copy(cache = "JOIN", attempts = listOf(Attempt(model = r.ref?.model ?: "", outcome = "JOIN", status = r.status, chunk = chunk, at = now()).also(report)))
        }
        try {
            return runAndStore(cfg, payload, ids, chunk, null, key, report).also { mine.complete(it) }
        } catch (t: Throwable) {
            mine.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(key)
        }
    }

    private fun runAndStore(cfg: AppConfig, payload: JsonObject, ids: List<String>, chunk: String, cancel: CancelToken?, key: String, report: (Attempt) -> Unit): ChunkResult {
        val r = runChain(cfg, payload, ids, chunk, cancel, report)
        if (r.ok && r.ref != null) cache.put(key, CacheEntry(body = r.body, model = r.ref.id, provider = cfg.key(r.ref.keyId)?.provider?.name ?: ""))
        return r.copy(cache = if (cfg.route.cacheEnabled) "MISS" else "OFF")
    }

    private fun runChain(cfg: AppConfig, payload: JsonObject, ids: List<String>, chunk: String, cancel: CancelToken?, report: (Attempt) -> Unit): ChunkResult {
        val route = cfg.route
        val deadline = now() + route.deadlineSec * 1000L
        val chain = route.chain()
        if (chain.isEmpty()) return ChunkResult(false, 503, errorJson("Primary model is not selected on the Home page"))
        // Model yang baru gagal dipindah ke belakang antrean.
        val ordered = chain.sortedBy { if ((cooldownUntil[it.id] ?: 0) > now()) 1 else 0 }

        val attempts = mutableListOf<Attempt>()
        val badKeys = mutableSetOf<String>()
        var lastStatus = 502
        var lastBody = errorJson("All attempts failed")
        var lastRef: ModelRef? = null
        var timedOut = false

        for (ref in ordered) {
            if (cancel?.isCancelled == true) { lastStatus = 499; lastBody = errorJson("Request cancelled"); break }
            val key = cfg.key(ref.keyId)
            fun note(outcome: String, status: Int?, ms: Long, detail: String = "") {
                val attempt = Attempt(key?.provider?.label ?: "-", key?.identifier ?: "-", ref.model, status, outcome, ms, detail.take(300), chunk, now())
                attempts += attempt
                report(attempt)
            }
            if (key == null || !key.enabled) { note("SKIP", null, 0, "API key is disabled or deleted"); lastBody = errorJson("API key is not active"); continue }
            if (key.id in badKeys) { note("SKIP", null, 0, "Key already rejected by provider"); continue }
            lastRef = ref
            if ((rateLimitedUntil[ref.id] ?: 0) > now()) {
                note("COOLDOWN", 429, 0, "Waiting for rate limit cooldown")
                lastStatus = 429; lastBody = errorJson("Rate limited, local cooldown active"); continue
            }
            val remaining = deadline - now()
            if (remaining <= 1000) break
            val timeout = minOf(route.timeoutFor(ref) * 1000L, remaining)
            val t0 = now()
            timedOut = false
            try {
                val adapter = ProviderAdapter.of(key.provider)
                usageCounter.record(ref.model)
                val up = transport.send(adapter.chatRequest(key, ref.model, payload), timeout, cancel)
                val ms = now() - t0
                if (up.status in 200..299) {
                    val body = adapter.toOpenAi(up.body)
                    val check = inspect(body, ids, wantsJson(payload))
                    if (check.usable) {
                        note("OK", up.status, ms, check.info)
                        return ChunkResult(true, 200, check.body, ref, check.data, attempts = attempts)
                    }
                    note("BAD OUTPUT", up.status, ms, check.info)
                    cooldownUntil[ref.id] = now() + 3000
                    lastStatus = 502; lastBody = errorJson(check.info)
                    continue
                }
                note("HTTP", up.status, ms, up.body)
                lastStatus = up.status; lastBody = up.body
                when (up.status) {
                    401, 403 -> badKeys += key.id // hanya key ini yang dilewati, provider lain tetap dicoba
                    400, 404, 422 -> Unit
                    429 -> { cooldownUntil[ref.id] = now() + 25_000; rateLimitedUntil[ref.id] = now() + 25_000 }
                    408, 500, 502, 503, 504, 529 -> cooldownUntil[ref.id] = now() + 3000
                    else -> break
                }
            } catch (e: CancelledException) {
                note("CANCELLED", null, now() - t0)
                lastStatus = 499; lastBody = errorJson("Request cancelled"); break
            } catch (e: SocketTimeoutException) {
                note("TO", null, now() - t0, "Timeout ${timeout / 1000}s")
                timedOut = true
                cooldownUntil[ref.id] = now() + 3000
                lastStatus = 504; lastBody = errorJson("Upstream timeout (${timeout / 1000}s)")
            } catch (e: Exception) {
                note("ERR", null, now() - t0, "${e.javaClass.simpleName}: ${e.message}")
                cooldownUntil[ref.id] = now() + 3000
                lastStatus = 502; lastBody = errorJson(e.message ?: "Network error")
            }
        }
        return ChunkResult(false, lastStatus, lastBody, lastRef, attempts = attempts, timedOut = timedOut)
    }

    private fun wantsJson(payload: JsonObject) =
        runCatching { payload.getAsJsonObject("response_format")?.get("type")?.asString == "json_object" }.getOrDefault(false)

    private fun inspect(body: String, expected: List<String>, wantsJson: Boolean): Inspection = runCatching {
        val root = JsonParser.parseString(body).asJsonObject
        val choice = root.getAsJsonArray("choices")[0].asJsonObject
        val message = choice.getAsJsonObject("message")
        val content = message.get("content")?.takeIf { !it.isJsonNull }?.asString
        val finish = choice.get("finish_reason")?.takeIf { !it.isJsonNull }?.asString ?: ""
        fun result(usable: Boolean, data: JsonElement?, info: String): Inspection {
            // Klien harus menerima JSON bersih, bukan teks ber-code-fence.
            if (usable && data != null) message.addProperty("content", data.toString())
            return Inspection(usable, data, info, if (usable && data != null) root.toString() else body)
        }
        if (content.isNullOrBlank()) return result(false, null, "EMPTY-CONTENT (finish=$finish)")
        // Request yang dipecah butuh JSON untuk digabung, walau tanpa response_format.
        if (!wantsJson && expected.isEmpty()) return result(finish == "stop", null, "finish=$finish")
        var json = extractJson(content)?.json ?: return result(false, null, "BAD-JSON (finish=$finish)")

        fun idOf(e: JsonElement) = runCatching { e.asJsonObject.get("id").asString }.getOrNull()
        fun text(e: JsonElement) = runCatching { e.asJsonObject.get("text").asString }.getOrDefault("")
        if (json.isJsonArray && json.asJsonArray.size() > 0 && json.asJsonArray.all { idOf(it) != null && it.asJsonObject.has("text") }) {
            json = JsonObject().apply { add("translations", json) }
        }
        val obj = json.takeIf { it.isJsonObject }?.asJsonObject
        val list = obj?.get("translations")?.takeIf { it.isJsonArray }?.asJsonArray

        if (list == null) {
            // Bentuk lain (mis. {"0":"..","1":".."}) diterima seperti proxy lama, kecuali terjemahannya tidak lengkap.
            val present = obj?.let { o -> expected.count { o.has(it) } } ?: 0
            val complete = present == 0 || present == expected.size
            return result(finish == "stop" && complete, json, "json keys=${obj?.size() ?: 0} finish=$finish")
        }
        if (expected.isEmpty()) {
            val empty = list.count { text(it).isBlank() }
            return result(finish == "stop" && empty == 0, obj, "out=${list.size()} empty=$empty finish=$finish")
        }
        val byId = HashMap<String, JsonElement>()
        list.forEach { item -> idOf(item)?.let { byId.putIfAbsent(it, item) } }
        val ordered = expected.mapNotNull { byId[it] }
        val missing = expected.size - ordered.size
        val empty = ordered.count { text(it).isBlank() }
        val cleaned = JsonObject().apply { add("translations", JsonArray().apply { ordered.forEach { add(it) } }) }
        result(finish == "stop" && missing == 0 && empty == 0, cleaned,
            "in=${expected.size} out=${list.size()} missing=$missing empty=$empty finish=$finish")
    }.getOrElse { Inspection(false, null, "BAD-ENVELOPE", body) }

    /**
     * Memecah pekerjaan panjang menjadi chunk seimbang. Mengenali array ber-id, objek yang
     * membungkus satu array ber-id, dan peta {"0":"..",..}; teks di sekitarnya dipertahankan.
     */
    private fun split(payload: JsonObject, chunkMax: Int): List<Pair<JsonObject, List<String>>>? = runCatching {
        val messages = payload.getAsJsonArray("messages")
        val index = (messages.size() - 1 downTo 0).first { messages[it].asJsonObject.get("role").asString == "user" }
        val content = messages[index].asJsonObject.get("content")
        if (!content.asJsonPrimitive.isString) return null
        val text = content.asString
        val found = extractJson(text) ?: return null
        fun hasIds(a: JsonArray) = a.size() > 0 && a.all { it.isJsonObject && it.asJsonObject.get("id")?.isJsonPrimitive == true }

        val ids: List<String>
        val build: (IntRange) -> JsonElement
        val obj = found.json.takeIf { it.isJsonObject }?.asJsonObject
        val wrapped = obj?.entrySet()?.filter { it.value.isJsonArray }?.singleOrNull()?.takeIf { hasIds(it.value.asJsonArray) }
        val array = found.json.takeIf { it.isJsonArray }?.asJsonArray?.takeIf(::hasIds) ?: wrapped?.value?.asJsonArray
        if (array != null) {
            ids = array.map { it.asJsonObject.get("id").asString }
            build = { range ->
                val slice = JsonArray().apply { range.forEach { add(array[it]) } }
                if (wrapped == null) slice else obj!!.deepCopy().apply { add(wrapped.key, slice) }
            }
        } else if (obj != null && obj.entrySet().all { (k, v) -> k.all(Char::isDigit) && v.isJsonPrimitive }) {
            ids = obj.keySet().toList()
            build = { range -> JsonObject().apply { range.forEach { add(ids[it], obj.get(ids[it])) } } }
        } else return null

        val max = chunkMax.coerceAtLeast(4)
        if (ids.size <= max) return null
        val parts = (ids.size + max - 1) / max
        var offset = 0
        (0 until parts).map { i ->
            val size = ids.size / parts + if (i < ids.size % parts) 1 else 0
            val range = offset until offset + size
            offset += size
            val sub = payload.deepCopy()
            sub.getAsJsonArray("messages")[index].asJsonObject
                .addProperty("content", text.substring(0, found.start) + build(range) + text.substring(found.end))
            sub to range.map { ids[it] }
        }
    }.getOrNull()

    private fun merge(results: List<ChunkResult>, payload: JsonObject): String {
        val data = results.mapNotNull { it.data }
        val merged: JsonElement = if (data.all { it.isJsonArray }) {
            JsonArray().apply { data.forEach { addAll(it.asJsonArray) } }
        } else {
            // Array "translations" disambung; kunci lain (peta id) digabung.
            JsonObject().also { out ->
                data.filter { it.isJsonObject }.forEach { part ->
                    part.asJsonObject.entrySet().forEach { (k, v) ->
                        val old = out.get(k)
                        if (old != null && old.isJsonArray && v.isJsonArray) old.asJsonArray.addAll(v.asJsonArray) else out.add(k, v.deepCopy())
                    }
                }
            }
        }
        val usages = results.mapNotNull { usageOf(it.body) }
        val model = payload.get("model")?.asString ?: results.first().ref?.model ?: ""
        return chatEnvelope("chatcmpl-${UUID.randomUUID()}", model, merged.toString(), "stop", usages.sumOf { it.first }, usages.sumOf { it.second }).toString()
    }

    private fun usageOf(body: String): Pair<Int, Int>? = runCatching {
        val u = JsonParser.parseString(body).asJsonObject.getAsJsonObject("usage")
        u.get("prompt_tokens").asInt to u.get("completion_tokens").asInt
    }.getOrNull()

    private fun errorMessage(body: String): String = runCatching {
        var root = JsonParser.parseString(body)
        if (root.isJsonArray) root = root.asJsonArray[0]
        root.asJsonObject.getAsJsonObject("error").get("message").asString
    }.getOrDefault(body.take(500))
}

fun errorJson(message: String): String =
    JsonObject().apply { add("error", JsonObject().apply { addProperty("message", message) }) }.toString()
