package com.tubelens.app.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Stores API responses on the phone so repeat visits cost no quota.
 * Stale copies are also used when YouTube errors (for example, when the daily quota runs out).
 */
class ApiCache(context: Context) {
    private class Entry(val savedAt: Long, val body: String)

    private val dir = File(context.cacheDir, "api")
    private val memory = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean = size > 80
    }

    @Synchronized
    fun fresh(key: String, maxAgeMs: Long): String? =
        read(key)?.takeIf { System.currentTimeMillis() - it.savedAt <= maxAgeMs }?.body

    @Synchronized
    fun stale(key: String): String? = read(key)?.body

    @Synchronized
    fun put(key: String, body: String) {
        val entry = Entry(System.currentTimeMillis(), body)
        memory[key] = entry
        try {
            dir.mkdirs()
            File(dir, fileName(key)).writeText("${entry.savedAt}\n$body")
            prune()
        } catch (e: Exception) {
            // Cache is best effort.
        }
    }

    @Synchronized
    fun clear() {
        memory.clear()
        dir.deleteRecursively()
    }

    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private fun read(key: String): Entry? {
        memory[key]?.let { return it }
        val f = File(dir, fileName(key))
        if (!f.exists()) return null
        return try {
            val text = f.readText()
            val nl = text.indexOf('\n')
            if (nl < 0) null else Entry(text.substring(0, nl).toLong(), text.substring(nl + 1)).also { memory[key] = it }
        } catch (e: Exception) {
            null
        }
    }

    private fun prune() {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }

    private fun fileName(key: String): String =
        MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_FILES = 400
    }
}
