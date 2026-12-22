package com.ranarth.miruproxy.core

import com.google.gson.Gson
import java.io.File
import java.security.MessageDigest

data class CacheEntry(val body: String = "", val model: String = "", val provider: String = "", val at: Long = 0)

fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

/** Adaptasi cache-store.mjs: TTL, batas 500 entri, tulis atomik lewat file .tmp. */
class CacheManager(private val file: File?, private val maxSize: Int = 500, private val now: () -> Long = System::currentTimeMillis) {
    private data class Row(val key: String = "", val entry: CacheEntry = CacheEntry())

    private val gson = Gson()
    private val map = LinkedHashMap<String, CacheEntry>()

    init {
        runCatching {
            if (file?.exists() == true) gson.fromJson(file.readText(), Array<Row>::class.java)?.forEach { map[it.key] = it.entry }
        }
    }

    @Synchronized fun get(key: String, ttlHours: Int): CacheEntry? {
        val e = map[key] ?: return null
        if (now() - e.at > ttlHours * 3_600_000L) { map.remove(key); return null }
        return e
    }

    @Synchronized fun put(key: String, entry: CacheEntry) {
        map.remove(key)
        map[key] = entry.copy(at = now())
        while (map.size > maxSize) map.remove(map.keys.first())
        save()
    }

    @Synchronized fun clear() { map.clear(); file?.delete() }

    @get:Synchronized val size: Int get() = map.size

    private fun save() {
        val target = file ?: return
        runCatching {
            val tmp = File(target.path + ".tmp")
            tmp.writeText(gson.toJson(map.map { Row(it.key, it.value) }))
            if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
        }
    }
}
