package com.ranarth.miruproxy.core

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JsonOutputTest {
    private val key = ApiKey("a", ProviderType.GEMINI, "k", "AIzaSyDUMMYDUMMYDUMMYDUMMY12345")
    private val config = AppConfig(listOf(key), RouteConfig(primary = ModelRef("a", "m"), cacheEnabled = false, chunkMax = 4))

    private fun run(userContent: String, reply: (String) -> String): Pair<EngineResult, Int> {
        var calls = 0
        val engine = RequestEngine({ r, _, _ ->
            synchronized(this) { calls++ }
            val sent = JsonParser.parseString(r.body).asJsonObject.getAsJsonArray("messages")[1].asJsonObject.get("content").asString
            HttpResponse(200, chatEnvelope("x", "m", reply(sent), "stop", 1, 1).toString())
        }, CacheManager(null), LogStore(null), { config })
        val payload = Translation.payload(userContent, "English", "Indonesian")
            .apply { add("response_format", JsonObject().apply { addProperty("type", "json_object") }) }
        return engine.execute(payload, "test") to calls
    }

    private fun content(result: EngineResult) = JsonParser.parseString(Translation.extractText(result.body))

    @Test fun codeFenceAndChatterAreStripped() {
        val (res, _) = run("hi") { "Berikut hasilnya [catatan]:\n```json\n{\"0\":\"Halo {kamu}\"}\n```\nSemoga membantu." }
        assertEquals(200, res.status)
        assertEquals("{\"0\":\"Halo {kamu}\"}", Translation.extractText(res.body))
    }

    @Test fun thoughtBlockIsIgnored() {
        val (res, _) = run("hi") { "<thought>{\"draft\":1,\"long\":\"xxxxxxxxxxxxxxxx\"}</thought>{\"0\":\"Hai\"}" }
        assertEquals("{\"0\":\"Hai\"}", Translation.extractText(res.body))
    }

    @Test fun topLevelArrayBecomesTranslations() {
        val (res, _) = run("""[{"id":"0","text":"a"}]""") { "```\n[{\"id\":\"0\",\"text\":\"b\"}]\n```" }
        assertEquals("b", content(res).asJsonObject.getAsJsonArray("translations")[0].asJsonObject.get("text").asString)
    }

    @Test fun truncatedJsonIsStillBad() {
        assertNull(extractJson("""{"translations":[{"id":"0","text":"a"},{"id":"1","""))
        val (res, _) = run("hi") { "{\"translations\":[{\"id\":\"0\",\"text\":\"a\"}" }
        assertEquals(502, res.status)
    }

    @Test fun idMapIsSplitAndMerged() {
        val input = (0 until 10).joinToString(",", "Translate:\n{", "}") { "\"$it\":\"t$it\"" }
        val (res, calls) = run(input) { "```json\n" + extractJson(it)!!.json + "\n```" }
        assertEquals(3, calls)
        assertEquals((0 until 10).map { "$it" }, content(res).asJsonObject.keySet().toList())
    }

    @Test fun incompleteIdMapIsRejected() {
        val (res, _) = run("""{"0":"a","1":"b"}""") { "{\"0\":\"a\"}" }
        assertEquals(200, res.status) // belum dipecah: tidak ada daftar id yang diharapkan
        val input = (0 until 8).joinToString(",", "{", "}") { "\"$it\":\"t\"" }
        assertEquals(502, run(input) { "{\"0\":\"a\"}" }.first.status)
    }

    @Test fun wrappedArrayIsSplit() {
        val input = (0 until 8).joinToString(",", """{"lang":"id","items":[""", "]}") { """{"id":"$it","text":"t"}""" }
        val (res, calls) = run(input) { sent -> "{\"translations\":" + extractJson(sent)!!.json.asJsonObject.get("items") + "}" }
        assertEquals(2, calls)
        assertEquals(8, content(res).asJsonObject.getAsJsonArray("translations").size())
    }
}
