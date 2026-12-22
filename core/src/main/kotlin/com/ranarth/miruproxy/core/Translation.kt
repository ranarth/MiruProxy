package com.ranarth.miruproxy.core

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

object Translation {
    const val AUTO = "Auto Detect"
    val languages = listOf("English", "Indonesian", "Japanese", "Chinese", "Korean", "French", "German", "Spanish",
        "Arabic", "Italian", "Portuguese", "Russian", "Thai", "Vietnamese", "Malay")

    fun payload(text: String, source: String, target: String): JsonObject {
        val from = if (source == AUTO) "the detected source language" else source
        fun message(role: String, content: String) = JsonObject().apply { addProperty("role", role); addProperty("content", content) }
        return JsonObject().apply {
            addProperty("model", "miruproxy")
            add("messages", JsonArray().apply {
                add(message("system", "You are a literary translator for light novels. Translate from $from into natural, idiomatic $target. " +
                    "Never translate idioms literally; convey meaning and tone. Reply with the translation only."))
                add(message("user", text))
            })
        }
    }

    fun extractText(body: String): String = runCatching {
        JsonParser.parseString(body).asJsonObject.getAsJsonArray("choices")[0].asJsonObject
            .getAsJsonObject("message").get("content").asString.trim()
    }.getOrDefault("")

    /** Selalu mengarah ke proxy lokal dengan token lokal, tidak pernah memuat API key provider. */
    fun curl(port: Int, token: String, payload: JsonObject): String {
        fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
        return "curl http://127.0.0.1:$port/v1/chat/completions \\\n" +
            "  -H ${q("Authorization: Bearer $token")} \\\n" +
            "  -H 'Content-Type: application/json' \\\n" +
            "  -d ${q(payload.toString())}"
    }
}
