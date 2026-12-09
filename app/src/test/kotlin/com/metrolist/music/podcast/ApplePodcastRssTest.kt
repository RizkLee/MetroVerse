/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.podcast

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.metrolist.music.R
import com.prof18.rssparser.RssParser
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class ApplePodcastRssTest {
    @Test
    fun appleStyleRssProvidesTheAudioAndMetadataUsedByTheExistingImporter() = runBlocking {
        val channel = RssParser().parse(
            """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
                <channel>
                    <title>Apple News Today</title>
                    <link>https://www.apple.com/apple-news/</link>
                    <description>Daily news.</description>
                    <itunes:author>Apple News</itunes:author>
                    <item>
                        <title>Sample news episode</title>
                        <guid isPermaLink="false">news-episode-1</guid>
                        <pubDate>Sat, 24 Oct 2026 11:00:00 GMT</pubDate>
                        <enclosure url="https://news-assets.apple.com/sample.mp3" type="audio/mpeg" length="1000" />
                        <itunes:duration>12:35</itunes:duration>
                    </item>
                </channel>
            </rss>
            """.trimIndent(),
        )

        assertEquals("Apple News Today", channel.title)
        assertEquals("Apple News", channel.itunesChannelData?.author)
        val episode = channel.items.single()
        assertEquals("https://news-assets.apple.com/sample.mp3", episode.audio)
        assertEquals("news-episode-1", episode.guid)
        assertEquals(755, parsePodcastDuration(episode.itunesItemData?.duration))
        assertTrue(parsePodcastDate(episode.pubDate) != null)
    }

    @Test
    fun unavailableFeedExplanationIsLocalizedInEnglishAndChinese() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        fun message(locale: Locale): String {
            val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
            return context.createConfigurationContext(config).getString(R.string.podcast_feed_unavailable)
        }

        val english = message(Locale.ENGLISH)
        val chinese = message(Locale.SIMPLIFIED_CHINESE)
        assertTrue(english.contains("RSS"))
        assertTrue(chinese.contains("RSS"))
        assertNotEquals(english, chinese)
    }

    @Test
    fun channelArtworkPrefersItunesImageAndFallsBackWhenRssImageIsMissing() = runBlocking {
        val channel = RssParser().parse(
            """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
                <channel>
                    <title>Apple News In Conversation</title>
                    <itunes:image href="https://news-assets.apple.com/podcast/image/show.jpg" />
                    <item>
                        <title>Episode with cover</title>
                        <guid>ep-with-cover</guid>
                        <enclosure url="https://news-assets.apple.com/ep1.mp3" type="audio/mpeg" length="1000" />
                        <itunes:image href="https://news-assets.apple.com/ep1.png" />
                    </item>
                    <item>
                        <title>Episode without cover</title>
                        <guid>ep-without-cover</guid>
                        <enclosure url="https://news-assets.apple.com/ep2.mp3" type="audio/mpeg" length="1000" />
                    </item>
                </channel>
            </rss>
            """.trimIndent(),
        )

        val channelArtwork = resolvePodcastChannelArtworkUrl(
            itunesImage = channel.itunesChannelData?.image,
            rssImage = channel.image?.url,
            fallbackArtwork = "https://mzstatic.example.com/fallback.jpg",
            existingArtwork = null,
        )
        assertEquals("https://news-assets.apple.com/podcast/image/show.jpg", channelArtwork)

        assertEquals(
            "https://news-assets.apple.com/ep1.png",
            resolvePodcastEpisodeArtworkUrl(
                itunesImage = channel.items[0].itunesItemData?.image,
                itemImage = channel.items[0].image,
                mediaUrl = channel.items[0].audio.orEmpty(),
                channelArtwork = channelArtwork,
            ),
        )
        assertEquals(
            channelArtwork,
            resolvePodcastEpisodeArtworkUrl(
                itunesImage = channel.items[1].itunesItemData?.image,
                itemImage = channel.items[1].image,
                mediaUrl = channel.items[1].audio.orEmpty(),
                channelArtwork = channelArtwork,
            ),
        )
    }

    @Test
    fun mediaContentAudioUrlInItemImageIsRejectedAndFallsBackToShowCover() = runBlocking {
        val channel = RssParser().parse(
            """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:media="http://search.yahoo.com/mrss/">
                <channel>
                    <title>Learning English For Work</title>
                    <image><url>http://ichef.bbci.co.uk/images/ic/3000x3000/show.jpg</url></image>
                    <itunes:image href="http://ichef.bbci.co.uk/images/ic/3000x3000/show.jpg" />
                    <item>
                        <title>Office English</title>
                        <guid>bbc-ep-1</guid>
                        <enclosure url="http://open.live.bbc.co.uk/audio/ep1.mp3" type="audio/mpeg" length="3760000" />
                        <media:content url="http://open.live.bbc.co.uk/audio/ep1.mp3" fileSize="3760000" type="audio/mpeg" medium="audio" expression="full" duration="470" />
                    </item>
                </channel>
            </rss>
            """.trimIndent(),
        )

        val channelArtwork = resolvePodcastChannelArtworkUrl(
            itunesImage = channel.itunesChannelData?.image,
            rssImage = channel.image?.url,
            fallbackArtwork = null,
            existingArtwork = null,
        )
        assertEquals("http://ichef.bbci.co.uk/images/ic/3000x3000/show.jpg", channelArtwork)
        assertNull(sanitizePodcastArtworkUrl("http://open.live.bbc.co.uk/audio/ep1.mp3"))

        val episode = channel.items.single()
        assertEquals(
            channelArtwork,
            resolvePodcastEpisodeArtworkUrl(
                itunesImage = episode.itunesItemData?.image,
                itemImage = episode.image,
                mediaUrl = episode.audio.orEmpty(),
                channelArtwork = channelArtwork,
            ),
        )
    }
}
