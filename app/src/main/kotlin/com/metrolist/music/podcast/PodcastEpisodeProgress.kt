/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.podcast

internal const val EPISODE_PLAYED_SENTINEL_MS = -1L
internal const val EPISODE_MIN_PROGRESS_MS = 3_000L
internal const val EPISODE_COMPLETION_TAIL_MS = 15_000L

internal sealed interface EpisodePlaybackState {
    data object Unplayed : EpisodePlaybackState

    data class InProgress(
        val positionMs: Long,
        val durationMs: Long,
        val remainingMs: Long,
        val progressFraction: Float,
    ) : EpisodePlaybackState

    data object Played : EpisodePlaybackState
}

internal fun isEpisodeCompletedPosition(
    positionMs: Long,
    durationMs: Long,
): Boolean {
    if (positionMs == EPISODE_PLAYED_SENTINEL_MS) return true
    if (positionMs < 0L || durationMs <= 0L) return false
    return if (durationMs <= 30_000L) {
        positionMs >= (durationMs * 0.90).toLong()
    } else {
        positionMs >= (durationMs - EPISODE_COMPLETION_TAIL_MS)
    }
}

internal fun resolveEpisodePlaybackState(
    playbackPositionMs: Long?,
    durationSeconds: Int,
): EpisodePlaybackState {
    playbackPositionMs ?: return EpisodePlaybackState.Unplayed
    if (playbackPositionMs == EPISODE_PLAYED_SENTINEL_MS) return EpisodePlaybackState.Played
    val durationMs = durationSeconds.takeIf { it > 0 }?.times(1000L) ?: 0L
    if (isEpisodeCompletedPosition(playbackPositionMs, durationMs)) {
        return EpisodePlaybackState.Played
    }
    if (playbackPositionMs < EPISODE_MIN_PROGRESS_MS) {
        return EpisodePlaybackState.Unplayed
    }
    val remainingMs = if (durationMs > 0L) (durationMs - playbackPositionMs).coerceAtLeast(0L) else 0L
    val fraction =
        if (durationMs > 0L) {
            (playbackPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0.02f, 0.99f)
        } else {
            0f
        }
    return EpisodePlaybackState.InProgress(
        positionMs = playbackPositionMs,
        durationMs = durationMs,
        remainingMs = remainingMs,
        progressFraction = fraction,
    )
}

internal fun isEpisodePlayed(
    playbackPositionMs: Long?,
    durationSeconds: Int,
): Boolean = resolveEpisodePlaybackState(playbackPositionMs, durationSeconds) is EpisodePlaybackState.Played

internal fun episodeResumePositionMs(
    playbackPositionMs: Long?,
    durationSeconds: Int,
): Long =
    when (val state = resolveEpisodePlaybackState(playbackPositionMs, durationSeconds)) {
        is EpisodePlaybackState.InProgress -> state.positionMs
        EpisodePlaybackState.Played, EpisodePlaybackState.Unplayed -> 0L
    }

internal data class PodcastQueueSelection<T>(
    val items: List<T>,
    val startIndex: Int,
)

internal fun <T> buildPodcastPlaybackQueue(
    items: List<T>,
    startIndex: Int,
    idSelector: (T) -> String,
    playedIds: Set<String>,
    skipPlayed: Boolean,
    keepTappedStartItem: Boolean,
): PodcastQueueSelection<T> {
    if (items.isEmpty()) return PodcastQueueSelection(emptyList(), 0)
    val safeStart = startIndex.coerceIn(0, items.lastIndex)
    if (!skipPlayed || playedIds.isEmpty()) {
        return PodcastQueueSelection(items, safeStart)
    }
    if (!keepTappedStartItem) {
        val unplayed = items.filter { idSelector(it) !in playedIds }
        return if (unplayed.isEmpty()) {
            PodcastQueueSelection(items, 0)
        } else {
            PodcastQueueSelection(unplayed, 0)
        }
    }
    val tappedId = idSelector(items[safeStart])
    val filtered = items.filterIndexed { index, item ->
        index == safeStart || idSelector(item) !in playedIds
    }
    val mappedStart = filtered.indexOfFirst { idSelector(it) == tappedId }.coerceAtLeast(0)
    return PodcastQueueSelection(filtered, mappedStart)
}

internal fun findNextUnplayedTimelineIndex(
    currentIndex: Int,
    itemCount: Int,
    nextIndexProvider: (Int) -> Int,
    isItemPlayedEpisode: (Int) -> Boolean,
): Int? {
    if (itemCount <= 1 || currentIndex !in 0 until itemCount) return null
    val visited = HashSet<Int>(itemCount).apply { add(currentIndex) }
    var cursor = currentIndex
    repeat(itemCount - 1) {
        val candidate = nextIndexProvider(cursor)
        if (candidate !in 0 until itemCount || !visited.add(candidate)) {
            return null
        }
        if (!isItemPlayedEpisode(candidate)) {
            return candidate
        }
        cursor = candidate
    }
    return null
}
