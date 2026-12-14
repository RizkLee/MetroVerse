/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import com.metrolist.music.constants.LyricsAnimationStyle
import com.metrolist.music.lyrics.LyricsEntry
import com.metrolist.music.lyrics.LyricsUtils.findActiveLineIndices
import kotlin.math.abs

internal const val LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS = 300L
internal const val LYRICS_SCROLL_LOOK_AHEAD_APPLE_LINE_MS = 280L
internal const val LYRICS_SCROLL_LOOK_AHEAD_LEGACY_WORD_MS = 0L
internal const val LYRICS_SCROLL_LOOK_AHEAD_LEGACY_LINE_MS = 250L

internal const val LYRICS_SCROLL_ANIMATION_DURATION_APPLE_MS = 620
internal const val LYRICS_SCROLL_ANIMATION_DURATION_LEGACY_MS = 750
internal const val LYRICS_STAGGER_DELAY_PER_DISTANCE_MS = 20
internal const val LYRICS_STAGGER_DELAY_MAX_APPLE_MS = 220
internal const val LYRICS_STAGGER_DELAY_MAX_LEGACY_MS = 200

internal const val APPLE_LYRICS_SCROLL_SPRING_DAMPING = 0.88f
internal const val APPLE_LYRICS_SCROLL_SPRING_STIFFNESS = 80f
internal const val APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS = 24
internal const val APPLE_LYRICS_SCROLL_STAGGER_STEP_MS = 32
internal const val APPLE_LYRICS_SCROLL_STAGGER_MAX_MS = 220
internal const val APPLE_LYRICS_SCROLL_STAGGER_MAX_JUMP = 3

internal data class LyricsScrollMotionSpec(
    val durationMs: Int,
    val staggerDelayPerDistanceMs: Int,
    val staggerDelayMaxMs: Int,
    val useSpring: Boolean = false,
    val springDampingRatio: Float = APPLE_LYRICS_SCROLL_SPRING_DAMPING,
    val springStiffness: Float = APPLE_LYRICS_SCROLL_SPRING_STIFFNESS,
)

internal fun lyricsScrollMotionSpec(animationStyle: LyricsAnimationStyle): LyricsScrollMotionSpec =
    if (animationStyle == LyricsAnimationStyle.APPLE) {
        LyricsScrollMotionSpec(
            durationMs = LYRICS_SCROLL_ANIMATION_DURATION_APPLE_MS,
            staggerDelayPerDistanceMs = APPLE_LYRICS_SCROLL_STAGGER_STEP_MS,
            staggerDelayMaxMs = LYRICS_STAGGER_DELAY_MAX_APPLE_MS,
            useSpring = true,
            springDampingRatio = APPLE_LYRICS_SCROLL_SPRING_DAMPING,
            springStiffness = APPLE_LYRICS_SCROLL_SPRING_STIFFNESS,
        )
    } else {
        LyricsScrollMotionSpec(
            durationMs = LYRICS_SCROLL_ANIMATION_DURATION_LEGACY_MS,
            staggerDelayPerDistanceMs = LYRICS_STAGGER_DELAY_PER_DISTANCE_MS,
            staggerDelayMaxMs = LYRICS_STAGGER_DELAY_MAX_LEGACY_MS,
        )
    }

/**
 * Computes how early the viewport should begin scrolling toward the next lyric line while
 * keeping word highlighting strictly locked to the real playback position.
 *
 * Non-Apple styles (MetroVerse / None) preserve v1.2.2's 0ms word / 250ms line timing so
 * the 750ms scroll settles in lockstep with MetroVerse's 750ms line breathing curve.
 */
internal fun computeLyricsScrollLookAheadMs(
    lines: List<LyricsEntry>,
    currentAnchorIndex: Int,
    hasWordTimings: Boolean,
    animationStyle: LyricsAnimationStyle = LyricsAnimationStyle.APPLE,
): Long {
    if (animationStyle != LyricsAnimationStyle.APPLE) {
        return if (hasWordTimings) {
            LYRICS_SCROLL_LOOK_AHEAD_LEGACY_WORD_MS
        } else {
            LYRICS_SCROLL_LOOK_AHEAD_LEGACY_LINE_MS
        }
    }
    if (!hasWordTimings) return LYRICS_SCROLL_LOOK_AHEAD_APPLE_LINE_MS
    val current = lines.getOrNull(currentAnchorIndex) ?: return LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS
    val nextMain =
        (currentAnchorIndex + 1 until lines.size)
            .firstOrNull { !lines[it].isBackground && lines[it].text.isNotBlank() }
            ?.let { lines[it] }
    val endMs =
        nextMain?.time
            ?: current.words?.lastOrNull()?.let { (it.endTime * 1000).toLong() }
            ?: return LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS
    val durationMs = (endMs - current.time).coerceAtLeast(0L)
    return if (durationMs in 1L until (LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS * 2L)) {
        (durationMs / 2L).coerceAtLeast(120L)
    } else {
        LYRICS_SCROLL_LOOK_AHEAD_APPLE_WORD_MS
    }
}

/**
 * Resolves the active lyric indices used for visual highlighting.
 *
 * Unlike scroll anchor resolution, an active trailing `{bg}` line must not force a finished
 * parent main line to stay highlighted after its own end time.
 */
internal fun resolveDisplayedActiveLineIndices(
    lines: List<LyricsEntry>,
    positionMs: Long,
): Set<Int> = findActiveLineIndices(lines, positionMs)

/**
 * Computes directional cascade stagger delays for Apple Music style scrolling:
 * lines already passed move immediately (`0ms`) to open space cleanly, while the focal line and
 * incoming lines follow in a gentle elastic wave. Multi-line jumps glide together (`0ms`).
 */
internal fun computeAppleScrollStaggerDelayMs(
    listIndex: Int,
    activeListIndex: Int,
    previousActiveListIndex: Int,
): Int {
    if (activeListIndex < 0 || previousActiveListIndex < 0 || previousActiveListIndex == activeListIndex) {
        return 0
    }
    val delta = activeListIndex - previousActiveListIndex
    if (abs(delta) > APPLE_LYRICS_SCROLL_STAGGER_MAX_JUMP) {
        return 0
    }
    return if (delta > 0) {
        if (listIndex < activeListIndex) {
            0
        } else {
            (APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS + (listIndex - activeListIndex) * APPLE_LYRICS_SCROLL_STAGGER_STEP_MS)
                .coerceAtMost(APPLE_LYRICS_SCROLL_STAGGER_MAX_MS)
        }
    } else {
        if (listIndex > activeListIndex) {
            0
        } else {
            (APPLE_LYRICS_SCROLL_STAGGER_FOCAL_MS + (activeListIndex - listIndex) * APPLE_LYRICS_SCROLL_STAGGER_STEP_MS)
                .coerceAtMost(APPLE_LYRICS_SCROLL_STAGGER_MAX_MS)
        }
    }
}

internal data class LyricsScrollTargetState(
    val index: Int = -1,
    val lastMainIndex: Int = -1,
    val previousActiveIndices: Set<Int> = emptySet(),
)

internal fun resolveLyricsScrollTarget(
    state: LyricsScrollTargetState,
    activeIndices: Set<Int>,
    mainLineIndices: Set<Int>,
    previousPlaybackPositionMs: Long,
    playbackPositionMs: Long,
    isSeeking: Boolean,
    pendingSeekIndex: Int? = null,
    fallbackAnchorIndex: Int = -1,
    advanceDuringGap: Boolean = true,
): LyricsScrollTargetState {
    val activeMainMax = activeIndices.filter { it in mainLineIndices }.maxOrNull()
        ?: activeIndices.maxOrNull() ?: -1
    // A scrub preview can start and finish between frames. The player's actual rollback
    // must reset the forward-only anchor and its remembered main line as well.
    if (isSeeking || playbackPositionMs < previousPlaybackPositionMs) {
        val target = pendingSeekIndex ?: activeMainMax.takeIf { it >= 0 } ?: fallbackAnchorIndex
        return LyricsScrollTargetState(target, target, activeIndices)
    }

    val targetStillActive = state.index in activeIndices
    val anyActive = activeIndices.isNotEmpty()
    val shouldAdvance = when {
        !targetStillActive && anyActive && activeMainMax > state.index -> true
        !targetStillActive && !anyActive && state.previousActiveIndices.isNotEmpty() && advanceDuringGap -> true
        state.index == -1 && anyActive -> true
        state.previousActiveIndices.isEmpty() && anyActive && activeMainMax > state.index -> true
        else -> false
    }
    val nextTarget = if (shouldAdvance) {
        if (anyActive) activeMainMax else mainLineIndices.filter { it > state.lastMainIndex }.minOrNull() ?: state.index
    } else {
        state.index
    }
    return LyricsScrollTargetState(
        index = maxOf(state.index, nextTarget),
        lastMainIndex = maxOf(state.lastMainIndex, activeMainMax),
        previousActiveIndices = activeIndices,
    )
}

/** Blank LRC timestamps have no row unless a long-gap indicator was created. */
internal fun resolveLyricsListAnchorIndex(items: List<LyricsListItem>, lyricIndex: Int): Int {
    if (items.isEmpty()) return -1
    val exact = items.indexOfFirst { item ->
        when (item) {
            is LyricsListItem.Line -> item.index == lyricIndex
            is LyricsListItem.Indicator -> item.afterLineIndex == lyricIndex
            is LyricsListItem.Provider -> false
        }
    }
    if (exact >= 0) return exact
    return items.indexOfLast { item ->
        when (item) {
            is LyricsListItem.Line -> item.index < lyricIndex
            is LyricsListItem.Indicator -> item.afterLineIndex < lyricIndex
            is LyricsListItem.Provider -> false
        }
    }.coerceAtLeast(0)
}

internal fun findLyricsScrollAnchor(lines: List<LyricsEntry>, positionMs: Long): Int {
    val active = findActiveLineIndices(lines, positionMs)
    return active.filter { !lines[it].isBackground }.maxOrNull()
        ?: active.maxOrNull()?.let { index ->
            (index downTo 0).firstOrNull { !lines[it].isBackground } ?: index
        }
        ?: lines.indexOfLast { !it.isBackground && it.time <= positionMs }.takeIf { it >= 0 }
        ?: lines.indexOfFirst { !it.isBackground }
}
