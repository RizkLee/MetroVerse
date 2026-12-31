/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.podcast

import java.net.URI
import java.time.LocalDateTime
import java.util.Locale

internal data class ApplePodcastFallbackEpisode(
    val guid: String?,
    val title: String,
    val mediaUrl: String,
    val durationSeconds: Int,
    val artworkUrl: String?,
    val shareUrl: String?,
    val description: String?,
    val publishedAt: LocalDateTime?,
)

internal data class ApplePodcastFallbackFeed(
    val title: String,
    val author: String?,
    val artworkUrl: String?,
    val websiteUrl: String?,
    val language: String?,
    val episodes: List<ApplePodcastFallbackEpisode>,
)

internal fun isHtmlOrBlockedFeedPayload(contentType: String?, body: String): Boolean {
    val normalizedType = contentType?.lowercase(Locale.ROOT).orEmpty()
    if (normalizedType.contains("text/html") || normalizedType.contains("application/xhtml+xml")) {
        return true
    }
    val trimmed = body.removePrefix("\uFEFF").trimStart()
    val head = trimmed.take(2048).lowercase(Locale.ROOT)
    if (head.startsWith("<!doctype html") || head.startsWith("<html")) {
        return true
    }
    val looksLikeFeedXml = head.contains("<rss") || head.contains("<feed") || head.contains("<channel")
    if (!looksLikeFeedXml && (head.contains("<title>403") || head.contains("403 · 无法访问"))) {
        return true
    }
    return false
}

internal fun normalizeFeedLookupKey(url: String): String {
    val trimmed = url.trim()
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed.lowercase(Locale.ROOT).trimEnd('/')
    val host = uri.host?.lowercase(Locale.ROOT) ?: return trimmed.lowercase(Locale.ROOT).trimEnd('/')
    val port = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
    val path = uri.normalize().rawPath.orEmpty().trimEnd('/')
    val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
    return "$host$port$path$query"
}

internal fun inferFallbackPodcastLanguage(title: String?, description: String?): String? {
    val sample = "${title.orEmpty()} ${description.orEmpty()}"
    var hasCjk = false
    for (ch in sample) {
        when (ch) {
            in '\u3040'..'\u30FF' -> return null // Japanese Kana
            in '\uAC00'..'\uD7AF' -> return null // Korean Hangul
            in '\u4E00'..'\u9FFF' -> hasCjk = true
        }
    }
    return if (hasCjk) "zh" else null
}

internal fun parseAppleEpisodeLookup(
    response: ApplePodcastEpisodeLookupResponse,
    feedUrl: String,
    fallbackArtworkUrl: String?,
    fallbackTitle: String?,
): ApplePodcastFallbackFeed? {
    val channel = response.results.firstOrNull {
        it.wrapperType.equals("track", ignoreCase = true) ||
            it.wrapperType.equals("collection", ignoreCase = true)
    }
    val episodes = response.results.asSequence()
        .filter { it.wrapperType.equals("podcastEpisode", ignoreCase = true) }
        .mapNotNull { item ->
            val mediaUrl = item.episodeUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val durationSeconds = item.trackTimeMillis?.takeIf { it > 0L }?.let { (it / 1_000L).toInt() } ?: -1
            val artwork = sanitizePodcastArtworkUrl(item.artworkUrl600)
                ?: sanitizePodcastArtworkUrl(item.artworkUrl160)
                ?: sanitizePodcastArtworkUrl(item.artworkUrl100)
            val description = item.description?.trim()?.takeIf { it.isNotEmpty() }
                ?: item.shortDescription?.trim()?.takeIf { it.isNotEmpty() }
            ApplePodcastFallbackEpisode(
                guid = item.episodeGuid?.trim()?.takeIf { it.isNotEmpty() },
                title = item.trackName.trim(),
                mediaUrl = mediaUrl,
                durationSeconds = durationSeconds,
                artworkUrl = artwork,
                shareUrl = item.trackViewUrl?.trim()?.takeIf { it.isNotEmpty() },
                description = description,
                publishedAt = parsePodcastDate(item.releaseDate),
            )
        }
        .toList()
    if (episodes.isEmpty()) return null

    val title = channel?.collectionName?.trim()?.takeIf { it.isNotEmpty() }
        ?: fallbackTitle?.trim()?.takeIf { it.isNotEmpty() }
        ?: feedUrl
    val author = channel?.artistName?.trim()?.takeIf { it.isNotEmpty() }
    val artwork = resolvePodcastChannelArtworkUrl(
        itunesImage = channel?.artworkUrl600,
        rssImage = channel?.artworkUrl100,
        fallbackArtwork = fallbackArtworkUrl,
        existingArtwork = null,
    )
    val websiteUrl = channel?.collectionViewUrl?.trim()?.takeIf { it.isNotEmpty() }
    val sampleDescription = episodes.firstOrNull { !it.description.isNullOrBlank() }?.description
    return ApplePodcastFallbackFeed(
        title = title,
        author = author,
        artworkUrl = artwork,
        websiteUrl = websiteUrl,
        language = inferFallbackPodcastLanguage(title, sampleDescription),
        episodes = episodes,
    )
}
