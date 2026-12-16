package com.metrolist.music.extensions

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy

class PlayerExtBoundsTest {
    private fun fakePlayer(
        timeline: Timeline,
        currentIndex: Int,
        items: List<MediaItem>,
    ): Player =
        Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getCurrentTimeline" -> timeline
                "getCurrentMediaItemIndex" -> currentIndex
                "getMediaItemCount" -> items.size
                "getMediaItemAt" -> {
                    val idx = args?.get(0) as Int
                    items.getOrElse(idx) { throw IndexOutOfBoundsException("index=$idx size=${items.size}") }
                }
                "getShuffleModeEnabled" -> false
                "getRepeatMode" -> Player.REPEAT_MODE_OFF
                else -> error("Unexpected Player call: ${method.name}")
            }
        } as Player

    private fun multiItemTimeline(items: List<MediaItem>): Timeline =
        object : Timeline() {
            override fun getWindowCount(): Int = items.size

            override fun getWindow(windowIndex: Int, window: Window, defaultPositionProjectionUs: Long): Window {
                if (windowIndex !in items.indices) {
                    throw IndexOutOfBoundsException("windowIndex=$windowIndex size=${items.size}")
                }
                return window.apply {
                    uid = "uid-$windowIndex"
                    mediaItem = items[windowIndex]
                    firstPeriodIndex = windowIndex
                    lastPeriodIndex = windowIndex
                }
            }

            override fun getPeriodCount(): Int = items.size

            override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period {
                if (periodIndex !in items.indices) {
                    throw IndexOutOfBoundsException("periodIndex=$periodIndex size=${items.size}")
                }
                return period.set("id-$periodIndex", "uid-$periodIndex", periodIndex, 0L, 0L)
            }

            override fun getIndexOfPeriod(uid: Any): Int =
                items.indices.firstOrNull { "uid-$it" == uid } ?: C.INDEX_UNSET

            override fun getUidOfPeriod(periodIndex: Int): Any = "uid-$periodIndex"
        }

    @Test
    fun `empty timeline with prospective index 0 never throws in PlayerExt helpers`() {
        val player = fakePlayer(Timeline.EMPTY, currentIndex = 0, items = emptyList())

        assertEquals(emptyList<Timeline.Window>(), player.getQueueWindows())
        assertEquals(-1, player.getCurrentQueueIndex())
        assertNull(player.findNextMediaItemById("song-0"))
    }

    @Test
    fun `out of bounds currentMediaItemIndex returns safe defaults on populated timeline`() {
        val items = listOf("song-0", "song-1").map { MediaItem.Builder().setMediaId(it).build() }
        val timeline = multiItemTimeline(items)

        val negativeIndexPlayer = fakePlayer(timeline, currentIndex = C.INDEX_UNSET, items = items)
        assertEquals(emptyList<Timeline.Window>(), negativeIndexPlayer.getQueueWindows())
        assertEquals(-1, negativeIndexPlayer.getCurrentQueueIndex())
        assertEquals("song-1", negativeIndexPlayer.findNextMediaItemById("song-1")?.mediaId)

        val overflowIndexPlayer = fakePlayer(timeline, currentIndex = 2, items = items)
        assertEquals(emptyList<Timeline.Window>(), overflowIndexPlayer.getQueueWindows())
        assertEquals(-1, overflowIndexPlayer.getCurrentQueueIndex())
        assertNull(overflowIndexPlayer.findNextMediaItemById("song-0"))
    }

    @Test
    fun `valid populated timeline preserves expected queue windows, index, and lookup`() {
        val items = listOf("song-0", "song-1").map { MediaItem.Builder().setMediaId(it).build() }
        val player = fakePlayer(multiItemTimeline(items), currentIndex = 1, items = items)

        assertEquals(listOf("song-0", "song-1"), player.getQueueWindows().map { it.mediaItem.mediaId })
        assertEquals(1, player.getCurrentQueueIndex())
        assertEquals("song-1", player.findNextMediaItemById("song-1")?.mediaId)
    }
}
