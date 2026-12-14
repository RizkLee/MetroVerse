package com.metrolist.music.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsShareLayoutTest {
    @Test
    fun `short lyrics export size uses MAX_LYRICS_TEXT_SIZE without legacy 24sp cap`() {
        val singleLineSizeSp =
            LyricsShareLayout.computeExportLyricsTextSizeSp(
                title = "Sample Track",
                artist = "Sample Artist",
                lyrics = "Bright star",
            )
        val twoLineSizeSp =
            LyricsShareLayout.computeExportLyricsTextSizeSp(
                title = "Sample Track",
                artist = "Sample Artist",
                lyrics = "A single bright line\nAnd one more line",
            )

        assertEquals(LyricsShareLayout.MAX_LYRICS_TEXT_SIZE, singleLineSizeSp, 0.01f)
        assertTrue(
            "Expected two-line export size above legacy 24sp preview cap, got $twoLineSizeSp",
            twoLineSizeSp > 30f,
        )
    }

    @Test
    fun `medium multi-line lyrics scale well above legacy preview cap and stay bounded`() {
        val mediumLyrics =
            """
            Line one of a chorus that fills space cleanly
            Line two keeps the rhythm moving along
            Line three brings another melody back again
            Line four closes out the stanza cleanly
            """.trimIndent()

        val sizeSp =
            LyricsShareLayout.computeExportLyricsTextSizeSp(
                title = "Medium Song",
                artist = "Artist",
                lyrics = mediumLyrics,
            )

        assertTrue(
            "Expected font size above legacy 17sp preview cap, got $sizeSp",
            sizeSp > 17f,
        )
        assertTrue(sizeSp <= LyricsShareLayout.MAX_LYRICS_TEXT_SIZE)
    }

    @Test
    fun `longer lyrics reduce export font size monotonically down to minimum and expand height`() {
        val mediumSize =
            LyricsShareLayout.computeExportLyricsTextSizeSp(
                title = "Track",
                artist = "Artist",
                lyrics = "First line\nSecond line\nThird line\nFourth line",
            )
        val longLyrics = (1..25).joinToString("\n") { "Verse line number $it with enough words to fill space" }
        val longSize =
            LyricsShareLayout.computeExportLyricsTextSizeSp(
                title = "Track",
                artist = "Artist",
                lyrics = longLyrics,
            )

        val longHeight = LyricsShareLayout.imageHeightFor("Track", "Artist", longLyrics)
        assertTrue("Expected longSize ($longSize) < mediumSize ($mediumSize), longHeight=$longHeight", longSize < mediumSize)
        assertEquals(LyricsShareLayout.MIN_LYRICS_TEXT_SIZE, longSize, 0.01f)
        assertTrue("Expected longHeight ($longHeight) > ${LyricsShareLayout.IMAGE_HEIGHT}", longHeight > LyricsShareLayout.IMAGE_HEIGHT)
    }

    @Test
    fun `computeLyricsTextSizeSp handles blank or non-positive bounds safely`() {
        assertEquals(
            LyricsShareLayout.MIN_LYRICS_TEXT_SIZE,
            LyricsShareLayout.computeLyricsTextSizeSp("", 500f, 500f, 6f),
            0.01f,
        )
        assertEquals(
            LyricsShareLayout.MIN_LYRICS_TEXT_SIZE,
            LyricsShareLayout.computeLyricsTextSizeSp("Hello", 0f, 500f, 6f),
            0.01f,
        )
    }
}
