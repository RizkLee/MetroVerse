/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.utils

import com.metrolist.music.cache.PodcastImageCachePolicy
import com.metrolist.music.cache.normalizeImageCacheKey
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ResizableImageDiskCachePriorityTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `policy protects show cover and classifies episode-only artwork across resize variants`() {
        val policy = PodcastImageCachePolicy()
        val showUrl = "https://lh3.googleusercontent.com/show-cover=w544-h544-l90-rj"
        val epUrl = "https://example.com/episodes/ep123.jpg"

        policy.registerEpisodeArtwork(episodeUrl = showUrl, showArtworkUrl = showUrl)
        assertFalse(policy.isLowPriority(showUrl))
        assertFalse(policy.isLowPriority("https://lh3.googleusercontent.com/show-cover=w200-h200-l90-rj"))
        assertEquals("https://lh3.googleusercontent.com/show-cover", normalizeImageCacheKey(showUrl))

        policy.registerEpisodeArtwork(episodeUrl = epUrl, showArtworkUrl = showUrl)
        assertTrue(policy.isLowPriority(epUrl))
        assertFalse(policy.isLowPriority(showUrl))
    }

    @Test
    fun `tiered disk cache evicts podcast episode covers before primary artwork`() {
        val primaryDir = tempFolder.newFolder("coil_primary").toOkioPath()
        val lowDir = tempFolder.newFolder("coil_episodes").toOkioPath()
        val policy = PodcastImageCachePolicy()
        val showCover = "https://cdn.example.com/show.jpg"
        val epCover = "https://cdn.example.com/ep1.jpg"
        policy.registerEpisodeArtwork(episodeUrl = epCover, showArtworkUrl = showCover)

        // Small budget (64 KB) so we can verify primary protection under pressure
        val budget = 64L * 1024L
        val cache =
            ResizableImageDiskCache(
                directory = primaryDir,
                maxSizeBytes = budget,
                lowPriorityDirectory = lowDir,
                isLowPriorityKey = policy::isLowPriority,
                maxLowPriorityFraction = 0.5,
            )
        try {
            fun writeEntry(key: String, byteCount: Int) {
                val editor = cache.openEditor(key)
                assertNotNull("Expected editor for $key", editor)
                cache.fileSystem.write(editor!!.data) {
                    write(ByteArray(byteCount) { 0x2A })
                }
                editor.commitAndOpenSnapshot()?.close()
            }

            // Fill episode tier first (~24 KB)
            writeEntry(epCover, 24 * 1024)
            cache.openSnapshot(epCover).also { snap ->
                assertNotNull(snap)
                snap?.close()
            }

            // Fill primary tier with music & show covers pushing total > budget (~50 KB primary + 24 KB ep > 64 KB)
            writeEntry(showCover, 50 * 1024)

            assertTrue("Total size ${cache.size} should stay within budget $budget", cache.size <= budget)
            cache.openSnapshot(showCover).also { snap ->
                assertNotNull("Primary show cover must survive eviction", snap)
                snap?.close()
            }
            assertNull("Low-priority episode cover should be evicted first", cache.openSnapshot(epCover))
        } finally {
            cache.shutdown()
        }
    }

    @Test
    fun `cross-tier snapshot fallback succeeds even after key protection changes`() {
        val primaryDir = tempFolder.newFolder("coil_primary_fb").toOkioPath()
        val lowDir = tempFolder.newFolder("coil_episodes_fb").toOkioPath()
        val policy = PodcastImageCachePolicy()
        val sharedUrl = "https://cdn.example.com/shared.jpg"
        policy.registerEpisodeUrls(listOf(sharedUrl))

        val cache =
            ResizableImageDiskCache(
                directory = primaryDir,
                maxSizeBytes = 1024L * 1024L,
                lowPriorityDirectory = lowDir,
                isLowPriorityKey = policy::isLowPriority,
            )
        try {
            val editor = cache.openEditor(sharedUrl)!!
            cache.fileSystem.write(editor.data) { writeUtf8("cover-data") }
            editor.commit()

            // Reclassify as primary afterward; snapshot must still hit via fallback
            policy.protectPrimaryUrl(sharedUrl)
            assertFalse(policy.isLowPriority(sharedUrl))
            val snap = cache.openSnapshot(sharedUrl)
            assertNotNull(snap)
            snap?.close()

            cache.clear()
            assertEquals(0L, cache.size)
        } finally {
            cache.shutdown()
        }
    }
}
