package com.metrolist.music.lyrics

import android.app.Application
import com.metrolist.music.betterlyrics.TTMLParser
import com.metrolist.music.models.MediaMetadata
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], manifest = Config.NONE)
class SongwritersRepositoryTest {
    private lateinit var app: Application

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        ProviderSongwritersCache.clearForTest()
        app.cacheDir.resolve("songwriters_cache.json").delete()
    }

    @Test
    fun `parseSongwriters extracts distinct non-blank names from iTunesMetadata`() {
        val ttml =
            """
            <tt xmlns="http://www.w3.org/ns/ttml">
              <head>
                <metadata>
                  <iTunesMetadata xmlns="http://music.apple.com/lyric-ttml-internal">
                    <songwriters>
                      <songwriter>Abel Tesfaye</songwriter>
                      <songwriter> Max Martin </songwriter>
                      <songwriter>Abel Tesfaye</songwriter>
                      <songwriter>   </songwriter>
                    </songwriters>
                  </iTunesMetadata>
                </metadata>
              </head>
              <body />
            </tt>
            """.trimIndent()

        assertEquals(listOf("Abel Tesfaye", "Max Martin"), TTMLParser.parseSongwriters(ttml))
    }

    @Test
    fun `repository prefers cached provider writers and falls back from MPTC to BetterLyrics`() =
        runBlocking {
            val metaA = MediaMetadata(id = "vidA", title = "Song A", artists = listOf(MediaMetadata.Artist(null, "Artist A")), duration = 200)
            ProviderSongwritersCache.put(app, "vidA", listOf("Cached Writer"))

            var mptcCalls = 0
            val repoWithCached =
                SongwritersRepository(
                    context = app,
                    localeTagProvider = { "zh-CN" },
                    fetchYouTubeSongwriters = {
                        mptcCalls++
                        Result.success(listOf("MPTC Writer"))
                    },
                    isBetterLyricsEnabled = { true },
                    fetchBetterLyricsSongwriters = { listOf("BL Writer") },
                )
            assertEquals(listOf("Cached Writer"), repoWithCached.getSongwriters(metaA))
            assertEquals(0, mptcCalls)

            val metaB = MediaMetadata(id = "vidB", title = "Song B", artists = listOf(MediaMetadata.Artist(null, "Artist B")), duration = 210)
            val repoFallback =
                SongwritersRepository(
                    context = app,
                    localeTagProvider = { "zh-CN" },
                    fetchYouTubeSongwriters = { Result.success(emptyList()) },
                    isBetterLyricsEnabled = { true },
                    fetchBetterLyricsSongwriters = { listOf("TTML Writer 1", "TTML Writer 2") },
                )
            assertEquals(listOf("TTML Writer 1", "TTML Writer 2"), repoFallback.getSongwriters(metaB))
            // Second read should hit persisted ProviderSongwritersCache immediately.
            assertEquals(listOf("TTML Writer 1", "TTML Writer 2"), repoFallback.getSongwriters("vidB"))
        }

    @Test
    fun `transient MPTC failure retries once and does not cache empty result on failure`() =
        runBlocking {
            val meta = MediaMetadata(id = "vidTransient", title = "Transient Song", artists = listOf(MediaMetadata.Artist(null, "Artist")), duration = 180)
            var attempts = 0
            val repo =
                SongwritersRepository(
                    context = app,
                    localeTagProvider = { "en" },
                    fetchYouTubeSongwriters = {
                        attempts++
                        if (attempts < 3) {
                            Result.failure(java.io.IOException("Cold-start auth not ready"))
                        } else {
                            Result.success(listOf("Recovered Writer"))
                        }
                    },
                    isBetterLyricsEnabled = { false },
                    fetchBetterLyricsSongwriters = { emptyList() },
                )

            // First call retries once (2 attempts fail) and returns empty WITHOUT caching negative result
            assertEquals(emptyList<String>(), repo.getSongwriters(meta))
            assertEquals(2, attempts)

            // Subsequent call retries cleanly and succeeds
            assertEquals(listOf("Recovered Writer"), repo.getSongwriters(meta))
            assertEquals(3, attempts)
        }

    @Test
    fun `offline mode skips remote songwriter lookups without caching misses`() =
        runBlocking {
            val meta = MediaMetadata(id = "vidOffline", title = "Offline Song", artists = listOf(MediaMetadata.Artist(null, "Artist")), duration = 180)
            var online = false
            var mptcCalls = 0
            val repo =
                SongwritersRepository(
                    context = app,
                    localeTagProvider = { "en" },
                    fetchYouTubeSongwriters = {
                        mptcCalls++
                        Result.success(listOf("Online Writer"))
                    },
                    isBetterLyricsEnabled = { true },
                    fetchBetterLyricsSongwriters = { listOf("BL Writer") },
                    isOnline = { online },
                )

            assertEquals(emptyList<String>(), repo.getSongwriters(meta))
            assertEquals(0, mptcCalls)

            online = true
            assertEquals(listOf("Online Writer"), repo.getSongwriters(meta))
            assertEquals(1, mptcCalls)
        }
}
