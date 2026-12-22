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
    val at: Long = 0,
)

enum class Outcome { RUNNING, SUCCESS, FAILED, TIMEOUT, CANCELLED }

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
    /** Ukuran body request, dipakai sebagai penanda "#1(3167)" seperti pretty-log.mjs. */
    val bytes: Int = 0,
    /** Request identik (retry dari klien) berbagi slot yang sama di terminal log. */
    val slot: String = "",
    val out: String = "",
    /** Snapshot counter lokal saat request selesai; lihat [UsageCounter]. */
    val usage: Map<String, ModelUsage> = emptyMap(),
)

data class ModelUsage(val rpm: Int = 0, val rpd: Int = 0)

/**
 * RPM/RPD di log adalah counter lokal (telemetri di perangkat ini saja),
 * BUKAN kuota resmi atau angka realtime dari server provider.
 * RPM = panggilan 60 detik terakhir, RPD = panggilan sejak pergantian hari di perangkat.
 */
class UsageCounter(private val file: File?, private val now: () -> Long = System::currentTimeMillis) {
    private data class Saved(val day: String = "", val counts: Map<String, Int> = emptyMap())

    private val gson = Gson()
    private val recent = HashMap<String, ArrayDeque<Long>>()
    private val daily = LinkedHashMap<String, Int>()
    private var day = ""

    init {
        runCatching {
            if (file?.exists() == true) gson.fromJson(file.readText(), Saved::class.java)?.let { day = it.day; daily.putAll(it.counts) }
        }
    }

    private fun roll() {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(now()))
        if (today != day) { day = today; daily.clear() }
    }

    @Synchronized fun record(model: String) {
        roll()
        daily[model] = (daily[model] ?: 0) + 1
        recent.getOrPut(model) { ArrayDeque() }.addLast(now())
        runCatching { file?.writeText(gson.toJson(Saved(day, daily))) }
    }

    @Synchronized fun snapshot(): Map<String, ModelUsage> {
        roll()
        return daily.entries.associate { (model, count) ->
            val times = recent[model]
            while (times != null && times.isNotEmpty() && now() - times.first() > 60_000) times.removeFirst()
            model to ModelUsage(times?.size ?: 0, count)
        }
    }

    @Synchronized fun clear() { recent.clear(); daily.clear(); file?.delete() }
}

enum class LogFilter(val label: String) { ALL("All"), SUCCESS("Success"), FAILED("Failed"), TIMEOUT("Timeout"), CACHE("Cache"), FALLBACK("Fallback") }

fun LogEntry.matches(filter: LogFilter, query: String, time: String): Boolean {
    val ok = when (filter) {
        LogFilter.ALL -> true
        LogFilter.SUCCESS -> outcome == Outcome.SUCCESS
        LogFilter.FAILED -> outcome == Outcome.FAILED
        LogFilter.TIMEOUT -> outcome == Outcome.TIMEOUT || attempts.any { it.outcome == "TO" }
        LogFilter.CACHE -> cache == "HIT" || cache == "PARTIAL"
        LogFilter.FALLBACK -> fallbackUsed
    }
    val q = query.trim().lowercase()
    if (!ok || q.isEmpty()) return ok
    // Pencarian UI: model, request id, status, provider, sumber, waktu, HTTP, cache.
    val statusWords = when (outcome) {
        Outcome.SUCCESS -> "ok success sukses"
        Outcome.FAILED -> "err error failed gagal"
        Outcome.TIMEOUT -> "warn timeout"
        Outcome.RUNNING -> "info running berjalan"
        Outcome.CANCELLED -> "err cancelled dibatalkan"
    } + if (fallbackUsed) " warn fallback" else "" +
        if (cache == "HIT" || cache == "PARTIAL") " info cache" else ""
    val fields = listOf(provider, model, time, source, keyLabel, id, slot, cache, statusWords,
        httpStatus?.toString() ?: "", outcome.name)
    return fields.any { q in it.lowercase() }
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
                runCatching { gson.fromJson(line, LogEntry::class.java) }.getOrNull()?.let {
                    // Aplikasi mati di tengah request: jangan biarkan tampak masih berjalan.
                    entries.addLast(if (it.outcome == Outcome.RUNNING) it.copy(outcome = Outcome.CANCELLED) else it)
                }
            }
        }
    }

    @Synchronized fun all(): List<LogEntry> = entries.toList()

    @Synchronized fun add(entry: LogEntry) {
        entries.addFirst(entry)
        while (entries.size > maxEntries) entries.removeLast()
        persist()
    }

    /** Memperbarui entri yang sedang berjalan. Disk hanya ditulis ketika request selesai. */
    @Synchronized fun upsert(entry: LogEntry) {
        val index = entries.indexOfFirst { it.id == entry.id }
        if (index >= 0) entries[index] = entry else {
            entries.addFirst(entry)
            while (entries.size > maxEntries) entries.removeLast()
        }
        persist(write = entry.outcome != Outcome.RUNNING)
    }

    @Synchronized fun clear() { entries.clear(); persist() }

    @Synchronized fun observe(listener: (List<LogEntry>) -> Unit) { listeners.add(listener); listener(entries.toList()) }

    private fun persist(write: Boolean = true) {
        val snapshot = entries.toList()
        listeners.forEach { it(snapshot) }
        if (write) runCatching { file?.writeText(snapshot.joinToString("\n") { gson.toJson(it) }) }
    }
}
