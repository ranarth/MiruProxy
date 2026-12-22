package com.ranarth.miruproxy

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class Lang {
    ID, EN;

    companion object {
        fun ofDevice() = if (Locale.getDefault().language in setOf("in", "id")) ID else EN
    }
}

/** State Compose: mengganti bahasa langsung menggambar ulang semua teks. */
object I18n {
    var lang by mutableStateOf(Lang.ID)
}

fun tr(id: String, en: String): String = if (I18n.lang == Lang.ID) id else en

/** Pesan dari modul inti ditulis dalam bahasa Inggris; di sini diterjemahkan saat ditampilkan. */
private val CORE_MESSAGES = listOf(
    "Primary model is not selected on the Home page" to "Primary model belum dipilih di Beranda",
    "All attempts failed" to "Semua percobaan gagal",
    "Request cancelled" to "Request dibatalkan",
    "API key is disabled or deleted" to "API key nonaktif atau sudah dihapus",
    "API key is not active" to "API key tidak aktif",
    "Key already rejected by provider" to "Key sudah ditolak provider",
    "Waiting for rate limit cooldown" to "Menunggu cooldown rate limit",
    "Rate limited, local cooldown active" to "Kena rate limit, cooldown lokal aktif",
    "Network error" to "Kesalahan jaringan",
    "Upstream timeout" to "Server provider timeout",
    "Invalid URL" to "URL tidak valid",
    "URL must be complete, e.g. https://host/v1" to "URL harus lengkap, contoh https://host/v1",
    "URL must not contain user info or a query" to "URL tidak boleh memuat user info atau query",
    "Plain HTTP is only allowed for 127.0.0.1/localhost" to "HTTP tanpa TLS hanya untuk 127.0.0.1/localhost",
    "Use https://" to "Gunakan https://",
)

fun localize(message: String): String =
    if (I18n.lang == Lang.EN) message else CORE_MESSAGES.fold(message) { text, (en, id) -> text.replace(en, id) }
