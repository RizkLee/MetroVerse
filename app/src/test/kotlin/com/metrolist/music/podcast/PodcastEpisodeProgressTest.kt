/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.podcast

import com.metrolist.music.ui.screens.podcast.formatPodcastEpisodeDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class PodcastEpisodeProgressTest {
    @Test
    fun `resolveEpisodePlaybackState distinguishes unplayed, in-progress, and played`() {
        assertEquals(EpisodePlaybackState.Unplayed, resolveEpisodePlaybackState(null, 600))
        assertEquals(EpisodePlaybackState.Unplayed, resolveEpisodePlaybackState(2_000L, 600))

        val inProgress = resolveEpisodePlaybackState(120_000L, 600)
        assertTrue(inProgress is EpisodePlaybackState.InProgress)
        inProgress as EpisodePlaybackState.InProgress
        assertEquals(120_000L, inProgress.positionMs)
        assertEquals(600_000L, inProgress.durationMs)
        assertEquals(480_000L, inProgress.remainingMs)
        assertEquals(0.2f, inProgress.progressFraction, 0.001f)

        // Tail within 15 seconds marks completed -> Played
        assertEquals(EpisodePlaybackState.Played, resolveEpisodePlaybackState(586_000L, 600))
        // Sentinel marks completed -> Played
        assertEquals(EpisodePlaybackState.Played, resolveEpisodePlaybackState(EPISODE_PLAYED_SENTINEL_MS, 600))
        assertTrue(isEpisodePlayed(EPISODE_PLAYED_SENTINEL_MS, -1))
        assertFalse(isEpisodePlayed(20_000L, -1))

        // Short episodes <= 30s use 90% threshold
        assertTrue(isEpisodeCompletedPosition(27_000L, 30_000L))
        assertFalse(isEpisodeCompletedPosition(16_000L, 30_000L))
    }

    @Test
    fun `episodeResumePositionMs resumes only in-progress episodes and restarts played from zero`() {
        assertEquals(0L, episodeResumePositionMs(null, 600))
        assertEquals(120_000L, episodeResumePositionMs(120_000L, 600))
        assertEquals(0L, episodeResumePositionMs(EPISODE_PLAYED_SENTINEL_MS, 600))
        assertEquals(0L, episodeResumePositionMs(590_000L, 600))
    }

    @Test
    fun `buildPodcastPlaybackQueue filters played items consistently for tap, play, and all-played`() {
        val items = listOf("ep0", "ep1", "ep2", "ep3")
        val played = setOf("ep1", "ep2")

        // Disabled -> preserves full list
        val disabled = buildPodcastPlaybackQueue(items, 1, { it }, played, skipPlayed = false, keepTappedStartItem = true)
        assertEquals(items, disabled.items)
        assertEquals(1, disabled.startIndex)

        // Tapping unplayed ep0 -> skips ep1 and ep2
        val tapUnplayed = buildPodcastPlaybackQueue(items, 0, { it }, played, skipPlayed = true, keepTappedStartItem = true)
        assertEquals(listOf("ep0", "ep3"), tapUnplayed.items)
        assertEquals(0, tapUnplayed.startIndex)

        // Explicitly tapping played ep1 -> keeps ep1 as start, skips ep2 afterward
        val tapPlayed = buildPodcastPlaybackQueue(items, 1, { it }, played, skipPlayed = true, keepTappedStartItem = true)
        assertEquals(listOf("ep0", "ep1", "ep3"), tapPlayed.items)
        assertEquals(1, tapPlayed.startIndex)

        // Play / Shuffle button -> excludes all played episodes
        val playAll = buildPodcastPlaybackQueue(items, 0, { it }, played, skipPlayed = true, keepTappedStartItem = false)
        assertEquals(listOf("ep0", "ep3"), playAll.items)
        assertEquals(0, playAll.startIndex)

        // If every episode is played on Play/Shuffle -> falls back cleanly to original items
        val allPlayedFallback =
            buildPodcastPlaybackQueue(items, 0, { it }, items.toSet(), skipPlayed = true, keepTappedStartItem = false)
        assertEquals(items, allPlayedFallback.items)
        assertEquals(0, allPlayedFallback.startIndex)
    }

    @Test
    fun `findNextUnplayedTimelineIndex skips played items in sequential and shuffle order without looping`() {
        val playedAt = setOf(1, 2)
        // Sequential: 0 -> 1(played) -> 2(played) -> 3(unplayed)
        assertEquals(
            3,
            findNextUnplayedTimelineIndex(
                currentIndex = 0,
                itemCount = 4,
                nextIndexProvider = { idx -> if (idx < 3) idx + 1 else -1 },
                isItemPlayedEpisode = { it in playedAt },
            ),
        )

        // Custom shuffle graph: 0 -> 2(played) -> 1(played) -> 3(unplayed)
        val shuffleNext = mapOf(0 to 2, 2 to 1, 1 to 3, 3 to -1)
        assertEquals(
            3,
            findNextUnplayedTimelineIndex(
                currentIndex = 0,
                itemCount = 4,
                nextIndexProvider = { idx -> shuffleNext[idx] ?: -1 },
                isItemPlayedEpisode = { it in playedAt },
            ),
        )

        // Repeat cycle where every other item is played -> returns null safely
        val cycleAllPlayed = mapOf(0 to 1, 1 to 2, 2 to 0)
        assertNull(
            findNextUnplayedTimelineIndex(
                currentIndex = 0,
                itemCount = 3,
                nextIndexProvider = { idx -> cycleAllPlayed[idx] ?: -1 },
                isItemPlayedEpisode = { it != 0 },
            ),
        )
    }

    @Test
    fun `formatPodcastEpisodeDate omits current year cleanly across locales`() {
        val today = LocalDate.of(2026, 12, 11)
        assertEquals("", formatPodcastEpisodeDate(null, today = today, locale = Locale.US))
        assertEquals(
            "Dec 9",
            formatPodcastEpisodeDate(LocalDate.of(2026, 12, 9), today = today, locale = Locale.US),
        )
        assertEquals(
            "12月9日",
            formatPodcastEpisodeDate(LocalDate.of(2026, 12, 9), today = today, locale = Locale.SIMPLIFIED_CHINESE),
        )
        val priorYear = formatPodcastEpisodeDate(LocalDate.of(2025, 12, 9), today = today, locale = Locale.SIMPLIFIED_CHINESE)
        assertTrue("Expected prior year in '$priorYear'", priorYear.contains("2025"))
    }
}
