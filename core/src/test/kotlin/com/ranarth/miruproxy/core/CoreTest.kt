package com.ranarth.miruproxy.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import kotlin.concurrent.thread

private const val SECRET = "sk-test-SECRET-1234567890"

class CoreTest {
    private val a = ApiKey("a", ProviderType.OPENAI, "Utama", SECRET)
    private val b = ApiKey("b", ProviderType.GEMINI, "Cadangan", "AIzaSyDUMMYDUMMYDUMMYDUMMY12345")
    private val route = RouteConfig(primary = ModelRef("a", "m1"), fallbacks = listOf(ModelRef("b", "m2")))
    private var config = AppConfig(listOf(a, b), route)
    private val sent = mutableListOf<HttpRequest>()
    private val logs = LogStore(null)

    private fun ok(content: String = "Halo") = HttpResponse(200, chatEnvelope("x", "m", content, "stop", 3, 4).toString())
    private fun engine(cache: CacheManager = CacheManager(null), reply: (HttpRequest) -> HttpResponse) =
        RequestEngine({ r, _, _ -> synchronized(sent) { sent += r }; reply(r) }, cache, logs, { config })
    private fun payload(text: String = "hi") = Translation.payload(text, "English", "Indonesian")
    private fun model(r: HttpRequest) = JsonParser.parseString(r.body).asJsonObject.get("model").asString

    @Test fun successUsesPrimaryOnly() {
        val res = engine { ok() }.execute(payload(), "test")
        assertEquals(200, res.status)
        assertEquals(listOf("m1"), sent.map(::model))
        assertFalse(res.log.fallbackUsed)
        assertEquals(3, res.log.promptTokens)
    }

    @Test fun retryableErrorFallsBack() {
        val res = engine { if (model(it) == "m1") HttpResponse(503, "busy") else ok() }.execute(payload(), "test")
        assertEquals(200, res.status)
        assertTrue(res.log.fallbackUsed)
        assertEquals("m2", res.log.model)
    }

    @Test fun authErrorSkipsOnlyThatKey() {
        config = AppConfig(listOf(a, b), route.copy(fallbacks = listOf(ModelRef("a", "m3"), ModelRef("b", "m2"))))
        engine { if (model(it) == "m1") HttpResponse(401, "no") else ok() }.execute(payload(), "test")
        assertEquals(listOf("m1", "m2"), sent.map(::model))
    }

    @Test fun unexpectedStatusStops() {
        val res = engine { HttpResponse(402, "pay") }.execute(payload(), "test")
        assertEquals(402, res.status)
        assertEquals(1, sent.size)
    }

    @Test fun fallbackCanBeDisabledOrLimited() {
        config = AppConfig(listOf(a, b), route.copy(fallbackEnabled = false))
        engine { HttpResponse(500, "x") }.execute(payload(), "test")
        assertEquals(1, sent.size)
        assertEquals(1, route.copy(maxFallbackAttempts = 0).chain().size)
    }

    @Test fun timeoutIsRecorded() {
        val res = engine { throw SocketTimeoutException() }.execute(payload(), "test")
        assertEquals(504, res.status)
        assertEquals(Outcome.TIMEOUT, res.log.outcome)
        assertEquals(2, res.log.attempts.size)
        assertTrue(res.log.matches(LogFilter.TIMEOUT, "", ""))
    }

    @Test fun cacheHitsAndSeparatesParameters() {
        val e = engine { ok() }
        e.execute(payload(), "test")
        assertEquals("HIT", e.execute(payload(), "test").log.cache)
        assertEquals("MISS", e.execute(payload().apply { addProperty("temperature", 0.9) }, "test").log.cache)
        config = config.copy(route = route.copy(primary = ModelRef("a", "other")))
        assertEquals("MISS", e.execute(payload(), "test").log.cache)
        assertEquals(3, sent.size)
    }

    @Test fun cachePersistsAndExpires() {
        val file = File.createTempFile("cache", ".json").apply { delete() }
        var time = 1000L
        CacheManager(file, now = { time }).put("k", CacheEntry("body", "a|m1"))
        assertEquals("body", CacheManager(file, now = { time }).get("k", 1)?.body)
        time += 3_600_001
        assertNull(CacheManager(file, now = { time }).get("k", 1))
        file.delete()
    }

    @Test fun secretsNeverReachLogs() {
        val res = engine { HttpResponse(400, "{\"error\":{\"message\":\"bad key $SECRET\"}}") }.execute(payload("key $SECRET"), "test")
        assertFalse(res.log.toString().contains(SECRET))
    }

    @Test fun longIdArraysAreSplitAndMergedInOrder() {
        val items = JsonArray().apply { repeat(40) { i -> add(JsonObject().apply { addProperty("id", "$i"); addProperty("text", "t$i") }) } }
        val p = payload(items.toString()).apply { add("response_format", JsonObject().apply { addProperty("type", "json_object") }) }
        val res = engine { r ->
            val content = JsonParser.parseString(r.body).asJsonObject.getAsJsonArray("messages")[1].asJsonObject.get("content").asString
            ok("{\"translations\":${JsonParser.parseString(content)}}")
        }.execute(p, "test")
        assertEquals(3, sent.size)
        val out = JsonParser.parseString(Translation.extractText(res.body)).asJsonObject.getAsJsonArray("translations")
        assertEquals((0 until 40).map { "$it" }, out.map { it.asJsonObject.get("id").asString })
        assertEquals(9, res.log.promptTokens)
    }

    @Test fun anthropicUsesItsOwnFormat() {
        config = AppConfig(listOf(a.copy(provider = ProviderType.ANTHROPIC)), route)
        val res = engine {
            HttpResponse(200, """{"id":"1","content":[{"type":"text","text":"Hai"}],"stop_reason":"end_turn","usage":{"input_tokens":1,"output_tokens":2}}""")
        }.execute(payload(), "test")
        assertTrue(sent[0].url.endsWith("/messages"))
        assertEquals(SECRET, sent[0].headers["x-api-key"])
        assertNotNull(JsonParser.parseString(sent[0].body).asJsonObject.get("system"))
        assertEquals("Hai", Translation.extractText(res.body))
    }

    @Test fun openRouterPricing() {
        val models = OpenAiCompatAdapter(ProviderType.OPENROUTER).parseModels(
            """{"data":[{"id":"a","pricing":{"prompt":"0","completion":"0"}},{"id":"b","pricing":{"prompt":"0.1","completion":"0.2"}},{"id":"c"}]}""")
        assertEquals(listOf(Pricing.FREE, Pricing.PAID, Pricing.UNKNOWN), models.map { it.pricing })
    }

    @Test fun baseUrlValidation() {
        assertNull(validateBaseUrl("https://api.example.com/v1"))
        assertNull(validateBaseUrl("http://127.0.0.1:20128/v1"))
        assertNotNull(validateBaseUrl("http://example.com/v1"))
        assertNotNull(validateBaseUrl("ftp://x"))
    }

    private fun call(port: Int, token: String?, body: String): Pair<Int, String> {
        val c = URL("http://127.0.0.1:$port/v1/chat/completions").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
        c.outputStream.use { it.write(body.toByteArray()) }
        val status = c.responseCode
        return status to ((if (status < 400) c.inputStream else c.errorStream).use { it.readBytes().toString(Charsets.UTF_8) })
    }

    @Test fun proxyServerRequiresTokenAndTranslates() {
        val server = ProxyServer(engine { ok() }, { config }, { "tok" })
        val port = server.start(0, "127.0.0.1")
        try {
            assertEquals(401, call(port, null, payload().toString()).first)
            assertEquals(400, call(port, "tok", "not json").first)
            assertEquals("Halo", Translation.extractText(call(port, "tok", payload().toString()).second))
            val sse = call(port, "tok", payload().apply { addProperty("stream", true) }.toString()).second
            assertTrue(sse.startsWith("data: ") && sse.endsWith("data: [DONE]\n\n"))
        } finally { server.stop() }
    }

    @Test fun autoPortFallsBackAndManualStrictFails() {
        val occupier = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val server = ProxyServer(engine { ok() }, { config }, { "tok" })
        try {
            // Port pilihan dipakai: auto pindah ke rentang fallback, manual ketat gagal.
            val bound = server.start(occupier.localPort, "127.0.0.1", autoPortSelection = true)
            assertEquals(PortBindReason.FALLBACK_RANGE, bound.reason)
            assertTrue(bound.port in PORT_FALLBACK_RANGE)
            assertEquals(bound.port, server.port)
            server.stop()
            val strict = runCatching { server.start(occupier.localPort, "127.0.0.1", autoPortSelection = false) }
            assertTrue(strict.exceptionOrNull() is java.io.IOException)
            // Port pilihan bebas: dipakai langsung.
            val free = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
            val preferred = free.localPort; free.close()
            val direct = server.start(preferred, "127.0.0.1", autoPortSelection = true)
            assertEquals(PortBindReason.PREFERRED, direct.reason)
            assertEquals(preferred, direct.port)
        } finally { server.stop(); occupier.close() }
    }

    @Test fun realTransportTimesOutAndCancels() {
        val silent = ServerSocket(0)
        try {
            val req = HttpRequest("GET", "http://127.0.0.1:${silent.localPort}/")
            val t = runCatching { UrlConnectionTransport().send(req, 500, null) }.exceptionOrNull()
            assertTrue("$t", t is SocketTimeoutException)
            val token = CancelToken()
            thread { Thread.sleep(300); token.cancel() }
            val start = System.currentTimeMillis()
            val c = runCatching { UrlConnectionTransport().send(req, 10_000, token) }.exceptionOrNull()
            assertTrue("$c", c is CancelledException)
            assertTrue(System.currentTimeMillis() - start < 3000)
        } finally { silent.close() }
    }
}
