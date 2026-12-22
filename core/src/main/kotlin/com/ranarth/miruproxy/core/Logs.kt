package com.ranarth.miruproxy.core

import com.google.gson.Gson
import java.io.File

/** Istilah mengikuti pretty-log.mjs: OK, CACHE, JOIN, SPLIT, TO, ERR, BAD OUTPUT, COOLDOWN. */
data class Attempt(
    val provider: String = "",
    val keyLabel: String = "",
    val model: String = "",
    val status: Int? = null,
    val outcome: String = "",
    val durationMs: Long = 0,
    val detail: String = "",
    val chunk: String = "",
)

enum class Outcome { SUCCESS, FAILED, TIMEOUT, CANCELLED }

data class LogEntry(
    val id: String = "",
    val timestamp: Long = 0,
    val source: String = "",
    val provider: String = "",
    val model: String = "",
    val keyLabel: String = "",
    val outcome: Outcome = Outcome.FAILED,
    val httpStatus: Int? = null,
    val durationMs: Long = 0,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val cache: String = "OFF",
    val fallbackUsed: Boolean = false,
    val chunks: Int = 1,
    val attempts: List<Attempt> = emptyList(),
    val request: String = "",
    val response: String = "",
    val error: String = "",
)

enum class LogFilter(val label: String) { ALL("All"), SUCCESS("Success"), FAILED("Failed"), TIMEOUT("Timeout"), FALLBACK("Fallback Used") }

fun LogEntry.matches(filter: LogFilter, query: String, time: String): Boolean {
    val ok = when (filter) {
        LogFilter.ALL -> true
        LogFilter.SUCCESS -> outcome == Outcome.SUCCESS
        LogFilter.FAILED -> outcome == Outcome.FAILED
        LogFilter.TIMEOUT -> outcome == Outcome.TIMEOUT || attempts.any { it.outcome == "TO" }
        LogFilter.FALLBACK -> fallbackUsed
    }
    val q = query.trim().lowercase()
    return ok && (q.isEmpty() || listOf(provider, model, time).any { q in it.lowercase() })
}

private val SECRET_PATTERNS = listOf(
    Regex("AIza[0-9A-Za-z_\\-]{20,}"),
    Regex("AQ\\.[0-9A-Za-z_\\-]{20,}"),
    Regex("sk-[0-9A-Za-z_\\-]{8,}"),
    Regex("(?i)bearer\\s+[0-9A-Za-z._\\-]{8,}"),
)

fun redact(text: String, secrets: Collection<String>): String {
    var out = text
    secrets.filter { it.length >= 4 }.forEach { out = out.replace(it, "[REDACTED]") }
    SECRET_PATTERNS.forEach { out = it.replace(out, "[REDACTED]") }
    return out
}

class LogStore(private val file: File?, private val maxEntries: Int = 300) {
    private val gson = Gson()
    private val entries = ArrayDeque<LogEntry>()
    private val listeners = mutableListOf<(List<LogEntry>) -> Unit>()

    init {
        runCatching {
            if (file?.exists() == true) file.readLines().forEach { line ->
                runCatching { gson.fromJson(line, LogEntry::class.java) }.getOrNull()?.let { entries.addLast(it) }
            }
        }
    }

    @Synchronized fun all(): List<LogEntry> = entries.toList()

    @Synchronized fun add(entry: LogEntry) {
        entries.addFirst(entry)
        while (entries.size > maxEntries) entries.removeLast()
        persist()
    }

    @Synchronized fun clear() { entries.clear(); persist() }

    @Synchronized fun observe(listener: (List<LogEntry>) -> Unit) { listeners.add(listener); listener(entries.toList()) }

    private fun persist() {
        val snapshot = entries.toList()
        listeners.forEach { it(snapshot) }
        runCatching { file?.writeText(snapshot.joinToString("\n") { gson.toJson(it) }) }
    }
}
