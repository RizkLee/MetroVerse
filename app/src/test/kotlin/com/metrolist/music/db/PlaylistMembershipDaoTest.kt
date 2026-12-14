/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.db

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.metrolist.music.db.entities.PlaylistEntity
import com.metrolist.music.db.entities.PlaylistSongMap
import com.metrolist.music.db.entities.SongEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [28], manifest = Config.NONE)
class PlaylistMembershipDaoTest {
    private lateinit var database: InternalDatabase
    private lateinit var dao: DatabaseDao

    @Before
    fun setUp() {
        database =
            Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext<Application>(),
                InternalDatabase::class.java,
            ).allowMainThreadQueries().build()
        dao = database.dao
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `playlistsContainingAnySong returns matching playlists across multiple candidates`() =
        runBlocking {
            dao.insert(SongEntity(id = "song-1", title = "One"))
            dao.insert(SongEntity(id = "song-2", title = "Two"))
            dao.insert(SongEntity(id = "song-3", title = "Three"))
            dao.insert(PlaylistEntity(id = "pl-1", name = "Playlist 1"))
            dao.insert(PlaylistEntity(id = "pl-2", name = "Playlist 2"))
            dao.insert(PlaylistEntity(id = "pl-3", name = "Playlist 3"))

            dao.insert(PlaylistSongMap(playlistId = "pl-1", songId = "song-1", position = 0))
            dao.insert(PlaylistSongMap(playlistId = "pl-3", songId = "song-2", position = 0))

            assertEquals(
                setOf("pl-1", "pl-3"),
                dao.playlistsContainingAnySong(
                    playlistIds = listOf("pl-1", "pl-2", "pl-3"),
                    songIds = listOf("song-1", "song-2", "song-3"),
                ),
            )
            assertTrue(dao.playlistsContainingAnySong(emptyList(), listOf("song-1")).isEmpty())
            assertTrue(dao.playlistsContainingAnySong(listOf("pl-1"), emptyList()).isEmpty())
        }

    @Test
    fun `batched membership and duplicate queries stay below SQLite bind limit beyond 1000 songs`() =
        runBlocking {
            dao.insert(PlaylistEntity(id = "pl-large", name = "Large Playlist"))
            val allSongIds =
                (1..1250).map { index ->
                    "song-$index".also { songId ->
                        dao.insert(SongEntity(id = songId, title = "Track $index"))
                    }
                }
            dao.insert(PlaylistSongMap(playlistId = "pl-large", songId = "song-1", position = 0))
            dao.insert(PlaylistSongMap(playlistId = "pl-large", songId = "song-1200", position = 1))

            assertEquals(
                setOf("pl-large"),
                dao.playlistsContainingAnySong(
                    playlistIds = listOf("pl-large"),
                    songIds = allSongIds,
                ),
            )
            assertEquals(
                listOf("song-1", "song-1200"),
                dao.playlistDuplicates("pl-large", allSongIds).sorted(),
            )
        }
}
