/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.metrolist.music.lyrics.LyricsEntry
import com.metrolist.music.lyrics.LyricsTranslationHelper
import com.metrolist.music.lyrics.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsStageTransitionTest {
    @Test
    fun `resolveScopedLyricsEntity never leaks previous song lyrics across track change during translation`() {
        val songA = LyricsEntity(id = "song_a", lyrics = "[00:01.00]Line A")
        val songB = LyricsEntity(id = "song_b", lyrics = "[00:01.00]Line B")

        assertNull(
            resolveScopedLyricsEntity(
                currentLyricsEntity = null,
                lastValidLyricsEntity = songA,
                mediaId = "song_b",
                translationStatus = LyricsTranslationHelper.TranslationStatus.Success,
            ),
        )
        assertNull(
            resolveScopedLyricsEntity(
                currentLyricsEntity = songA,
                lastValidLyricsEntity = songA,
                mediaId = "song_b",
                translationStatus = LyricsTranslationHelper.TranslationStatus.Translating,
            ),
        )
        assertEquals(
            songA,
            resolveScopedLyricsEntity(
                currentLyricsEntity = null,
                lastValidLyricsEntity = songA,
                mediaId = "song_a",
                translationStatus = LyricsTranslationHelper.TranslationStatus.Translating,
            ),
        )
        assertEquals(
            songB,
            resolveScopedLyricsEntity(
                currentLyricsEntity = songB,
                lastValidLyricsEntity = songA,
                mediaId = "song_b",
                translationStatus = LyricsTranslationHelper.TranslationStatus.Idle,
            ),
        )
    }

    @Test
    fun `resolveRawLyricsStage classifies states and keeps transitionKey stable when attribution appends`() {
        val loading =
            resolveRawLyricsStage(
                mediaId = "song_1",
                lyricsEntity = null,
                lyrics = null,
                processedLyricsMatchesCurrent = false,
                lines = emptyList(),
                mergedLyricsList = emptyList(),
                displayItems = emptyList(),
            )
        assertEquals(LyricsStageKind.LOADING, loading.stage)

        val notFound =
            resolveRawLyricsStage(
                mediaId = "song_1",
                lyricsEntity = LyricsEntity("song_1", LYRICS_NOT_FOUND),
                lyrics = LYRICS_NOT_FOUND,
                processedLyricsMatchesCurrent = false,
                lines = emptyList(),
                mergedLyricsList = emptyList(),
                displayItems = emptyList(),
            )
        assertEquals(LyricsStageKind.NOT_FOUND, notFound.stage)

        val line = LyricsEntry(1_000L, "Hello", listOf(WordTimestamp("Hello", 1.0, 1.5)))
        val merged = listOf(LyricsListItem.Line(0, line))
        val readyWithoutWriters =
            resolveRawLyricsStage(
                mediaId = "song_1",
                lyricsEntity = LyricsEntity("song_1", "[00:01.00]Hello"),
                lyrics = "[00:01.00]Hello",
                processedLyricsMatchesCurrent = true,
                lines = listOf(line),
                mergedLyricsList = merged,
                displayItems = merged,
            )
        val readyWithWriters =
            resolveRawLyricsStage(
                mediaId = "song_1",
                lyricsEntity = LyricsEntity("song_1", "[00:01.00]Hello"),
                lyrics = "[00:01.00]Hello",
                processedLyricsMatchesCurrent = true,
                lines = listOf(line),
                mergedLyricsList = merged,
                displayItems = merged + LyricsListItem.Provider("BetterLyrics", listOf("Alice")),
            )
        assertEquals(LyricsStageKind.READY, readyWithoutWriters.stage)
        assertTrue(readyWithoutWriters.isSynced)
        assertTrue(readyWithoutWriters.hasWordTimings)
        assertEquals(readyWithoutWriters.transitionKey(), readyWithWriters.transitionKey())

        val nextSongReady =
            resolveRawLyricsStage(
                mediaId = "song_2",
                lyricsEntity = LyricsEntity("song_2", "[00:01.00]Hello"),
                lyrics = "[00:01.00]Hello",
                processedLyricsMatchesCurrent = true,
                lines = listOf(line),
                mergedLyricsList = merged,
                displayItems = merged,
            )
        assertNotEquals(readyWithoutWriters.transitionKey(), nextSongReady.transitionKey())
    }

    @Test
    fun `shouldDebounceLyricsLoadingTransition only debounces transient loading across a track switch`() {
        val songAReady = LyricsStageSnapshot(songId = "song_a", stage = LyricsStageKind.READY, lyricsHash = 1)
        val songBLoading = LyricsStageSnapshot(songId = "song_b", stage = LyricsStageKind.LOADING)
        val songBReady = LyricsStageSnapshot(songId = "song_b", stage = LyricsStageKind.READY, lyricsHash = 2)
        val songALoading = LyricsStageSnapshot(songId = "song_a", stage = LyricsStageKind.LOADING)

        assertTrue(shouldDebounceLyricsLoadingTransition(songAReady, songBLoading))
        assertFalse(shouldDebounceLyricsLoadingTransition(songAReady, songBReady))
        assertFalse(shouldDebounceLyricsLoadingTransition(songAReady, songALoading))
        assertFalse(shouldDebounceLyricsLoadingTransition(songALoading, songBLoading))
        assertFalse(shouldDebounceLyricsLoadingTransition(songBLoading, songBReady))
    }
}
