/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.metrolist.music.lyrics.LyricsEntry
import com.metrolist.music.lyrics.LyricsTranslationHelper
import com.metrolist.music.lyrics.lyricsTextLooksSynced

internal const val LYRICS_LOADING_DEBOUNCE_MS = 220L
internal const val LYRICS_INITIAL_LAYOUT_TIMEOUT_MS = 180L

internal enum class LyricsStageKind {
    LOADING,
    NOT_FOUND,
    READY,
}

internal data class LyricsStageSnapshot(
    val songId: String?,
    val stage: LyricsStageKind,
    val lyricsEntity: LyricsEntity? = null,
    val lyrics: String? = null,
    val lyricsHash: Int = 0,
    val lines: List<LyricsEntry> = emptyList(),
    val mergedLyricsList: List<LyricsListItem> = emptyList(),
    val displayItems: List<LyricsListItem> = emptyList(),
    val isSynced: Boolean = false,
    val hasWordTimings: Boolean = false,
)

internal fun LyricsStageSnapshot.transitionKey(): Triple<String?, LyricsStageKind, Int> =
    Triple(songId, stage, if (stage == LyricsStageKind.READY) lyricsHash else 0)

/**
 * Resolves the active [LyricsEntity] strictly for [mediaId] so cached or translating lyrics from a
 * previous song never flash onto a newly selected track.
 */
internal fun resolveScopedLyricsEntity(
    currentLyricsEntity: LyricsEntity?,
    lastValidLyricsEntity: LyricsEntity?,
    mediaId: String?,
    translationStatus: LyricsTranslationHelper.TranslationStatus,
): LyricsEntity? {
    if (mediaId == null) return null
    if (currentLyricsEntity != null && currentLyricsEntity.id == mediaId) {
        return currentLyricsEntity
    }
    val scopedLast = lastValidLyricsEntity?.takeIf { it.id == mediaId }
    val isTranslationActive =
        translationStatus is LyricsTranslationHelper.TranslationStatus.Translating ||
            translationStatus is LyricsTranslationHelper.TranslationStatus.Success
    return if (isTranslationActive) scopedLast else null
}

/**
 * Classifies the raw lyrics state for the current track into loading, not-found, or ready-to-render
 * snapshots with immutable item lists for smooth cross-song transitions.
 */
internal fun resolveRawLyricsStage(
    mediaId: String?,
    lyricsEntity: LyricsEntity?,
    lyrics: String?,
    processedLyricsMatchesCurrent: Boolean,
    lines: List<LyricsEntry>,
    mergedLyricsList: List<LyricsListItem>,
    displayItems: List<LyricsListItem>,
): LyricsStageSnapshot =
    when {
        lyrics == LYRICS_NOT_FOUND -> {
            LyricsStageSnapshot(
                songId = mediaId,
                stage = LyricsStageKind.NOT_FOUND,
                lyricsEntity = lyricsEntity,
                lyrics = lyrics,
            )
        }

        lyrics != null && processedLyricsMatchesCurrent && displayItems.isNotEmpty() -> {
            LyricsStageSnapshot(
                songId = mediaId,
                stage = LyricsStageKind.READY,
                lyricsEntity = lyricsEntity,
                lyrics = lyrics,
                lyricsHash = lyrics.hashCode(),
                lines = lines,
                mergedLyricsList = mergedLyricsList,
                displayItems = displayItems,
                isSynced = lyricsTextLooksSynced(lyrics),
                hasWordTimings = lines.any { it.words?.isNotEmpty() == true },
            )
        }

        else -> {
            LyricsStageSnapshot(
                songId = mediaId,
                stage = LyricsStageKind.LOADING,
                lyricsEntity = lyricsEntity,
                lyrics = lyrics,
            )
        }
    }

/**
 * Holds a ready outgoing song's lyrics briefly when switching tracks so cached next-song lyrics
 * crossfade directly without flashing a loading indicator in between.
 */
internal fun shouldDebounceLyricsLoadingTransition(
    displayed: LyricsStageSnapshot,
    raw: LyricsStageSnapshot,
): Boolean =
    raw.stage == LyricsStageKind.LOADING &&
        displayed.stage == LyricsStageKind.READY &&
        displayed.songId != null &&
        displayed.songId != raw.songId
