/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.utils

import android.content.Context
import java.io.File
import java.security.MessageDigest

internal object ArtistPageDiskCache {
    private const val SUBDIR = "artist_page_cache"
    internal const val MAX_ENTRIES = 64
    private val lock = Any()

    fun read(context: Context, artistId: String): String? =
        readFromCacheDir(context.cacheDir, artistId)

    fun write(context: Context, artistId: String, json: String) {
        writeToCacheDir(context.cacheDir, artistId, json)
    }

    fun clear(context: Context) {
        clearCacheDir(context.cacheDir)
    }

    internal fun readFromCacheDir(cacheDir: File?, artistId: String): String? {
        val dir = cacheDir?.let { File(it, SUBDIR) } ?: return null
        if (artistId.isBlank()) return null
        val target = File(dir, fileNameFor(artistId))
        return synchronized(lock) {
            if (!target.isFile) return@synchronized null
            runCatching {
                val text = target.readText()
                target.setLastModified(System.currentTimeMillis())
                text.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
    }

    internal fun writeToCacheDir(
        cacheDir: File?,
        artistId: String,
        json: String,
        maxEntries: Int = MAX_ENTRIES,
        clockMs: () -> Long = System::currentTimeMillis,
    ) {
        val dir = cacheDir?.let { File(it, SUBDIR) } ?: return
        if (artistId.isBlank() || json.isBlank()) return
        val target = File(dir, fileNameFor(artistId))
        val temp = File(dir, "${target.name}.tmp")
        synchronized(lock) {
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                temp.writeText(json)
                if (!temp.renameTo(target)) {
                    target.writeText(json)
                    temp.delete()
                }
                target.setLastModified(clockMs())
                pruneOldEntriesLocked(dir, maxEntries)
            }.onFailure {
                runCatching { temp.delete() }
            }
        }
    }

    internal fun clearCacheDir(cacheDir: File?) {
        val dir = cacheDir?.let { File(it, SUBDIR) } ?: return
        synchronized(lock) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    private fun pruneOldEntriesLocked(dir: File, maxEntries: Int) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") } ?: return
        if (files.size <= maxEntries) return
        files
            .sortedBy { it.lastModified() }
            .take(files.size - maxEntries)
            .forEach { runCatching { it.delete() } }
    }

    private fun fileNameFor(artistId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(artistId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) } + ".json"
    }
}
