package com.metrolist.music.constants

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleMusicArtworkDefaultsMigrationTest {
    @Test
    fun `fresh install enables animated covers and artist artwork at 1080p`() {
        val prefs = mutablePreferencesOf()

        migrateAppleMusicArtworkDefaultsIfNeeded(prefs)

        assertEquals(true, prefs[EnableAnimatedCoversKey])
        assertEquals(AnimatedCoverResolution.HIGH_1080.name, prefs[AnimatedCoverResolutionKey])
        assertEquals(true, prefs[EnableAppleMusicArtistImagesKey])
        assertEquals(true, prefs[EnableAppleMusicArtistVideosKey])
        assertEquals(AnimatedCoverResolution.HIGH_1080.name, prefs[AppleMusicArtistVideoResolutionKey])
        assertEquals(true, prefs[AppleMusicArtworkDefaultsV134MigratedKey])
    }

    @Test
    fun `upgrade preserves explicit user choices while filling unset defaults`() {
        val prefs =
            mutablePreferencesOf(
                EnableAnimatedCoversKey to false,
                AnimatedCoverResolutionKey to AnimatedCoverResolution.ORIGINAL.name,
                EnableAppleMusicArtistVideosKey to true,
            )

        migrateAppleMusicArtworkDefaultsIfNeeded(prefs)

        assertEquals(false, prefs[EnableAnimatedCoversKey])
        assertEquals(AnimatedCoverResolution.ORIGINAL.name, prefs[AnimatedCoverResolutionKey])
        assertEquals(true, prefs[EnableAppleMusicArtistImagesKey])
        assertEquals(true, prefs[EnableAppleMusicArtistVideosKey])
        assertEquals(AnimatedCoverResolution.HIGH_1080.name, prefs[AppleMusicArtistVideoResolutionKey])
        assertEquals(true, prefs[AppleMusicArtworkDefaultsV134MigratedKey])
    }

    @Test
    fun `blank stored resolution is replaced with HIGH_1080 during migration`() {
        val prefs =
            mutablePreferencesOf(
                AnimatedCoverResolutionKey to "   ",
                AppleMusicArtistVideoResolutionKey to "",
            )

        migrateAppleMusicArtworkDefaultsIfNeeded(prefs)

        assertEquals(AnimatedCoverResolution.HIGH_1080.name, prefs[AnimatedCoverResolutionKey])
        assertEquals(AnimatedCoverResolution.HIGH_1080.name, prefs[AppleMusicArtistVideoResolutionKey])
    }

    @Test
    fun `migration is idempotent after sentinel is marked`() {
        val prefs =
            mutablePreferencesOf(
                AppleMusicArtworkDefaultsV134MigratedKey to true,
                EnableAnimatedCoversKey to false,
            )

        migrateAppleMusicArtworkDefaultsIfNeeded(prefs)

        assertEquals(false, prefs[EnableAnimatedCoversKey])
        assertTrue(prefs[EnableAppleMusicArtistImagesKey] == null)
        assertTrue(prefs[AnimatedCoverResolutionKey] == null)
    }

    @Test
    fun `fromStoredValue falls back to HIGH_1080 for null or unknown values`() {
        assertEquals(AnimatedCoverResolution.HIGH_1080, AnimatedCoverResolution.fromStoredValue(null))
        assertEquals(AnimatedCoverResolution.HIGH_1080, AnimatedCoverResolution.fromStoredValue("UNKNOWN"))
        assertEquals(AnimatedCoverResolution.LOW_360, AnimatedCoverResolution.fromStoredValue("LOW_360"))
        assertEquals(AnimatedCoverResolution.MEDIUM_720, AnimatedCoverResolution.fromStoredValue("MEDIUM_720"))
        assertEquals(AnimatedCoverResolution.HIGH_1080, AnimatedCoverResolution.fromStoredValue("HIGH_1080"))
        assertEquals(AnimatedCoverResolution.ORIGINAL, AnimatedCoverResolution.fromStoredValue("ORIGINAL"))
    }
}
