package com.ranarth.miruproxy.core

import com.google.gson.JsonElement
import com.google.gson.JsonParser

/** JSON yang ditemukan di dalam teks; [start] sampai [end] (eksklusif) adalah posisinya di teks asli. */
data class ExtractedJson(val json: JsonElement, val start: Int, val end: Int)

private val THOUGHT = Regex("<(think|thought)>.*?</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

private fun closing(text: String, open: Int): Int {
    var depth = 0
    var inString = false
    var i = open
    while (i < text.length) {
        val c = text[i]
        if (inString) {
            if (c == '\\') i++ else if (c == '"') inString = false
        } else when (c) {
            '"' -> inString = true
            '{', '[' -> depth++
            '}', ']' -> if (--depth == 0) return i
        }
        i++
    }
    return -1
}

/**
 * Mengambil objek atau array JSON terbesar dari balasan model: tahan code fence, teks
 * pembuka/penutup, dan blok <thought>. JSON yang terpotong mengembalikan null, agar
 * potongan dalamnya tidak dianggap sebagai jawaban lengkap.
 */
fun extractJson(raw: String): ExtractedJson? {
    val text = THOUGHT.replace(raw) { " ".repeat(it.value.length) } // posisi karakter tetap
    var best: ExtractedJson? = null
    var i = 0
    while (i < text.length) {
        if (text[i] != '{' && text[i] != '[') { i++; continue }
        var next = i + 1
        while (next < text.length && text[next].isWhitespace()) next++
        // Kurung di dalam kalimat biasa seperti "[catatan]" dilewati.
        if (next >= text.length || text[next] !in "\"{[}]-0123456789") { i++; continue }
        val end = closing(text, i)
        if (end < 0) return null
        val parsed = runCatching { JsonParser.parseString(text.substring(i, end + 1)) }.getOrNull()
        if (parsed != null && (parsed.isJsonObject || parsed.isJsonArray)) {
            if (best == null || end + 1 - i > best.end - best.start) best = ExtractedJson(parsed, i, end + 1)
            i = end + 1
        } else i++
    }
    return best
}
