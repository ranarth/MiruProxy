package com.ranarth.miruproxy.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LineKind { PLAIN, HEADER, OK, CACHE, WARN, ERROR }

/** [badge] adalah bagian teks yang diberi warna; [entryId] dipakai untuk membuka detail. */
data class TermLine(val text: String, val kind: LineKind = LineKind.PLAIN, val badge: String = "", val entryId: String? = null)

/** Jeda tanpa aktivitas yang menutup satu batch (IDLE_MS di pretty-log.mjs). */
const val SESSION_IDLE_MS = 4500L

private class Slot(val number: Int, val bytes: Int) {
    var fails = 0
    val reasons = LinkedHashMap<String, Int>()
    var last: LogEntry? = null
    var okAttempt: Attempt? = null
    val tag get() = "#$number($bytes)"
}

/**
 * Menyusun log terstruktur menjadi stream bergaya pretty-log.mjs.
 * Baris RPM/RPD adalah counter lokal/telemetri sesi, bukan kuota resmi realtime dari server.
 */
fun buildTerminal(entries: List<LogEntry>, now: Long, english: Boolean, errorsOnly: Boolean = false): List<TermLine> {
    fun t(id: String, en: String) = if (english) en else id
    val clock = SimpleDateFormat("HH:mm:ss", Locale.US)
    fun time(ms: Long) = clock.format(Date(ms))
    fun sec(ms: Long) = "%.1fs".format(Locale.US, ms / 1000.0)
    fun count(n: Int) = if (n < 1000) "$n" else "%.1fk".format(Locale.US, n / 1000.0)

    val sessions = mutableListOf<MutableList<LogEntry>>()
    var end = 0L
    var running = false
    for (e in entries.sortedBy { it.timestamp }) {
        if (sessions.isEmpty() || (!running && e.timestamp - end > SESSION_IDLE_MS)) {
            sessions.add(mutableListOf()); end = 0; running = false
        }
        sessions.last().add(e)
        end = maxOf(end, e.timestamp + e.durationMs)
        running = running || e.outcome == Outcome.RUNNING
    }

    var okTotal = 0
    val result = mutableListOf<TermLine>()
    for (session in sessions) {
        val start = session.first().timestamp
        val lastEnd = session.maxOf { it.timestamp + it.durationMs }
        val slots = LinkedHashMap<Int, Slot>()
        val bySlot = HashMap<String, Slot>()
        val events = mutableListOf<Pair<Long, TermLine>>()

        for (e in session) {
            var slot = bySlot[e.slot]
            if (slot == null || slot.last?.outcome == Outcome.SUCCESS) {
                slot = Slot(slots.size + 1, e.bytes)
                slots[slot.number] = slot
                bySlot[e.slot] = slot
                val label = if (e.chunks > 1) "SPLIT x${e.chunks}" else t("kirim...", "sending...")
                events += e.timestamp to TermLine("${time(e.timestamp)} ${slot.tag} $label", entryId = e.id)
            }
            slot.last = e
            val firstModel = e.attempts.firstOrNull()?.model
            fun add(at: Long, kind: LineKind, badge: String, rest: String, chunk: String = "") {
                val part = if (chunk.isEmpty()) "" else " $chunk"
                events += at to TermLine("${time(at)} ${slot.tag}$part $badge$rest", kind, badge, e.id)
            }
            for (a in e.attempts) {
                val at = if (a.at > 0) a.at else e.timestamp
                val model = if (a.model.isNotEmpty() && a.model != firstModel) " [${a.model.uppercase()}]" else ""
                when (a.outcome) {
                    "OK" -> {
                        slot.okAttempt = a
                        if (e.chunks > 1) add(at, LineKind.OK, "OK", " ${sec(a.durationMs)} [${a.model.uppercase()}]", a.chunk)
                    }
                    "CACHE" -> if (e.chunks > 1) add(at, LineKind.CACHE, "CACHE", "", a.chunk)
                    "JOIN" -> add(at, LineKind.CACHE, "JOIN", "", a.chunk)
                    else -> {
                        val badge = when (a.outcome) {
                            "HTTP" -> "${a.status}"
                            "COOLDOWN" -> "429"
                            "BAD OUTPUT" -> a.detail.substringBefore(' ').ifEmpty { "BAD-OUTPUT" }
                            else -> a.outcome
                        }
                        slot.fails++
                        slot.reasons[badge] = (slot.reasons[badge] ?: 0) + 1
                        val kind = if (badge == "429" || badge == "ERR") LineKind.ERROR else LineKind.WARN
                        add(at, kind, badge, " ${sec(a.durationMs)}$model ${t("(gagal ${slot.fails}x)", "(failed ${slot.fails}x)")}", a.chunk)
                    }
                }
            }
            val done = e.timestamp + e.durationMs
            when {
                e.outcome == Outcome.SUCCESS -> {
                    okTotal++
                    val out = if (e.out.isEmpty()) "" else " out=${e.out}"
                    when {
                        e.cache == "HIT" -> add(done, LineKind.CACHE, "CACHE", " [ok:$okTotal]")
                        e.chunks > 1 -> add(done, LineKind.OK, "MERGED OK", " ${sec(e.durationMs)}$out [ok:$okTotal]")
                        else -> add(done, LineKind.OK, "OK", " ${sec(slot.okAttempt?.durationMs ?: e.durationMs)} [${e.model.uppercase()}]$out [ok:$okTotal]")
                    }
                }
                e.outcome != Outcome.RUNNING && e.attempts.isEmpty() -> add(done, LineKind.ERROR, "ERR", " ${e.error}")
            }
        }

        val lines = mutableListOf(TermLine("===== [START: ${time(start)}] =====", LineKind.HEADER))
        lines += events.sortedBy { it.first }.map { it.second }
        val closed = session !== sessions.last() ||
            (session.none { it.outcome == Outcome.RUNNING } && now - lastEnd >= SESSION_IDLE_MS)
        if (closed) {
            lines += TermLine("===== [STATUS] =====", LineKind.HEADER)
            var good = 0
            var cached = 0
            var failed = 0
            for (slot in slots.values) {
                val e = slot.last!!
                val retry = if (slot.fails > 0) "retry ${slot.fails}x" else ""
                if (e.outcome == Outcome.SUCCESS && e.cache == "HIT") {
                    good++; cached++
                    lines += TermLine("${slot.tag} Cache", LineKind.CACHE, "Cache", e.id)
                } else if (e.outcome == Outcome.SUCCESS) {
                    good++
                    val parts = listOf(sec(e.durationMs), e.model.uppercase(), if (e.out.isEmpty()) "" else "out=${e.out}", retry)
                    lines += TermLine("${slot.tag} Success (${parts.filter { it.isNotEmpty() }.joinToString(", ")})", LineKind.OK, "Success", e.id)
                } else {
                    failed++
                    val why = slot.reasons.entries.joinToString(", ") { "${it.key}×${it.value}" }.ifEmpty { e.outcome.name }
                    lines += TermLine("${slot.tag} Failed: $why", LineKind.ERROR, "Failed", e.id)
                }
            }
            val extra = (if (cached > 0) " | $cached cache" else "") + (if (failed > 0) " | $failed Failed" else "")
            lines += TermLine("Total: $good/${slots.size} OK$extra | ${Math.round((lastEnd - start) / 1000.0)}s",
                if (failed > 0) LineKind.ERROR else LineKind.OK)
            // Hasil dari cache tidak memakai token baru.
            val billed = session.filter { it.cache != "HIT" }
            val input = billed.sumOf { it.promptTokens ?: 0 }
            val output = billed.sumOf { it.completionTokens ?: 0 }
            if (input + output > 0) lines += TermLine("Tokens: ${count(input + output)} (in ${count(input)} / out ${count(output)})")
            val usage = session.filter { it.outcome != Outcome.RUNNING }.maxByOrNull { it.timestamp + it.durationMs }?.usage.orEmpty()
            if (usage.isNotEmpty()) {
                lines += TermLine("Models: " + usage.entries.joinToString(" | ") { "${it.key.uppercase()} RPM=${it.value.rpm} RPD=${it.value.rpd}" })
            }
            val failModels = session.flatMap { it.attempts }.filter { it.outcome in setOf("HTTP", "TO", "ERR", "BAD OUTPUT") }
                .groupingBy { it.model.uppercase() }.eachCount()
            if (failModels.isNotEmpty()) {
                lines += TermLine("Fail models: " + failModels.entries.joinToString(" | ") { "${it.key}=${it.value}" }, LineKind.WARN)
            }
            lines += TermLine("====[DONE]====", LineKind.HEADER)
        }
        if (!errorsOnly) result += lines
        else {
            val errors = lines.filter { it.kind == LineKind.ERROR || it.kind == LineKind.WARN }
            if (errors.isNotEmpty()) result += listOf(lines.first()) + errors
        }
    }
    return result
}
