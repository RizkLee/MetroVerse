package com.metrolist.music.podcast

import android.content.Context
import com.metrolist.music.R
import com.metrolist.music.cache.PodcastImageCachePolicy
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.PodcastEntity
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.podcast.transcript.PodcastFeedTranscripts
import com.metrolist.music.podcast.transcript.PodcastTranscriptParser
import com.metrolist.music.podcast.transcript.TranscriptRepository
import com.prof18.rssparser.RssParser
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.core.content.edit
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

const val PODCAST_USER_AGENT = "MetroVerse/1.3.6 (Android; Podcast)"

@Singleton
class PodcastRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val transcriptRepository: TranscriptRepository,
    private val podcastImageCachePolicy: PodcastImageCachePolicy = PodcastImageCachePolicy(),
) {
    private val appleFeedIdsPrefs =
        context.getSharedPreferences("podcast_apple_feed_ids", Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val client = HttpClient(CIO) {
        followRedirects = true
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 30_000
        }
    }

    suspend fun search(
        query: String,
        country: String = defaultCountry(),
    ): List<PodcastDiscoverItem> {
        if (query.isBlank()) return emptyList()
        val response = client.get("https://itunes.apple.com/search") {
            parameter("media", "podcast")
            parameter("entity", "podcast")
            parameter("limit", 40)
            parameter("country", country)
            parameter("term", query.trim())
            header(HttpHeaders.UserAgent, PODCAST_USER_AGENT)
        }
        check(response.status.isSuccess()) { "Apple Podcasts search failed (${response.status.value})" }
        return json.decodeFromString<ApplePodcastSearchResponse>(response.bodyAsText())
            .results
            .map(ApplePodcastSearchResult::toDiscoverItem)
            .filter { it.appleId.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.appleId }
    }

    suspend fun topPodcasts(
        country: String = defaultCountry(),
        limit: Int = 25,
        genreId: Int? = null,
    ): List<PodcastDiscoverItem> {
        val genreSegment = genreId?.let { "genre=$it/" }.orEmpty()
        val response = client.get(
            "https://itunes.apple.com/${country.lowercase(Locale.US)}/rss/toppodcasts/limit=$limit/${genreSegment}explicit=true/json",
        ) {
            header(HttpHeaders.UserAgent, PODCAST_USER_AGENT)
        }
        check(response.status.isSuccess()) { "Apple Podcasts chart failed (${response.status.value})" }

        val root = json.parseToJsonElement(response.bodyAsText()).jsonObject
        val entries = root["feed"]?.jsonObject?.get("entry")?.jsonArray.orEmpty()
        return entries.mapNotNull { element ->
            val entry = element.jsonObject
            val appleId = entry["id"]?.jsonObject
                ?.get("attributes")?.jsonObject
                ?.get("im:id")?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val title = entry["im:name"]?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
                ?: entry["title"]?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val author = entry["im:artist"]?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull.orEmpty()
            val artwork = entry["im:image"]?.jsonArray?.lastOrNull()?.jsonObject
                ?.get("label")?.jsonPrimitive?.contentOrNull
            val description = entry["summary"]?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
            PodcastDiscoverItem(
                appleId = appleId,
                title = title,
                author = author,
                artworkUrl = artwork,
                description = description,
            )
        }
    }

    suspend fun importPodcast(
        item: PodcastDiscoverItem,
        subscribe: Boolean = false,
    ): PodcastEntity {
        val feedUrl = item.feedUrl?.trim()?.takeIf(String::isNotEmpty) ?: resolveAppleFeedUrl(item.appleId)
        val normalizedFeedUrl = normalizeFeedUrl(feedUrl)
        saveAppleIdMapping(normalizedFeedUrl, item.appleId)
        return fetchFeed(
            inputUrl = normalizedFeedUrl,
            subscribe = subscribe,
            fallbackArtworkUrl = item.artworkUrl,
            appleIdHint = item.appleId,
            fallbackTitle = item.title,
        )
    }

    suspend fun fetchFeed(
        inputUrl: String,
        subscribe: Boolean? = null,
        fallbackArtworkUrl: String? = null,
        appleIdHint: String? = null,
        fallbackTitle: String? = null,
    ): PodcastEntity {
        val feedUrl = normalizeFeedUrl(inputUrl)
        appleIdHint?.trim()?.takeIf { it.isNotEmpty() }?.let { saveAppleIdMapping(feedUrl, it) }
        val existing = database.podcastByFeedUrl(feedUrl)

        val response = try {
            client.get(feedUrl) {
                header(HttpHeaders.Accept, "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
                header(HttpHeaders.UserAgent, PODCAST_USER_AGENT)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            return tryAppleEpisodeFallback(
                feedUrl = feedUrl,
                existing = existing,
                subscribe = subscribe,
                fallbackArtworkUrl = fallbackArtworkUrl,
                fallbackTitle = fallbackTitle,
                appleIdHint = appleIdHint,
            ) ?: throw error
        }

        val status = response.status
        val contentType = response.contentType()?.toString()
        val body = if (status.isSuccess()) response.bodyAsText() else ""
        val blockedByStatus = status == HttpStatusCode.Unauthorized ||
            status == HttpStatusCode.Forbidden ||
            status == HttpStatusCode.Gone
        val blockedPayload = status.isSuccess() && isHtmlOrBlockedFeedPayload(contentType, body)

        if (status.isSuccess() && !blockedPayload) {
            val rss = try {
                RssParser().parse(body)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                return tryAppleEpisodeFallback(
                    feedUrl = feedUrl,
                    existing = existing,
                    subscribe = subscribe,
                    fallbackArtworkUrl = fallbackArtworkUrl,
                    fallbackTitle = fallbackTitle,
                    appleIdHint = appleIdHint,
                ) ?: error(context.getString(R.string.podcast_feed_parse_error))
            }

            val feedTranscripts = runCatching { PodcastTranscriptParser.extractFeedTranscripts(body) }
                .getOrDefault(PodcastFeedTranscripts())
            val podcastId = existing?.id ?: podcastIdForFeed(feedUrl)
            val title = rss.title?.trim().orEmpty().ifBlank { existing?.title ?: fallbackTitle ?: feedUrl }
            val author = rss.itunesChannelData?.author?.trim().orEmpty().ifBlank { existing?.author.orEmpty() }
            val artwork = resolvePodcastChannelArtworkUrl(
                itunesImage = rss.itunesChannelData?.image,
                rssImage = rss.image?.url,
                fallbackArtwork = fallbackArtworkUrl,
                existingArtwork = existing?.thumbnailUrl,
            ).orEmpty()
            podcastImageCachePolicy.protectPrimaryUrl(artwork)
            val now = LocalDateTime.now()
            val podcast = PodcastEntity(
                id = podcastId,
                title = title,
                author = author.ifBlank { null },
                thumbnailUrl = artwork.ifBlank { null },
                feedUrl = feedUrl,
                description = cleanText(rss.description).ifBlank { existing?.description },
                websiteUrl = rss.link?.trim()?.takeIf { it.isNotEmpty() } ?: existing?.websiteUrl,
                language = feedTranscripts.channelLanguage ?: existing?.language,
                bookmarkedAt = when (subscribe) {
                    true -> existing?.bookmarkedAt ?: now
                    false, null -> existing?.bookmarkedAt
                },
                lastUpdateTime = now,
            )
            database.upsert(podcast)

            rss.items.asSequence()
                .mapNotNull { item ->
                    val mediaUrl = (item.audio ?: item.video)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: return@mapNotNull null
                    val episodeId = episodeIdForFeed(feedUrl, item.guid, mediaUrl)
                    MediaMetadata(
                        id = episodeId,
                        title = item.title?.trim().orEmpty().ifBlank { context.getString(android.R.string.untitled) },
                        artists = listOf(
                            MediaMetadata.Artist(
                                id = podcastId,
                                name = item.author?.trim().orEmpty().ifBlank { author.ifBlank { title } },
                            ),
                        ),
                        duration = parsePodcastDuration(item.itunesItemData?.duration),
                        thumbnailUrl = resolvePodcastEpisodeArtworkUrl(
                            itunesImage = item.itunesItemData?.image,
                            itemImage = item.image,
                            mediaUrl = mediaUrl,
                            channelArtwork = artwork,
                        ),
                        album = MediaMetadata.Album(id = podcastId, title = title),
                        isEpisode = true,
                        mediaUrl = mediaUrl,
                        shareUrl = item.link?.trim()?.takeIf { it.isNotEmpty() },
                        description = cleanText(item.description).ifBlank { null },
                        publishedAt = parsePodcastDate(item.pubDate),
                    )
                }
                .take(MAX_EPISODES_PER_FEED)
                .forEach { metadata ->
                    podcastImageCachePolicy.registerEpisodeArtwork(metadata.thumbnailUrl, artwork)
                    val existingSong = database.getSongByIdBlocking(metadata.id)
                    if (existingSong == null) {
                        database.insert(metadata)
                    } else {
                        database.update(existingSong, metadata)
                    }
                }

            persistTranscriptRefs(feedUrl, feedTranscripts)
            return podcast
        }

        tryAppleEpisodeFallback(
            feedUrl = feedUrl,
            existing = existing,
            subscribe = subscribe,
            fallbackArtworkUrl = fallbackArtworkUrl,
            fallbackTitle = fallbackTitle,
            appleIdHint = appleIdHint,
        )?.let { return it }

        if (blockedByStatus || blockedPayload) {
            error(context.getString(R.string.podcast_feed_access_restricted))
        }
        error("Podcast feed failed (${status.value})")
    }

    private suspend fun tryAppleEpisodeFallback(
        feedUrl: String,
        existing: PodcastEntity?,
        subscribe: Boolean?,
        fallbackArtworkUrl: String?,
        fallbackTitle: String?,
        appleIdHint: String?,
    ): PodcastEntity? {
        return try {
            val appleId = appleIdHint?.trim()?.takeIf { it.isNotEmpty() }
                ?: savedAppleId(feedUrl)
                ?: reverseLookupAppleId(feedUrl, existing?.title ?: fallbackTitle)
                ?: return null
            saveAppleIdMapping(feedUrl, appleId)

            val response = client.get("https://itunes.apple.com/lookup") {
                parameter("id", appleId)
                parameter("media", "podcast")
                parameter("entity", "podcastEpisode")
                parameter("limit", APPLE_FALLBACK_EPISODE_LIMIT)
                header(HttpHeaders.UserAgent, PODCAST_USER_AGENT)
            }
            if (!response.status.isSuccess()) return null

            val payload = json.decodeFromString<ApplePodcastEpisodeLookupResponse>(response.bodyAsText())
            val fallbackFeed = parseAppleEpisodeLookup(
                response = payload,
                feedUrl = feedUrl,
                fallbackArtworkUrl = fallbackArtworkUrl ?: existing?.thumbnailUrl,
                fallbackTitle = existing?.title ?: fallbackTitle,
            ) ?: return null

            val podcastId = existing?.id ?: podcastIdForFeed(feedUrl)
            val title = fallbackFeed.title.ifBlank { existing?.title ?: feedUrl }
            val author = fallbackFeed.author?.takeIf { it.isNotBlank() } ?: existing?.author.orEmpty()
            val artwork = resolvePodcastChannelArtworkUrl(
                itunesImage = fallbackFeed.artworkUrl,
                rssImage = null,
                fallbackArtwork = fallbackArtworkUrl,
                existingArtwork = existing?.thumbnailUrl,
            ).orEmpty()
            podcastImageCachePolicy.protectPrimaryUrl(artwork)
            val now = LocalDateTime.now()
            val podcast = PodcastEntity(
                id = podcastId,
                title = title,
                author = author.ifBlank { null },
                thumbnailUrl = artwork.ifBlank { null },
                feedUrl = feedUrl,
                description = existing?.description,
                websiteUrl = existing?.websiteUrl ?: fallbackFeed.websiteUrl,
                language = existing?.language ?: fallbackFeed.language,
                bookmarkedAt = when (subscribe) {
                    true -> existing?.bookmarkedAt ?: now
                    false, null -> existing?.bookmarkedAt
                },
                lastUpdateTime = now,
            )
            database.upsert(podcast)

            fallbackFeed.episodes.asSequence()
                .take(MAX_EPISODES_PER_FEED)
                .forEach { episode ->
                    val episodeId = episodeIdForFeed(feedUrl, episode.guid, episode.mediaUrl)
                    val metadata = MediaMetadata(
                        id = episodeId,
                        title = episode.title.ifBlank { context.getString(android.R.string.untitled) },
                        artists = listOf(
                            MediaMetadata.Artist(
                                id = podcastId,
                                name = author.ifBlank { title },
                            ),
                        ),
                        duration = episode.durationSeconds,
                        thumbnailUrl = resolvePodcastEpisodeArtworkUrl(
                            itunesImage = episode.artworkUrl,
                            itemImage = null,
                            mediaUrl = episode.mediaUrl,
                            channelArtwork = artwork,
                        ),
                        album = MediaMetadata.Album(id = podcastId, title = title),
                        isEpisode = true,
                        mediaUrl = episode.mediaUrl,
                        shareUrl = episode.shareUrl,
                        description = episode.description?.let(::cleanText)?.takeIf { it.isNotEmpty() },
                        publishedAt = episode.publishedAt,
                    )
                    podcastImageCachePolicy.registerEpisodeArtwork(metadata.thumbnailUrl, artwork)
                    val existingSong = database.getSongByIdBlocking(metadata.id)
                    if (existingSong == null) {
                        database.insert(metadata)
                    } else {
                        database.update(existingSong, metadata)
                    }
                }
            podcast
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun reverseLookupAppleId(feedUrl: String, titleHint: String?): String? {
        val targetKey = normalizeFeedLookupKey(feedUrl)
        val candidates = buildList {
            val title = titleHint?.trim()?.takeIf { it.isNotEmpty() }
            if (title != null) {
                val preferCn = inferFallbackPodcastLanguage(title, null) == "zh"
                val countries = if (preferCn) {
                    listOf("CN", defaultCountry()).distinct()
                } else {
                    listOf(defaultCountry(), "US").distinct()
                }
                countries.forEach { country -> add(title to country) }
            }
            add(feedUrl to defaultCountry())
        }
        for ((term, country) in candidates) {
            val response = client.get("https://itunes.apple.com/search") {
                parameter("media", "podcast")
                parameter("entity", "podcast")
                parameter("limit", 25)
                parameter("country", country)
                parameter("term", term)
                header(HttpHeaders.UserAgent, PODCAST_USER_AGENT)
            }
            if (!response.status.isSuccess()) continue
            val matched = json.decodeFromString<ApplePodcastSearchResponse>(response.bodyAsText())
                .results
                .firstOrNull { candidate ->
                    val candidateFeed = candidate.feedUrl?.takeIf { it.isNotBlank() } ?: return@firstOrNull false
                    candidate.collectionId > 0L && normalizeFeedLookupKey(candidateFeed) == targetKey
                }
            if (matched != null) return matched.collectionId.toString()
        }
        return null
    }

    private fun savedAppleId(feedUrl: String): String? =
        appleFeedIdsPrefs.getString(normalizeFeedLookupKey(feedUrl), null)?.takeIf { it.isNotBlank() }

    private fun saveAppleIdMapping(feedUrl: String, appleId: String) {
        val key = normalizeFeedLookupKey(feedUrl)
        if (key.isBlank() || appleId.isBlank()) return
        if (appleFeedIdsPrefs.getString(key, null) == appleId) return
        appleFeedIdsPrefs.edit { putString(key, appleId) }
    }

    private suspend fun persistTranscriptRefs(feedUrl: String, refs: PodcastFeedTranscripts) {
        transcriptRepository.updateFeedTranscripts(feedUrl, refs.channelLanguage, refs.episodes) { episode ->
            if (episode.guid == null && episode.audioUrl == null) {
                null
            } else {
                // Same identity rule as episode creation: guid wins, otherwise the media URL.
                episodeIdForFeed(feedUrl, episode.guid, episode.audioUrl.orEmpty())
            }
        }
    }

    suspend fun setSubscribed(podcastId: String, subscribed: Boolean) {
        val podcast = database.podcastOnce(podcastId) ?: return
        database.update(
            podcast.copy(
                bookmarkedAt = if (subscribed) podcast.bookmarkedAt ?: LocalDateTime.now() else null,
                lastUpdateTime = LocalDateTime.now(),
            ),
        )
    }

    suspend fun refreshSubscribed(): List<Result<PodcastEntity>> =
        database.subscribedRssPodcastsOnce().map { podcast ->
            runCatching { fetchFeed(requireNotNull(podcast.feedUrl), subscribe = null) }
        }

    private suspend fun resolveAppleFeedUrl(appleId: String): String {
        val response = client.get("https://itunes.apple.com/lookup") {
            parameter("id", appleId)
            parameter("entity", "podcast")
            header(HttpHeaders.UserAgent, PODCAST_USER_AGENT)
        }
        check(response.status.isSuccess()) { "Apple Podcasts lookup failed (${response.status.value})" }
        val result = json.decodeFromString<ApplePodcastLookupResponse>(response.bodyAsText())
        return resolveApplePodcastFeedUrl(appleId, result.results.map { it.feedUrl })
            ?: error(context.getString(R.string.podcast_feed_unavailable))
    }

    private fun defaultCountry(): String =
        Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase(Locale.US) ?: "US"

    private fun cleanText(value: String?): String =
        value?.let { Jsoup.parse(it).text().trim() }.orEmpty()

    private companion object {
        const val MAX_EPISODES_PER_FEED = 1000
        const val APPLE_FALLBACK_EPISODE_LIMIT = 200
    }
}
