package com.metrolist.music.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test

class CrossfadeTargetIndexTest {
    @Test
    fun `repeatOneWithEmptyTimelineReturnsIndexUnset`() {
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ONE,
                currentIndex = 0,
                nextIndex = C.INDEX_UNSET,
                itemCount = 0,
            ),
        )
    }

    @Test
    fun `repeatOneWithOutOfBoundsIndexReturnsIndexUnset`() {
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ONE,
                currentIndex = -1,
                nextIndex = C.INDEX_UNSET,
                itemCount = 2,
            ),
        )
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ONE,
                currentIndex = 2,
                nextIndex = 0,
                itemCount = 2,
            ),
        )
    }

    @Test
    fun `repeatOneWithValidIndexReturnsCurrentIndex`() {
        assertEquals(
            1,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ONE,
                currentIndex = 1,
                nextIndex = 2,
                itemCount = 3,
            ),
        )
    }

    @Test
    fun `nonRepeatOneUsesNextIndexWhenInBoundsAndUnsetOtherwise`() {
        assertEquals(
            2,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ALL,
                currentIndex = 1,
                nextIndex = 2,
                itemCount = 3,
            ),
        )
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_OFF,
                currentIndex = 1,
                nextIndex = C.INDEX_UNSET,
                itemCount = 3,
            ),
        )
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ALL,
                currentIndex = 0,
                nextIndex = 3,
                itemCount = 3,
            ),
        )
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ALL,
                currentIndex = 0,
                nextIndex = -1,
                itemCount = 3,
            ),
        )
        assertEquals(
            C.INDEX_UNSET,
            resolveCrossfadeTargetIndex(
                repeatMode = Player.REPEAT_MODE_ALL,
                currentIndex = 0,
                nextIndex = 0,
                itemCount = 0,
            ),
        )
    }
}
