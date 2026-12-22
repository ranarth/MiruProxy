package com.ranarth.miruproxy.core

/** Provider yang didukung. Semua kecuali ANTHROPIC memakai format OpenAI-compatible. */
enum class ProviderType(val label: String, val defaultBaseUrl: String) {
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai"),
    OPENAI("OpenAI", "https://api.openai.com/v1"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1"),
    ANTHROPIC("Anthropic", "https://api.anthropic.com/v1"),
    CUSTOM("Custom (OpenAI-compatible)", ""),
}

/** [secret] hanya ada di memori; penyimpanan terenkripsi menjadi tugas lapisan Android. */
data class ApiKey(
    val id: String,
    val provider: ProviderType,
    val identifier: String,
    val secret: String,
    val baseUrl: String = "",
    val advanced: String = "",
    val enabled: Boolean = true,
) {
    val effectiveBaseUrl: String get() = baseUrl.ifBlank { provider.defaultBaseUrl }.trim().trimEnd('/')
    val masked: String get() = mask(secret)
    override fun toString() = "ApiKey($identifier, $masked)"
}

fun mask(secret: String): String = when {
    secret.isEmpty() -> "(no key)"
    secret.length <= 8 -> "••••"
    else -> secret.take(4) + "••••" + secret.takeLast(4)
}

data class ModelRef(val keyId: String, val model: String) {
    val id: String get() = "$keyId|$model"
}

data class RouteConfig(
    val primary: ModelRef? = null,
    val fallbacks: List<ModelRef> = emptyList(),
    val fallbackEnabled: Boolean = true,
    val maxFallbackAttempts: Int = 3,
    val timeoutsSec: Map<String, Int> = emptyMap(),
    val defaultTimeoutSec: Int = 30,
    val deadlineSec: Int = 120,
    val cacheEnabled: Boolean = true,
    val cacheTtlHours: Int = 24,
    val chunkMax: Int = 18,
) {
    fun timeoutFor(ref: ModelRef): Int = timeoutsSec[ref.id] ?: defaultTimeoutSec

    fun chain(): List<ModelRef> {
        val first = primary ?: return emptyList()
        val rest = if (fallbackEnabled) fallbacks.filter { it != first }.distinct() else emptyList()
        return listOf(first) + rest.take(maxFallbackAttempts.coerceAtLeast(0))
    }
}

data class AppConfig(val keys: List<ApiKey> = emptyList(), val route: RouteConfig = RouteConfig()) {
    fun key(id: String) = keys.firstOrNull { it.id == id }
}

/** Mengembalikan pesan kesalahan, atau null bila URL aman dipakai. HTTP polos hanya untuk loopback. */
fun validateBaseUrl(url: String): String? {
    val u = try { java.net.URI(url.trim()) } catch (e: Exception) { return "Invalid URL" }
    val host = u.host ?: return "URL must be complete, e.g. https://host/v1"
    if (u.userInfo != null || u.query != null) return "URL must not contain user info or a query"
    return when (u.scheme) {
        "https" -> null
        "http" -> if (host == "127.0.0.1" || host == "localhost") null else "Plain HTTP is only allowed for 127.0.0.1/localhost"
        else -> "Use https://"
    }
}
