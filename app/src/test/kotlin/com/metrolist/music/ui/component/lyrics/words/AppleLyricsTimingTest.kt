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
    fun `computeAppleFinishSweepDurationMs skips sub-2px tails and bounds fast sweep`() {
        assertEquals(0, computeAppleFinishSweepDurationMs(0f, 0f))
        assertEquals(0, computeAppleFinishSweepDurationMs(0.5f, 300f))
        assertEquals(0, computeAppleFinishSweepDurationMs(298.5f, 300f))
        assertEquals(35, computeAppleFinishSweepDurationMs(280f, 300f))
        val mid = computeAppleFinishSweepDurationMs(150f, 300f)
        assertTrue("Expected sweep in 35..110ms, got $mid", mid in 35..110)
        assertEquals(110, computeAppleFinishSweepDurationMs(5f, 300f))
    }

    @Test
    fun `resolveWordTimedLineEndMs preserves actual last word end over gap delays`() {
        assertEquals(4200L, resolveWordTimedLineEndMs(wordEndMs = 4200L, nextMainStartMs = 5300L))
        assertEquals(5300L, resolveWordTimedLineEndMs(wordEndMs = null, nextMainStartMs = 5300L))
        assertEquals(Long.MAX_VALUE, resolveWordTimedLineEndMs(wordEndMs = null, nextMainStartMs = null))
    }

    @Test
    fun `computeAppleGlowRetention fades glow synchronously as line loses highlight`() {
        assertEquals(1f, computeAppleGlowRetention(isActiveLine = true, showActiveWipe = true, colorState = 0.8f, simpleState = 0.1f), 0f)
        assertEquals(0.4f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = true, colorState = 0.6f, simpleState = 0.9f), 1e-6f)
        assertEquals(0f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = true, colorState = 1.2f, simpleState = 0.9f), 0f)
        assertEquals(0.25f, computeAppleGlowRetention(isActiveLine = false, showActiveWipe = false, colorState = 1f, simpleState = 0.25f), 1e-6f)
    }
}
