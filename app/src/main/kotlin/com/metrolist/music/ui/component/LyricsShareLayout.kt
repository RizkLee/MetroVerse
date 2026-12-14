/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.ceil

internal object LyricsShareLayout {
    const val IMAGE_WIDTH = 2560
    const val IMAGE_HEIGHT = 2160
    const val REFERENCE_HEIGHT = 340f
    const val CONTENT_PADDING = 24f
    const val COVER_SIZE = 52f
    const val HEADER_GAP = 12f
    const val TITLE_MAX_LINES = 3
    const val MIN_LYRICS_TEXT_SIZE = 13f
    const val MAX_LYRICS_TEXT_SIZE = 50f
    const val LYRICS_LINE_HEIGHT_MULTIPLIER = 1.2f
    const val LYRICS_LETTER_SPACING = 0.005f
    const val HEADER_BOTTOM_PADDING = 12f
    const val FOOTER_TOP_PADDING = 12f
    const val FOOTER_LOGO_BOX_SIZE = 22f
    private const val MAX_IMAGE_HEIGHT = 8192

    fun imageHeightFor(title: String, artist: String, lyrics: String): Int {
        val scale = IMAGE_HEIGHT / REFERENCE_HEIGHT
        val padding = CONTENT_PADDING * scale
        val titleWidth = (IMAGE_WIDTH - padding * 2 - (COVER_SIZE + HEADER_GAP) * scale).toInt()
        val titleHeight = measureText(title, titleWidth, 18f * scale, bold = true, maxLines = TITLE_MAX_LINES).height
        val artistHeight = measureText(artist, titleWidth, 14f * scale, bold = false, maxLines = 1).height
        val headerHeight = maxOf(COVER_SIZE * scale, titleHeight + artistHeight + 2f * scale)
        val lyricsHeight = measureText(
            lyrics,
            (IMAGE_WIDTH - padding * 2).toInt(),
            MIN_LYRICS_TEXT_SIZE * scale,
            bold = true,
            lyrics = true,
        ).height
        val requiredHeight =
            padding * 2 +
                headerHeight +
                lyricsHeight +
                (HEADER_BOTTOM_PADDING + FOOTER_TOP_PADDING + FOOTER_LOGO_BOX_SIZE) * scale
        // Bound bitmap allocation for unusually large manually supplied lyric lines.
        return ceil(requiredHeight).toInt().coerceIn(IMAGE_HEIGHT, MAX_IMAGE_HEIGHT)
    }

    fun computeLyricsTextSizeSp(
        lyrics: String,
        lyricsWidthPx: Float,
        lyricsHeightPx: Float,
        densityScale: Float,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): Float {
        if (lyrics.isBlank() || lyricsWidthPx <= 0f || lyricsHeightPx <= 0f || densityScale <= 0f) {
            return MIN_LYRICS_TEXT_SIZE
        }
        val paint =
            TextPaint().apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
                letterSpacing = LYRICS_LETTER_SPACING
            }
        val widthInt = lyricsWidthPx.toInt().coerceAtLeast(1)
        var spSize = MAX_LYRICS_TEXT_SIZE
        while (spSize > MIN_LYRICS_TEXT_SIZE) {
            paint.textSize = spSize * densityScale
            val layout =
                StaticLayout.Builder
                    .obtain(lyrics, 0, lyrics.length, paint, widthInt)
                    .setAlignment(alignment)
                    .setLineSpacing(0f, LYRICS_LINE_HEIGHT_MULTIPLIER)
                    .setIncludePad(false)
                    .build()
            if (layout.height <= lyricsHeightPx) {
                break
            }
            spSize -= 1f
        }
        return spSize.coerceAtLeast(MIN_LYRICS_TEXT_SIZE)
    }

    fun computeExportLyricsTextSizeSp(title: String, artist: String, lyrics: String): Float {
        val scale = IMAGE_HEIGHT / REFERENCE_HEIGHT
        val padding = CONTENT_PADDING * scale
        val imageHeight = imageHeightFor(title, artist, lyrics)
        val headerTextMaxWidth = (IMAGE_WIDTH - padding * 2 - (COVER_SIZE + HEADER_GAP) * scale).toInt()
        val titleHeight = measureText(title, headerTextMaxWidth, 18f * scale, bold = true, maxLines = TITLE_MAX_LINES).height
        val artistHeight = measureText(artist, headerTextMaxWidth, 14f * scale, bold = false, maxLines = 1).height
        val coverArtSize = COVER_SIZE * scale
        val headerTextHeight = titleHeight + artistHeight + 2f * scale
        val titleY = (padding + coverArtSize / 2f - headerTextHeight / 2f).coerceAtLeast(padding)
        val lyricsTop = maxOf(padding + coverArtSize, titleY + headerTextHeight) + HEADER_BOTTOM_PADDING * scale
        val footerY = imageHeight - padding - FOOTER_LOGO_BOX_SIZE * scale
        val lyricsBottom = footerY - FOOTER_TOP_PADDING * scale
        return computeLyricsTextSizeSp(
            lyrics = lyrics,
            lyricsWidthPx = IMAGE_WIDTH - padding * 2,
            lyricsHeightPx = lyricsBottom - lyricsTop,
            densityScale = scale,
        )
    }

    private fun measureText(
        text: String,
        width: Int,
        size: Float,
        bold: Boolean,
        maxLines: Int = Int.MAX_VALUE,
        lyrics: Boolean = false,
    ): StaticLayout {
        val paint = TextPaint().apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            isAntiAlias = true
            if (lyrics) letterSpacing = LYRICS_LETTER_SPACING
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .apply {
                if (lyrics) {
                    setLineSpacing(0f, LYRICS_LINE_HEIGHT_MULTIPLIER)
                    setIncludePad(false)
                } else {
                    setEllipsize(android.text.TextUtils.TruncateAt.END)
                }
            }
            .build()
    }
}
