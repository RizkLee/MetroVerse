/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.cache

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private val googleResizePathSuffix = Regex("""=w\d+-h\d+[^/?#]*$""")

/**
 * Normalizes Coil cache keys / URLs so resized variants of the same image share the same
 * priority classification without causing duplicate tier entries.
 */
internal fun normalizeImageCacheKey(rawKey: String?): String? {
    val trimmed = rawKey?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val parsed = trimmed.toHttpUrlOrNull() ?: return trimmed
    val host = parsed.host.lowercase()
    if (host.endsWith("googleusercontent.com") || host.endsWith("ggpht.com") || host.endsWith("ytimg.com")) {
        val cleaned = trimmed.replace(googleResizePathSuffix, "")
        if (cleaned.isNotEmpty()) return cleaned
    }
    return trimmed
}

/**
 * Classifies artwork disk cache keys so podcast episode-specific artwork is placed in a lower-priority
 * disk cache tier that gets evicted before music covers and podcast show covers.
 */
@Singleton
class PodcastImageCachePolicy @Inject constructor() {
    private val primaryUrls = ConcurrentHashMap.newKeySet<String>()
    private val episodeOnlyUrls = ConcurrentHashMap.newKeySet<String>()

    fun protectPrimaryUrl(url: String?) {
        val normalized = normalizeImageCacheKey(url) ?: return
        primaryUrls.add(normalized)
        episodeOnlyUrls.remove(normalized)
    }

    fun protectPrimaryUrls(urls: Iterable<String>) {
        urls.forEach(::protectPrimaryUrl)
    }

    fun registerEpisodeArtwork(
        episodeUrl: String?,
        showArtworkUrl: String?,
    ) {
        val normalizedShow = normalizeImageCacheKey(showArtworkUrl)
        if (normalizedShow != null) {
            primaryUrls.add(normalizedShow)
            episodeOnlyUrls.remove(normalizedShow)
        }
        val normalizedEpisode = normalizeImageCacheKey(episodeUrl) ?: return
        if (normalizedEpisode == normalizedShow) return
        if (!primaryUrls.contains(normalizedEpisode)) {
            episodeOnlyUrls.add(normalizedEpisode)
        }
    }

    fun registerEpisodeUrls(urls: Iterable<String>) {
        urls.forEach { raw ->
            val normalized = normalizeImageCacheKey(raw) ?: return@forEach
            if (!primaryUrls.contains(normalized)) {
                episodeOnlyUrls.add(normalized)
            }
        }
    }

    fun isLowPriority(key: String): Boolean {
        val normalized = normalizeImageCacheKey(key) ?: return false
        if (primaryUrls.contains(normalized)) return false
        return episodeOnlyUrls.contains(normalized)
    }
}
