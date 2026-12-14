/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component.lyrics.words

import com.metrolist.music.lyrics.WordTimestamp

internal const val MIN_WORD_ANIMATION_DURATION_MS = 100L
internal const val APPLE_LYRICS_FADE_IN_MS = 140
internal const val APPLE_LYRICS_FADE_OUT_MS = 180
internal const val APPLE_LYRICS_SIMPLE_FADE_OUT_MS = 180
internal const val APPLE_LYRICS_RELEASE_SETTLE_MS = 260

internal fun computeAppleFinishSweepDurationMs(
    currentX: Float,
    lineEndX: Float,
): Int {
    if (lineEndX <= 0f || currentX < 1f || currentX >= lineEndX - 4f) return 0
    return (((lineEndX - currentX) / lineEndX) * 90f).toInt().coerceIn(20, 75)
}

internal fun resolveWordTimedLineEndMs(
    wordEndMs: Long?,
    nextMainStartMs: Long?,
): Long = wordEndMs ?: nextMainStartMs ?: Long.MAX_VALUE

internal fun computeAppleInactiveHighlightStrength(
    reachedLineEnd: Boolean,
    colorState: Float,
    simpleState: Float,
): Float =
    if (reachedLineEnd) {
        (1f - colorState).coerceIn(0f, 1f)
    } else {
        simpleState.coerceIn(0f, 1f)
    }

internal fun computeAppleGlowRetention(
    isActiveLine: Boolean,
    showActiveWipe: Boolean,
    colorState: Float,
    simpleState: Float,
    reachedLineEnd: Boolean = false,
): Float =
    when {
        isActiveLine -> 1f
        showActiveWipe || reachedLineEnd -> (1f - colorState).coerceIn(0f, 1f)
        else -> simpleState.coerceIn(0f, 1f)
    }

internal fun lyricsWordAnimationDurationMs(durationMs: Long): Long = durationMs.coerceAtLeast(MIN_WORD_ANIMATION_DURATION_MS)

internal fun lyricsWordAnimationRangeMs(words: List<WordTimestamp>): LongRange? {
    if (words.isEmpty()) return null
    val startMs = words.minOf { (it.startTime * 1000).toLong() }
    val endMs =
        words.maxOf {
            val wordStartMs = (it.startTime * 1000).toLong()
            wordStartMs + lyricsWordAnimationDurationMs((it.endTime * 1000).toLong() - wordStartMs)
        }
    return startMs..endMs
}

internal fun lyricsWordAnimationProgress(
    positionMs: Long,
    startMs: Long,
    endMs: Long,
): Float {
    val durationMs = lyricsWordAnimationDurationMs(endMs - startMs)
    return ((positionMs - startMs).toFloat() / durationMs).coerceIn(0f, 1f)
}
