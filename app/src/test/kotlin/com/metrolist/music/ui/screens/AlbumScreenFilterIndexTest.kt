/**
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.screens

import android.app.Application
import com.metrolist.music.db.entities.AlbumEntity
import com.metrolist.music.db.entities.AlbumWithSongs
import com.metrolist.music.db.entities.ArtistEntity
import com.metrolist.music.db.entities.Song
import com.metrolist.music.db.entities.SongEntity
import com.metrolist.music.playback.queues.LocalAlbumRadio
import com.metrolist.music.utils.ContentFilterSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class AlbumScreenFilterIndexTest {
    @Test
    fun `clicking filtered album tracks plays exact song when short interludes are hidden`() = runBlocking {
        val durations = listOf(
            180, 145, 220, 190, 210, 230, 160,
            6, // Hidden track #8 (short interlude)
            240, 260, 200, 175, 195,
            19, // Hidden track #14 (short interlude)
            250, 215, 270, 225,
        )
        val albumWithSongs = buildAlbum(
            durations.mapIndexed { index, duration ->
                song(id = "track-${index + 1}", duration = duration)
            },
        )
        val filter = ContentFilterSnapshot(hideShortSongs = true, minimumSongDurationSeconds = 30)

        val visibleTracks = filterAlbumSongs(albumWithSongs.songs, filter)
        assertEquals(durations.size - 2, visibleTracks.size)

        visibleTracks.forEach { (originalIndex, expectedSong) ->
            val rawStatus = LocalAlbumRadio(albumWithSongs, startIndex = originalIndex).getInitialStatus()
            val filteredStatus = filter.filterQueueStatus(rawStatus)
            assertEquals(
                "Mismatch for visible track ${expectedSong.id} (originalIndex=$originalIndex)",
                expectedSong.id,
                filteredStatus.items[filteredStatus.mediaItemIndex].mediaId,
            )
        }
    }

    @Test
    fun `clicking filtered album tracks preserves target across explicit filter and duplicate ids`() = runBlocking {
        val songs = listOf(
            song(id = "explicit-0", explicit = true, duration = 180),
            song(id = "clean-1", explicit = false, duration = 200),
            song(id = "dup-song", explicit = false, duration = 190),
            song(id = "explicit-3", explicit = true, duration = 210),
            song(id = "dup-song", explicit = false, duration = 190),
            song(id = "clean-5", explicit = false, duration = 220),
        )
        val albumWithSongs = buildAlbum(songs)
        val filter = ContentFilterSnapshot(hideExplicit = true)

        val visibleTracks = filterAlbumSongs(albumWithSongs.songs, filter)
        assertEquals(listOf(1, 2, 4, 5), visibleTracks.map { it.originalIndex })

        visibleTracks.forEach { (originalIndex, expectedSong) ->
            val rawStatus = LocalAlbumRadio(albumWithSongs, startIndex = originalIndex).getInitialStatus()
            val filteredStatus = filter.filterQueueStatus(rawStatus)
            assertEquals(
                expectedSong.id,
                filteredStatus.items[filteredStatus.mediaItemIndex].mediaId,
            )
            // Duplicate IDs at different album positions must resolve to the exact filtered queue slot.
            val expectedFilteredIndex = visibleTracks.indexOfFirst { it.originalIndex == originalIndex }
            assertEquals(expectedFilteredIndex, filteredStatus.mediaItemIndex)
        }
    }

    private fun buildAlbum(songs: List<Song>): AlbumWithSongs =
        AlbumWithSongs(
            album = AlbumEntity(
                id = "album-illinois",
                playlistId = "OLAK5uy_illinois",
                title = "Illinois",
                songCount = songs.size,
                duration = songs.sumOf { it.song.duration },
            ),
            artists = listOf(ArtistEntity(id = "artist-1", name = "Sufjan Stevens")),
            songs = songs,
        )

    private fun song(
        id: String,
        duration: Int,
        explicit: Boolean = false,
    ): Song =
        Song(
            song = SongEntity(
                id = id,
                title = id,
                duration = duration,
                explicit = explicit,
                albumId = "album-illinois",
                albumName = "Illinois",
            ),
            artists = listOf(ArtistEntity(id = "artist-1", name = "Sufjan Stevens")),
        )
}
