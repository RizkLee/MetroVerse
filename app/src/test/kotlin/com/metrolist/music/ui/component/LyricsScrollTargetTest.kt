/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import com.metrolist.music.constants.LyricsAnimationStyle
import com.metrolist.music.lyrics.LyricsEntry
import com.metrolist.music.lyrics.LyricsUtils
import com.metrolist.music.lyrics.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsScrollTargetTest {
    private val mainLines = (0..8).toSet()

    @Test
    fun `backward seek missed by the preview rebases the anchor and subsequent following`() {
        val old = LyricsScrollTargetState(5, 5, setOf(5))
        val restored = resolveLyricsScrollTarget(old, setOf(1), mainLines, 60_000, 15_000, false)
        assertEquals(1, restored.index)
        assertEquals(1, restored.lastMainIndex)
        val next = resolveLyricsScrollTarget(restored, setOf(2), mainLines, 15_000, 25_000, false)
        assertEquals(2, next.index)
        val gap = resolveLyricsScrollTarget(next, emptySet(), mainLines, 25_000, 26_000, false)
        assertEquals(3, gap.index)
    }

    @Test
    fun `paused backward seek aligns without waiting for time to advance`() {
        val restored = resolveLyricsScrollTarget(LyricsScrollTargetState(6, 6, setOf(6)),
            setOf(2), mainLines, 60_000, 20_000, false)
        assertEquals(2, restored.index)
        val paused = resolveLyricsScrollTarget(restored, setOf(2), mainLines, 20_000, 20_000, false)
        assertEquals(2, paused.index)
    }

    @Test
    fun `repeated previews in both directions cannot leave a future anchor behind`() {
        var state = resolveLyricsScrollTarget(LyricsScrollTargetState(4, 4), setOf(7), mainLines,
            40_000, 40_000, true)
        assertEquals(7, state.index)
        state = resolveLyricsScrollTarget(state, setOf(1), mainLines, 40_000, 40_000, true)
        assertEquals(1, state.index)
        state = resolveLyricsScrollTarget(state, setOf(1), mainLines, 40_000, 10_000, false)
        state = resolveLyricsScrollTarget(state, setOf(2), mainLines, 10_000, 20_000, false)
        assertEquals(2, state.index)
    }

    @Test
    fun `clicked line retains priority while the player still reports an old line`() {
        val state = resolveLyricsScrollTarget(LyricsScrollTargetState(5, 5), setOf(5), mainLines,
            50_000, 50_000, true, pendingSeekIndex = 1)
        assertEquals(1, state.index)
        assertEquals(1, state.lastMainIndex)
    }

    @Test
    fun `normal overlapping singers retain the current anchor until that line ends`() {
        val original = LyricsScrollTargetState(2, 2, setOf(2))
        val overlapping = resolveLyricsScrollTarget(original, setOf(2, 3), mainLines, 20_000, 21_000, false)
        assertEquals(2, overlapping.index)
        val next = resolveLyricsScrollTarget(overlapping, setOf(3), mainLines, 21_000, 22_000, false)
        assertEquals(3, next.index)
    }

    @Test
    fun `an older overlapping singer cannot cause backward scrolling during normal playback`() {
        val state = resolveLyricsScrollTarget(LyricsScrollTargetState(3, 3, setOf(2, 3)),
            setOf(2), mainLines, 30_000, 31_000, false)
        assertEquals(3, state.index)
    }

    @Test
    fun `backward seek into an instrumental gap clears the old maximum`() {
        val state = resolveLyricsScrollTarget(LyricsScrollTargetState(6, 6, setOf(6)),
            emptySet(), mainLines, 60_000, 25_000, false, fallbackAnchorIndex = 2)
        assertEquals(2, state.index)
        assertEquals(2, state.lastMainIndex)
        assertEquals(3, resolveLyricsScrollTarget(state, setOf(3), mainLines, 25_000, 30_000, false).index)
    }

    @Test
    fun `alignment resolves the currently sung main line and its following gap`() {
        val lines = listOf(
            line(0, 8),
            line(3_000, 9, background = true),
            line(10_000, 15),
            line(20_000, 25),
        )
        assertEquals(2, findLyricsScrollAnchor(lines, 12_000))
        assertEquals(0, findLyricsScrollAnchor(lines, 8_500))
        assertEquals(2, findLyricsScrollAnchor(lines, 17_000))
        assertEquals(0, findLyricsScrollAnchor(lines, -1_000))
        assertEquals(-1, findLyricsScrollAnchor(emptyList(), 12_000))
    }

    @Test
    fun `short blank LRC gap keeps the previous visible line then advances to the next`() {
        val lines = listOf(LyricsEntry.HEAD_LYRICS_ENTRY) + LyricsUtils.parseLyrics(
            "[00:00.00]First\n[00:10.00]Current\n[00:12.00]\n[00:14.00]Next",
        )
        val items = lines.mapIndexedNotNull { index, entry ->
            if (entry.text.isNotBlank()) LyricsListItem.Line(index, entry) else null
        }
        val active = LyricsUtils.findActiveLineIndices(lines, 13_000)
        assertEquals(setOf(3), active)
        assertEquals(1, resolveLyricsListAnchorIndex(items, active.single()))
        assertEquals(2, resolveLyricsListAnchorIndex(items, 4))
    }

    @Test
    fun `long gap retains its actual indicator row`() {
        val items = listOf(
            LyricsListItem.Line(1, line(0, 8)),
            LyricsListItem.Indicator(2, 8_000, 10_000, 18_000, null),
            LyricsListItem.Line(3, line(18_000, 25)),
        )
        assertEquals(1, resolveLyricsListAnchorIndex(items, 2))
        assertEquals(2, resolveLyricsListAnchorIndex(items, 3))
    }

    @Test
    fun `initial blank timestamp and empty content have safe anchors`() {
        val items = listOf(LyricsListItem.Line(1, line(5_000, 8)))
        assertEquals(0, resolveLyricsListAnchorIndex(items, 0))
        assertEquals(-1, resolveLyricsListAnchorIndex(emptyList(), 0))
    }

    @Test
    fun `word-timed short gap holds the current line until the next one starts`() {
        var state = LyricsScrollTargetState(1, 1, setOf(1))
        state = resolveLyricsScrollTarget(state, emptySet(), mainLines, 5_000, 5_001, false,
            advanceDuringGap = false)
        assertEquals(1, state.index)
        state = resolveLyricsScrollTarget(state, emptySet(), mainLines, 5_001, 6_999, false,
            advanceDuringGap = false)
        assertEquals(1, state.index)
        state = resolveLyricsScrollTarget(state, setOf(2), mainLines, 6_999, 7_000, false,
            advanceDuringGap = false)
        assertEquals(2, state.index)
    }

    @Test
    fun `long interval indicator retains the existing advance behavior`() {
        val state = resolveLyricsScrollTarget(LyricsScrollTargetState(1, 1, setOf(1)),
            emptySet(), mainLines, 5_000, 5_001, false, advanceDuringGap = true)
        assertEquals(2, state.index)
    }

    @Test
    fun `explicit seek into a quiet interval still rebases its anchor`() {
        val state = resolveLyricsScrollTarget(LyricsScrollTargetState(6, 6, setOf(6)),
            emptySet(), mainLines, 60_000, 6_000, false, fallbackAnchorIndex = 1,
            advanceDuringGap = false)
        assertEquals(1, state.index)
        assertEquals(1, state.lastMainIndex)
    }

    @Test
    fun `apple style word-timed lyrics use predictive scroll look-ahead while capping ultra-short lines`() {
        val sampleLines = listOf(
            LyricsEntry(0L, "Normal opening line", listOf(WordTimestamp("Normal", 0.0, 2.0))),
            LyricsEntry(2_400L, "Fast!", listOf(WordTimestamp("Fast!", 2.4, 2.85))),
            LyricsEntry(2_900L, "Next steady line", listOf(WordTimestamp("Next", 2.9, 4.9))),
            LyricsEntry(5_200L, "Very fast", listOf(WordTimestamp("Very", 5.2, 5.4))),
            LyricsEntry(5_400L, "Trailing line", listOf(WordTimestamp("Trailing", 5.4, 7.0))),
        )
        assertEquals(
            LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS,
            computeLyricsScrollLookAheadMs(
                sampleLines,
                currentAnchorIndex = 0,
                hasWordTimings = true,
                animationStyle = LyricsAnimationStyle.APPLE,
            ),
        )
        // Line 1 duration is 500ms (< 600ms) -> capped at half duration (250ms).
        assertEquals(
            250L,
            computeLyricsScrollLookAheadMs(
                sampleLines,
                currentAnchorIndex = 1,
                hasWordTimings = true,
                animationStyle = LyricsAnimationStyle.APPLE,
            ),
        )
        // Line 3 duration is 200ms -> floored at 120ms.
        assertEquals(
            120L,
            computeLyricsScrollLookAheadMs(
                sampleLines,
                currentAnchorIndex = 3,
                hasWordTimings = true,
                animationStyle = LyricsAnimationStyle.APPLE,
            ),
        )
        // Out-of-bounds / unset anchor falls back to standard Apple word look-ahead.
        assertEquals(
            LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS,
            computeLyricsScrollLookAheadMs(
                sampleLines,
                currentAnchorIndex = -1,
                hasWordTimings = true,
                animationStyle = LyricsAnimationStyle.APPLE,
            ),
        )
        // Non-word-synced Apple lyrics use the Apple line-timed look-ahead.
        assertEquals(
            LYRICS_SCROLL_LOOK_AHEAD_APPLE_LINE_MS,
            computeLyricsScrollLookAheadMs(
                sampleLines,
                currentAnchorIndex = 0,
                hasWordTimings = false,
                animationStyle = LyricsAnimationStyle.APPLE,
            ),
        )
    }

    @Test
    fun `metroverse and none styles preserve v1_2_2 scroll look-ahead and 750ms breathing motion sync`() {
        val sampleLines = listOf(
            LyricsEntry(0L, "Opening line", listOf(WordTimestamp("Opening", 0.0, 2.0))),
            LyricsEntry(2_200L, "Next line", listOf(WordTimestamp("Next", 2.2, 4.2))),
        )
        for (style in listOf(LyricsAnimationStyle.METROVERSE, LyricsAnimationStyle.NONE)) {
            assertEquals(
                LYRICS_SCROLL_LOOK_AHEAD_LEGACY_WORD_MS,
                computeLyricsScrollLookAheadMs(sampleLines, currentAnchorIndex = 0, hasWordTimings = true, animationStyle = style),
            )
            assertEquals(
                LYRICS_SCROLL_LOOK_AHEAD_LEGACY_LINE_MS,
                computeLyricsScrollLookAheadMs(sampleLines, currentAnchorIndex = 0, hasWordTimings = false, animationStyle = style),
            )
            val motion = lyricsScrollMotionSpec(style)
            assertEquals(LYRICS_SCROLL_ANIMATION_DURATION_LEGACY_MS, motion.durationMs)
            assertEquals(LYRICS_STAGGER_DELAY_PER_DISTANCE_MS, motion.staggerDelayPerDistanceMs)
            assertEquals(LYRICS_STAGGER_DELAY_MAX_LEGACY_MS, motion.staggerDelayMaxMs)
            assertFalse(motion.useSpring)
        }

        val appleMotion = lyricsScrollMotionSpec(LyricsAnimationStyle.APPLE)
        assertEquals(LYRICS_SCROLL_ANIMATION_DURATION_APPLE_MS, appleMotion.durationMs)
        assertEquals(APPLE_LYRICS_SCROLL_STAGGER_STEP_MS, appleMotion.staggerDelayPerDistanceMs)
        assertEquals(LYRICS_STAGGER_DELAY_MAX_APPLE_MS, appleMotion.staggerDelayMaxMs)
        assertTrue(appleMotion.useSpring)
        assertEquals(APPLE_LYRICS_SCROLL_SPRING_DAMPING, appleMotion.springDampingRatio, 1e-6f)
        assertEquals(APPLE_LYRICS_SCROLL_SPRING_STIFFNESS, appleMotion.springStiffness, 1e-6f)
    }

    @Test
    fun `computeAppleScrollStaggerDelayMs cascades in scroll direction and skips large jumps`() {
        // Forward step (4 -> 5): already-passed lines leave first (0ms), focal & upcoming wave in.
        assertEquals(0, computeAppleScrollStaggerDelayMs(listIndex = 3, activeListIndex = 5, previousActiveListIndex = 4))
        assertEquals(0, computeAppleScrollStaggerDelayMs(listIndex = 4, activeListIndex = 5, previousActiveListIndex = 4))
        assertEquals(APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS, computeAppleScrollStaggerDelayMs(listIndex = 5, activeListIndex = 5, previousActiveListIndex = 4))
        assertEquals(
            APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS + APPLE_LYRICS_SCROLL_STAGGER_STEP_MS,
            computeAppleScrollStaggerDelayMs(listIndex = 6, activeListIndex = 5, previousActiveListIndex = 4),
        )
        assertEquals(
            APPLE_LYRICS_SCROLL_STAGGER_MAX_MS,
            computeAppleScrollStaggerDelayMs(listIndex = 15, activeListIndex = 5, previousActiveListIndex = 4),
        )

        // Backward step (5 -> 4): lines below drop immediately, focal & lines above follow.
        assertEquals(0, computeAppleScrollStaggerDelayMs(listIndex = 5, activeListIndex = 4, previousActiveListIndex = 5))
        assertEquals(APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS, computeAppleScrollStaggerDelayMs(listIndex = 4, activeListIndex = 4, previousActiveListIndex = 5))
        assertEquals(
            APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS + APPLE_LYRICS_SCROLL_STAGGER_STEP_MS,
            computeAppleScrollStaggerDelayMs(listIndex = 3, activeListIndex = 4, previousActiveListIndex = 5),
        )

        // Large jump (> 3 rows) or unchanged anchor -> unified glide with 0ms stagger.
        assertEquals(0, computeAppleScrollStaggerDelayMs(listIndex = 16, activeListIndex = 15, previousActiveListIndex = 4))
        assertEquals(0, computeAppleScrollStaggerDelayMs(listIndex = 5, activeListIndex = 5, previousActiveListIndex = 5))
    }

    @Test
    fun `resolveDisplayedActiveLineIndices lets finished main line dim while trailing bg vocal sings`() {
        val sampleLines = listOf(
            LyricsEntry(0L, "Main line", listOf(WordTimestamp("Main", 0.0, 1.0), WordTimestamp("line", 1.0, 2.0))),
            LyricsEntry(1_800L, "(oooh)", listOf(WordTimestamp("(oooh)", 1.8, 3.2)), isBackground = true),
        )
        assertEquals(setOf(0, 1), resolveDisplayedActiveLineIndices(sampleLines, 1_900L))
        // Once main line's last word finished at 2000ms, only bg vocal stays active.
        assertEquals(setOf(1), resolveDisplayedActiveLineIndices(sampleLines, 2_300L))
    }

    private fun line(start: Long, endSeconds: Int, background: Boolean = false) =
        LyricsEntry(start, "line", listOf(WordTimestamp("line", start / 1000.0, endSeconds.toDouble())),
            isBackground = background)
}
