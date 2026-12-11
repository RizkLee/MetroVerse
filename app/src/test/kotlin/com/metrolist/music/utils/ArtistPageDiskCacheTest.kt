/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArtistPageDiskCacheTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `writeToCacheDir enforces maxEntries and evicts oldest entry`() {
        val cacheDir = tempFolder.newFolder("cache")
        var clock = 1_000L

        ArtistPageDiskCache.writeToCacheDir(cacheDir, "artist_1", """{"id":"1"}""", maxEntries = 2) { clock++ }
        ArtistPageDiskCache.writeToCacheDir(cacheDir, "artist_2", """{"id":"2"}""", maxEntries = 2) { clock++ }
        ArtistPageDiskCache.writeToCacheDir(cacheDir, "artist_3", """{"id":"3"}""", maxEntries = 2) { clock++ }

        assertNull(ArtistPageDiskCache.readFromCacheDir(cacheDir, "artist_1"))
        assertEquals("""{"id":"2"}""", ArtistPageDiskCache.readFromCacheDir(cacheDir, "artist_2"))
        assertEquals("""{"id":"3"}""", ArtistPageDiskCache.readFromCacheDir(cacheDir, "artist_3"))

        ArtistPageDiskCache.clearCacheDir(cacheDir)
        assertNull(ArtistPageDiskCache.readFromCacheDir(cacheDir, "artist_2"))
        assertNull(ArtistPageDiskCache.readFromCacheDir(cacheDir, "artist_3"))
    }

    @Test
    fun `computeDecodeSampleSize downsamples oversized images within bound`() {
        assertEquals(1, computeDecodeSampleSize(400, 300, maxDim = 512))
        assertEquals(1, computeDecodeSampleSize(512, 512, maxDim = 512))
        val sample3000 = computeDecodeSampleSize(3000, 3000, maxDim = 512)
        assertTrue(sample3000 >= 4)
        assertTrue(3000 / sample3000 <= 1024)
        assertEquals(1, computeDecodeSampleSize(0, 1000, maxDim = 512))
    }
}
