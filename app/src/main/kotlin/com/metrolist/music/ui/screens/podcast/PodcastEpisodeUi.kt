/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.screens.podcast

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.music.R
import com.metrolist.music.podcast.EpisodePlaybackState
import com.metrolist.music.utils.makeTimeString
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal fun formatPodcastEpisodeDate(
    date: LocalDate?,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
): String {
    if (date == null) return ""
    if (date.year == today.year) {
        val pattern =
            runCatching { DateFormat.getBestDateTimePattern(locale, "MMMd") }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: when (locale.language) {
                    "zh", "ja" -> "M月d日"
                    "ko" -> "M월 d일"
                    else -> "MMM d"
                }
        return date.format(DateTimeFormatter.ofPattern(pattern, locale))
    }
    return date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
}

@Composable
internal fun podcastEpisodeTitleColor(
    state: EpisodePlaybackState,
    isActive: Boolean,
): Color =
    if (!isActive && state is EpisodePlaybackState.Played) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
    } else {
        Color.Unspecified
    }

@Composable
internal fun formatPodcastRemainingTime(remainingMs: Long): String {
    val totalMinutes = ((remainingMs + 59_999L) / 60_000L).toInt()
    if (remainingMs < 60_000L || totalMinutes < 1) {
        return stringResource(R.string.podcast_less_than_min_left)
    }
    if (totalMinutes < 60) {
        return stringResource(R.string.podcast_minutes_left, totalMinutes)
    }
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0) {
        stringResource(R.string.podcast_hours_left, hours)
    } else {
        stringResource(R.string.podcast_hours_minutes_left, hours, minutes)
    }
}

@Composable
internal fun RowScope.PodcastEpisodeSubtitleRow(
    state: EpisodePlaybackState,
    durationSeconds: Int,
    leadingMetadata: String?,
    secondaryMetadata: String? = null,
    omitInProgressStatus: Boolean = false,
) {
    val primary = leadingMetadata?.trim()?.takeIf { it.isNotEmpty() }
    val secondary = secondaryMetadata?.trim()?.takeIf { it.isNotEmpty() }
    var hasPrefix = false
    if (primary != null) {
        Text(
            text = primary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        hasPrefix = true
    }
    if (secondary != null) {
        Text(
            text = if (hasPrefix) " • $secondary" else secondary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            softWrap = false,
        )
        hasPrefix = true
    }

    when (state) {
        is EpisodePlaybackState.Unplayed -> {
            val durationText = durationSeconds.takeIf { it > 0 }?.let { makeTimeString(it * 1000L) }
            if (durationText != null) {
                Text(
                    text = if (hasPrefix) " • $durationText" else durationText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        is EpisodePlaybackState.InProgress -> {
            if (!omitInProgressStatus) {
                val remainingText =
                    if (state.durationMs > 0L) {
                        formatPodcastRemainingTime(state.remainingMs)
                    } else {
                        makeTimeString(state.positionMs)
                    }
                Text(
                    text = if (hasPrefix) " • $remainingText" else remainingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        is EpisodePlaybackState.Played -> {
            if (hasPrefix) {
                Text(
                    text = " • ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = stringResource(R.string.podcast_episode_played),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.PodcastEpisodeProgressRow(
    state: EpisodePlaybackState,
    showRemainingTime: Boolean = false,
) {
    if (state !is EpisodePlaybackState.InProgress || state.durationMs <= 0L) return
    if (showRemainingTime) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .width(72.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(state.progressFraction)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatPodcastRemainingTime(state.remainingMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                softWrap = false,
            )
        }
    } else {
        PodcastEpisodeProgressBar(state = state)
    }
}

@Composable
internal fun ColumnScope.PodcastEpisodeProgressBar(
    state: EpisodePlaybackState,
) {
    if (state !is EpisodePlaybackState.InProgress || state.durationMs <= 0L) return
    Box(
        modifier =
            Modifier
                .padding(top = 5.dp)
                .width(104.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(state.progressFraction)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
        )
    }
}
