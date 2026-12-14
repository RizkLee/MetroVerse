/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component.lyrics.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleLyricsTimingTest {
    @Test
    fun `computeAppleFinishSweepDurationMs skips sub-4px tails and bounds fast sweep`() {
        assertEquals(0, computeAppleFinishSweepDurationMs(0f, 0f))
        assertEquals(0, computeAppleFinishSweepDurationMs(0.5f, 300f))
        assertEquals(0, computeAppleFinishSweepDurationMs(296.5f, 300f))
        assertEquals(20, computeAppleFinishSweepDurationMs(280f, 300f))
        val mid = computeAppleFinishSweepDurationMs(150f, 300f)
        assertTrue("Expected sweep in 20..75ms, got $mid", mid in 20..75)
        assertEquals(75, computeAppleFinishSweepDurationMs(5f, 300f))
    }

    @Test
    fun `resolveWordTimedLineEndMs preserves actual last word end over gap delays`() {
        assertEquals(4200L, resolveWordTimedLineEndMs(wordEndMs = 4200L, nextMainStartMs = 5300L))
        assertEquals(5300L, resolveWordTimedLineEndMs(wordEndMs = null, nextMainStartMs = 5300L))
        assertEquals(Long.MAX_VALUE, resolveWordTimedLineEndMs(wordEndMs = null, nextMainStartMs = null))
    }

    @Test
    fun `computeAppleInactiveHighlightStrength maintains continuous colorState fade after line finishes`() {
        // After a line finishes singing (reachedLineEnd = true), inactive strength follows 1f - colorState
        // directly so ending the sweep never pops brightness back up to simpleState.
        assertEquals(1.0f, computeAppleInactiveHighlightStrength(reachedLineEnd = true, colorState = 0f, simpleState = 0f), 1e-6f)
        assertEquals(0.4f, computeAppleInactiveHighlightStrength(reachedLineEnd = true, colorState = 0.6f, simpleState = 1.0f), 1e-6f)
        assertEquals(0.0f, computeAppleInactiveHighlightStrength(reachedLineEnd = true, colorState = 1.2f, simpleState = 0.8f), 1e-6f)

        // Upcoming or unplayed lines rely on simpleState.
        assertEquals(0.0f, computeAppleInactiveHighlightStrength(reachedLineEnd = false, colorState = 0.0f, simpleState = 0.0f), 1e-6f)
        assertEquals(0.35f, computeAppleInactiveHighlightStrength(reachedLineEnd = false, colorState = 1.0f, simpleState = 0.35f), 1e-6f)
    }

    @Test
    fun `computeAppleGlowRetention fades glow synchronously as line loses highlight`() {
        assertEquals(1f, computeAppleGlowRetention(isActiveLine = true, showActiveWipe = true, colorState = 0.8f, simpleState = 0.1f), 0f)
        assertEquals(0.4f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = true, colorState = 0.6f, simpleState = 0.9f), 1e-6f)
        assertEquals(0.4f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = false, colorState = 0.6f, simpleState = 0.9f, reachedLineEnd = true), 1e-6f)
        assertEquals(0f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = true, colorState = 1.2f, simpleState = 0.9f), 0f)
        assertEquals(0.25f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = false, colorState = 1f, simpleState = 0.25f, reachedLineEnd = false), 1e-6f)
    }
}
