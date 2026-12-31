/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.podcast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplePodcastEpisodeFallbackTest {
    @Test
    fun `detects Xiaoyuzhou 403 HTML page even when returned with HTTP 200`() {
        val html = """
            <!doctype html>
            <html lang="zh-CN">
              <head><title>403 · 无法访问</title></head>
              <body>暂时无法访问此页面</body>
            </html>
        """.trimIndent()
        assertTrue(isHtmlOrBlockedFeedPayload("text/html; charset=utf-8", html))
        assertTrue(isHtmlOrBlockedFeedPayload(null, html))
        assertTrue(isHtmlOrBlockedFeedPayload("application/xhtml+xml", "<root/>"))
        assertTrue(isHtmlOrBlockedFeedPayload(null, "\uFEFF<html><title>403</title></html>"))
    }

    @Test
    fun `does not flag valid RSS or Atom XML payloads`() {
        val rss = """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"><channel><title>Show</title></channel></rss>"""
        val atom = """<?xml version="1.0"?><feed xmlns="http://www.w3.org/2005/Atom"><title>Show</title></feed>"""
        assertFalse(isHtmlOrBlockedFeedPayload("application/rss+xml; charset=utf-8", rss))
        assertFalse(isHtmlOrBlockedFeedPayload("text/xml", atom))
    }

    @Test
    fun `normalizeFeedLookupKey ignores scheme casing and trailing slashes`() {
        assertEquals(
            "feed.xyzfm.space/wb39te6k9gqw",
            normalizeFeedLookupKey("https://Feed.XYZFM.space/wb39te6k9gqw/"),
        )
        assertEquals(
            normalizeFeedLookupKey("http://example.com/feed.xml?a=1"),
            normalizeFeedLookupKey("https://EXAMPLE.COM/feed.xml?a=1"),
        )
    }

    @Test
    fun `inferFallbackPodcastLanguage detects Chinese without misclassifying Japanese or Korean`() {
        assertEquals("zh", inferFallbackPodcastLanguage("资讯早7点", "今天的新闻"))
        assertNull(inferFallbackPodcastLanguage("日本語のポッドキャスト", "漢字も含む"))
        assertNull(inferFallbackPodcastLanguage("한국어 팟캐스트", "漢字"))
        assertNull(inferFallbackPodcastLanguage("Daily Tech News", "English podcast"))
    }

    @Test
    fun `parseAppleEpisodeLookup maps channel metadata and playable episodes`() {
        val response = ApplePodcastEpisodeLookupResponse(
            resultCount = 3,
            results = listOf(
                ApplePodcastEpisodeLookupResult(
                    wrapperType = "track",
                    collectionId = 1794422481L,
                    collectionName = "资讯早7点",
                    artistName = "王子Wz",
                    artworkUrl600 = "https://example.com/show.jpg",
                    collectionViewUrl = "https://podcasts.apple.com/cn/podcast/id1794422481",
                    feedUrl = "https://feed.xyzfm.space/wb39te6k9gqw",
                ),
                ApplePodcastEpisodeLookupResult(
                    wrapperType = "podcastEpisode",
                    trackName = "1231 明年再会",
                    episodeGuid = "6b352f5790045df5cbfb5c61",
                    episodeUrl = "https://dts-api.xiaoyuzhoufm.com/track/a/b/media.xyzcdn.net/a/b.m4a",
                    trackTimeMillis = 979_000L,
                    artworkUrl600 = "https://example.com/ep.jpg",
                    trackViewUrl = "https://podcasts.apple.com/cn/podcast/ep",
                    description = "今天是2026年12月31日",
                    releaseDate = "2026-12-30T23:00:00Z",
                ),
                ApplePodcastEpisodeLookupResult(
                    wrapperType = "podcastEpisode",
                    trackName = "Missing Audio",
                    episodeUrl = "  ",
                ),
            ),
        )

        val parsed = parseAppleEpisodeLookup(
            response = response,
            feedUrl = "https://feed.xyzfm.space/wb39te6k9gqw",
            fallbackArtworkUrl = null,
            fallbackTitle = null,
        )
        assertNotNull(parsed)
        assertEquals("资讯早7点", parsed!!.title)
        assertEquals("王子Wz", parsed.author)
        assertEquals("https://example.com/show.jpg", parsed.artworkUrl)
        assertEquals("zh", parsed.language)
        assertEquals(1, parsed.episodes.size)

        val episode = parsed.episodes.first()
        assertEquals("6b352f5790045df5cbfb5c61", episode.guid)
        assertEquals("1231 明年再会", episode.title)
        assertEquals(979, episode.durationSeconds)
        assertEquals("https://example.com/ep.jpg", episode.artworkUrl)
        assertNotNull(episode.publishedAt)
    }

    @Test
    fun `parseAppleEpisodeLookup returns null when no playable episodes exist`() {
        val response = ApplePodcastEpisodeLookupResponse(
            resultCount = 1,
            results = listOf(
                ApplePodcastEpisodeLookupResult(wrapperType = "track", collectionName = "Empty"),
            ),
        )
        assertNull(
            parseAppleEpisodeLookup(
                response = response,
                feedUrl = "https://example.com/feed.xml",
                fallbackArtworkUrl = null,
                fallbackTitle = null,
            ),
        )
    }
}
