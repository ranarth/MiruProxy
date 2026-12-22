package com.ranarth.miruproxy.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

enum class Pricing { FREE, PAID, UNKNOWN }

data class ModelInfo(val id: String, val name: String, val pricing: Pricing, val description: String = "")

/** Format kanonik di seluruh aplikasi adalah OpenAI chat completion; adapter menerjemahkannya. */
interface ProviderAdapter {
    fun listModelsRequest(key: ApiKey): HttpRequest
    fun parseModels(body: String): List<ModelInfo>
    fun chatRequest(key: ApiKey, model: String, payload: JsonObject): HttpRequest
    /** Mengubah respons sukses provider menjadi bentuk OpenAI. */
    fun toOpenAi(body: String): String

    companion object {
        fun of(type: ProviderType): ProviderAdapter =
            if (type == ProviderType.ANTHROPIC) AnthropicAdapter else OpenAiCompatAdapter(type)
    }
}

/** Advanced Input: {"headers":{"Nama":"nilai"},"body":{"parameter":nilai}} */
data class Advanced(val headers: Map<String, String>, val body: JsonObject) {
    companion object {
        fun parse(raw: String): Advanced {
            if (raw.isBlank()) return Advanced(emptyMap(), JsonObject())
            val root = JsonParser.parseString(raw).asJsonObject
            val headers = root.getAsJsonObject("headers")?.entrySet()?.associate { (k, v) ->
                require(k.matches(Regex("[A-Za-z0-9-]+")) && !v.asString.contains('\n') && !v.asString.contains('\r')) { "Header tidak valid: $k" }
                k to v.asString
            } ?: emptyMap()
            return Advanced(headers, root.getAsJsonObject("body") ?: JsonObject())
        }
    }
}

private fun JsonObject.str(name: String): String? = get(name)?.takeIf { it.isJsonPrimitive }?.asString

private fun dataArray(body: String): List<JsonObject> {
    val root = JsonParser.parseString(body)
    val arr: JsonArray = when {
        root.isJsonArray -> root.asJsonArray
        else -> root.asJsonObject.getAsJsonArray("data") ?: root.asJsonObject.getAsJsonArray("models") ?: JsonArray()
    }
    return arr.filter { it.isJsonObject }.map { it.asJsonObject }
}

class OpenAiCompatAdapter(private val type: ProviderType) : ProviderAdapter {
    private fun headers(key: ApiKey, adv: Advanced) = buildMap {
        if (key.secret.isNotEmpty()) put("Authorization", "Bearer ${key.secret}")
        put("Content-Type", "application/json")
        putAll(adv.headers)
    }

    override fun listModelsRequest(key: ApiKey) =
        HttpRequest("GET", "${key.effectiveBaseUrl}/models", headers(key, Advanced.parse(key.advanced)))

    override fun parseModels(body: String): List<ModelInfo> = dataArray(body).mapNotNull { o ->
        val id = (o.str("id") ?: o.str("name") ?: return@mapNotNull null).removePrefix("models/")
        // Harga hanya diambil bila provider menyertakannya (saat ini OpenRouter).
        val price = o.get("pricing")?.takeIf { it.isJsonObject }?.asJsonObject
        val pricing = if (type != ProviderType.OPENROUTER || price == null) Pricing.UNKNOWN else {
            val values = listOfNotNull(price.str("prompt"), price.str("completion")).map { it.toDoubleOrNull() }
            when {
                values.size < 2 || values.any { it == null || it < 0 } -> Pricing.UNKNOWN
                values.all { it == 0.0 } -> Pricing.FREE
                else -> Pricing.PAID
            }
        }
        ModelInfo(id, o.str("display_name") ?: o.str("name")?.removePrefix("models/") ?: id, pricing, o.str("description") ?: "")
    }.distinctBy { it.id }.sortedBy { it.id }

    override fun chatRequest(key: ApiKey, model: String, payload: JsonObject): HttpRequest {
        val adv = Advanced.parse(key.advanced)
        val body = payload.deepCopy()
        // Parameter yang ditolak endpoint kompatibel Gemini (perilaku proxy lama).
        if (type == ProviderType.GEMINI) listOf("frequency_penalty", "presence_penalty", "logit_bias", "user", "n").forEach { body.remove(it) }
        adv.body.entrySet().forEach { (k, v) -> body.add(k, v) }
        body.addProperty("model", model)
        body.addProperty("stream", false)
        body.remove("stream_options")
        return HttpRequest("POST", "${key.effectiveBaseUrl}/chat/completions", headers(key, adv), body.toString())
    }

    override fun toOpenAi(body: String): String {
        val root = JsonParser.parseString(body).asJsonObject
        root.getAsJsonArray("choices")?.forEach { c ->
            c.asJsonObject.getAsJsonObject("message")?.remove("extra_content")
        }
        return root.toString()
    }
}

object AnthropicAdapter : ProviderAdapter {
    private fun headers(key: ApiKey, adv: Advanced) = buildMap {
        put("x-api-key", key.secret)
        put("anthropic-version", "2023-06-01")
        put("Content-Type", "application/json")
        putAll(adv.headers)
    }

    override fun listModelsRequest(key: ApiKey) =
        HttpRequest("GET", "${key.effectiveBaseUrl}/models?limit=1000", headers(key, Advanced.parse(key.advanced)))

    override fun parseModels(body: String) = dataArray(body).mapNotNull { o ->
        val id = o.str("id") ?: return@mapNotNull null
        ModelInfo(id, o.str("display_name") ?: id, Pricing.UNKNOWN)
    }.distinctBy { it.id }

    private fun textOf(content: com.google.gson.JsonElement?): String = when {
        content == null || content.isJsonNull -> ""
        content.isJsonPrimitive -> content.asString
        else -> content.asJsonArray.joinToString("") { it.asJsonObject.str("text") ?: "" }
    }

    override fun chatRequest(key: ApiKey, model: String, payload: JsonObject): HttpRequest {
        val adv = Advanced.parse(key.advanced)
        val system = StringBuilder()
        val messages = JsonArray()
        payload.getAsJsonArray("messages")?.forEach { el ->
            val m = el.asJsonObject
            val role = m.str("role")
            if (role == "system" || role == "developer") {
                if (system.isNotEmpty()) system.append('\n')
                system.append(textOf(m.get("content")))
            } else {
                messages.add(JsonObject().apply {
                    addProperty("role", if (role == "assistant") "assistant" else "user")
                    addProperty("content", textOf(m.get("content")))
                })
            }
        }
        val body = JsonObject().apply {
            addProperty("model", model)
            add("max_tokens", payload.get("max_tokens") ?: payload.get("max_completion_tokens") ?: com.google.gson.JsonPrimitive(4096))
            if (system.isNotEmpty()) addProperty("system", system.toString())
            add("messages", messages)
        }
        adv.body.entrySet().forEach { (k, v) -> body.add(k, v) }
        return HttpRequest("POST", "${key.effectiveBaseUrl}/messages", headers(key, adv), body.toString())
    }

    override fun toOpenAi(body: String): String {
        val root = JsonParser.parseString(body).asJsonObject
        val text = root.getAsJsonArray("content")?.map { it.asJsonObject }
            ?.filter { it.str("type") == "text" }?.joinToString("") { it.str("text") ?: "" } ?: ""
        val finish = when (val r = root.str("stop_reason")) { "end_turn", "stop_sequence" -> "stop"; "max_tokens" -> "length"; else -> r ?: "" }
        val usage = root.getAsJsonObject("usage")
        val input = usage?.get("input_tokens")?.asInt ?: 0
        val output = usage?.get("output_tokens")?.asInt ?: 0
        return chatEnvelope(root.str("id") ?: "msg", root.str("model") ?: "", text, finish, input, output).toString()
    }
}

fun chatEnvelope(id: String, model: String, content: String, finish: String, promptTokens: Int, completionTokens: Int) = JsonObject().apply {
    addProperty("id", id)
    addProperty("object", "chat.completion")
    addProperty("created", System.currentTimeMillis() / 1000)
    addProperty("model", model)
    add("choices", JsonArray().apply {
        add(JsonObject().apply {
            addProperty("index", 0)
            add("message", JsonObject().apply { addProperty("role", "assistant"); addProperty("content", content) })
            addProperty("finish_reason", finish)
        })
    })
    add("usage", JsonObject().apply {
        addProperty("prompt_tokens", promptTokens)
        addProperty("completion_tokens", completionTokens)
        addProperty("total_tokens", promptTokens + completionTokens)
    })
}
