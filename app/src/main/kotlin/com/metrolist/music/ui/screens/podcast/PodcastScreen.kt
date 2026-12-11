package com.metrolist.music.ui.screens.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.metrolist.music.LocalDownloadUtil
import com.metrolist.music.LocalNavController
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.PodcastRegionKey
import com.metrolist.music.constants.SearchSource
import com.metrolist.music.constants.SearchSourceKey
import com.metrolist.music.constants.SkipPlayedPodcastEpisodesKey
import com.metrolist.music.db.entities.PodcastEntity
import com.metrolist.music.db.entities.Song
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.podcast.EpisodePlaybackState
import com.metrolist.music.podcast.PodcastCategory
import com.metrolist.music.podcast.PodcastDiscoverItem
import com.metrolist.music.podcast.buildPodcastPlaybackQueue
import com.metrolist.music.podcast.defaultPodcastRegionCode
import com.metrolist.music.podcast.episodeResumePositionMs
import com.metrolist.music.podcast.isEpisodePlayed
import com.metrolist.music.podcast.normalizeFeedUrl
import com.metrolist.music.podcast.resolveEpisodePlaybackState
import com.metrolist.music.ui.component.Icon as ItemBadgeIcon
import com.metrolist.music.ui.component.LocalMenuState
import com.metrolist.music.ui.component.NavigationTitle
import com.metrolist.music.ui.component.SongListItem
import com.metrolist.music.ui.menu.SongMenu
import com.metrolist.music.ui.screens.MoodAndGenresButton
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.viewmodels.PodcastHomeViewModel
import com.metrolist.music.viewmodels.PodcastUiEvent

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PodcastScreen(
    snackbarHostState: SnackbarHostState,
    viewModel: PodcastHomeViewModel = hiltViewModel(),
) {
    val navController = LocalNavController.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val latestEpisodes by viewModel.latestEpisodes.collectAsStateWithLifecycle()
    val continueListening by viewModel.continueListening.collectAsStateWithLifecycle()
    val discover by viewModel.discover.collectAsStateWithLifecycle()
    val isLoadingDiscover by viewModel.isLoadingDiscover.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isOpening by viewModel.isOpening.collectAsStateWithLifecycle()
    val isDiscoverLoading = discover.isEmpty() && (isLoadingDiscover || isRefreshing)
    val isPullRefreshing = isRefreshing && discover.isNotEmpty()
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val currentMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val refreshState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    var showAddFeed by rememberSaveable { mutableStateOf(false) }
    var feedUrl by rememberSaveable { mutableStateOf("") }
    var podcastRegion by rememberPreference(PodcastRegionKey, defaultPodcastRegionCode())
    var searchSource by rememberEnumPreference(SearchSourceKey, SearchSource.ONLINE)
    val skipPlayedPodcastEpisodes by rememberPreference(SkipPlayedPodcastEpisodesKey, defaultValue = false)
    val podcastArtworks = remember(subscriptions) {
        subscriptions.associate { it.id to it.thumbnailUrl }
    }

    LaunchedEffect(podcastRegion) {
        viewModel.setCountry(podcastRegion)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PodcastUiEvent.OpenPodcast -> navController.navigate("rss_podcast/${event.podcastId}")
                is PodcastUiEvent.Error -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    if (showAddFeed) {
        AddRssFeedDialog(
            feedUrl = feedUrl,
            onFeedUrlChange = { feedUrl = it },
            onDismiss = { showAddFeed = false },
            onConfirm = { normalizedUrl ->
                viewModel.addFeed(normalizedUrl)
                showAddFeed = false
                feedUrl = ""
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullToRefresh(
                state = refreshState,
                isRefreshing = isPullRefreshing,
                onRefresh = viewModel::refresh,
            ),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "podcast_actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = {
                            searchSource = SearchSource.PODCAST
                            navController.navigate("search_input")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(painterResource(R.drawable.search), contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.search), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showAddFeed = true },
                        modifier = Modifier.weight(0.8f),
                    ) {
                        Icon(painterResource(R.drawable.add), contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.rss), maxLines = 1)
                    }
                    PodcastRegionSelector(
                        selectedCode = podcastRegion,
                        onSelected = { podcastRegion = it },
                        modifier = Modifier.weight(0.75f),
                    )
                }
            }

            if (continueListening.isNotEmpty()) {
                item(key = "continue_title") {
                    NavigationTitle(title = stringResource(R.string.continue_listening))
                }
                itemsIndexed(
                    items = continueListening.take(3),
                    key = { _, song -> "continue_${song.id}" },
                ) { index, song ->
                    PodcastEpisodeRow(
                        song = song,
                        isActive = currentMetadata?.id == song.id,
                        isPlaying = isPlaying,
                        fallbackThumbnailUrl = podcastArtworks[song.song.albumId],
                        onClick = {
                            if (currentMetadata?.id == song.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                val playedIds =
                                    continueListening
                                        .filter { isEpisodePlayed(it.song.playbackPosition, it.song.duration) }
                                        .mapTo(mutableSetOf()) { it.id }
                                val selection =
                                    buildPodcastPlaybackQueue(
                                        items = continueListening,
                                        startIndex = index,
                                        idSelector = Song::id,
                                        playedIds = playedIds,
                                        skipPlayed = skipPlayedPodcastEpisodes,
                                        keepTappedStartItem = true,
                                    )
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = null,
                                        items = selection.items.map(Song::toMediaItem),
                                        startIndex = selection.startIndex,
                                        position = episodeResumePositionMs(song.song.playbackPosition, song.song.duration),
                                    ),
                                )
                            }
                        },
                        onMenuClick = {
                            menuState.show {
                                SongMenu(originalSong = song, onDismiss = menuState::dismiss)
                            }
                        },
                    )
                }
            }

            item(key = "subscriptions_title") {
                NavigationTitle(title = stringResource(R.string.subscriptions))
            }
            if (subscriptions.isEmpty()) {
                item(key = "subscriptions_empty") {
                    PodcastEmptyLine(stringResource(R.string.no_podcast_subscriptions))
                }
            } else {
                item(key = "subscriptions") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(subscriptions, key = PodcastEntity::id) { podcast ->
                            PodcastLibraryCard(
                                podcast = podcast,
                                onClick = {
                                    navController.navigate(
                                        if (podcast.feedUrl != null) {
                                            "rss_podcast/${podcast.id}"
                                        } else {
                                            "online_podcast/${podcast.id}"
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (latestEpisodes.isNotEmpty()) {
                item(key = "latest_title") {
                    NavigationTitle(title = stringResource(R.string.latest_episodes))
                }
                itemsIndexed(
                    items = latestEpisodes.take(5),
                    key = { _, song -> "latest_${song.id}" },
                ) { index, song ->
                    PodcastEpisodeRow(
                        song = song,
                        isActive = currentMetadata?.id == song.id,
                        isPlaying = isPlaying,
                        fallbackThumbnailUrl = podcastArtworks[song.song.albumId],
                        onClick = {
                            if (currentMetadata?.id == song.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                val visibleLatest = latestEpisodes.take(5)
                                val playedIds =
                                    visibleLatest
                                        .filter { isEpisodePlayed(it.song.playbackPosition, it.song.duration) }
                                        .mapTo(mutableSetOf()) { it.id }
                                val selection =
                                    buildPodcastPlaybackQueue(
                                        items = visibleLatest,
                                        startIndex = index,
                                        idSelector = Song::id,
                                        playedIds = playedIds,
                                        skipPlayed = skipPlayedPodcastEpisodes,
                                        keepTappedStartItem = true,
                                    )
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = null,
                                        items = selection.items.map(Song::toMediaItem),
                                        startIndex = selection.startIndex,
                                        position = episodeResumePositionMs(song.song.playbackPosition, song.song.duration),
                                    ),
                                )
                            }
                        },
                        onMenuClick = {
                            menuState.show {
                                SongMenu(originalSong = song, onDismiss = menuState::dismiss)
                            }
                        },
                    )
                }
            }

            item(key = "discover_title") {
                NavigationTitle(title = stringResource(R.string.discover_podcasts))
            }
            item(key = "discover_grid") {
                if (isDiscoverLoading) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                    ) {
                        ContainedLoadingIndicator()
                    }
                } else {
                    LazyHorizontalGrid(
                        rows = GridCells.Fixed(2),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(408.dp),
                    ) {
                        items(discover, key = { it.appleId }) { item ->
                            PodcastDiscoverCard(
                                item = item,
                                onClick = { viewModel.openDiscoverItem(item) },
                                modifier = Modifier.width(124.dp),
                            )
                        }
                    }
                }
            }

            item(key = "categories_title") {
                NavigationTitle(
                    title = stringResource(R.string.podcast_categories),
                    onClick = { navController.navigate("podcast_categories/$podcastRegion") },
                )
            }
            item(key = "categories_grid") {
                LazyHorizontalGrid(
                    rows = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp),
                ) {
                    items(PodcastCategory.entries, key = PodcastCategory::slug) { category ->
                        MoodAndGenresButton(
                            title = stringResource(category.titleRes),
                            onClick = {
                                navController.navigate("podcast_category/${category.slug}/$podcastRegion")
                            },
                            modifier = Modifier
                                .width(180.dp)
                                .padding(horizontal = 6.dp),
                        )
                    }
                }
            }

            item(key = "podcast_bottom_spacing") {
                Spacer(Modifier.height(24.dp))
            }
        }

        if (isOpening) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)),
            ) {
                ContainedLoadingIndicator()
            }
        }

        Indicator(
            isRefreshing = isPullRefreshing,
            state = refreshState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = LocalPlayerAwareWindowInsets.current
                        .asPaddingValues()
                        .calculateTopPadding(),
                ),
        )
    }
}

@Composable
private fun PodcastEmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
    )
}

@Composable
private fun PodcastLibraryCard(
    podcast: PodcastEntity,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(124.dp)
            .clickable(onClick = onClick),
    ) {
        PodcastArtwork(url = podcast.thumbnailUrl, modifier = Modifier.size(124.dp))
        Text(
            text = podcast.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        podcast.author?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PodcastDiscoverCard(
    item: PodcastDiscoverItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        PodcastArtwork(
            url = item.artworkUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = item.author,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PodcastArtwork(
    url: String?,
    modifier: Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (url.isNullOrBlank()) {
            Icon(
                painter = painterResource(R.drawable.podcast),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp),
            )
        } else {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun PodcastEpisodeRow(
    song: Song,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    showPodcastName: Boolean = true,
    fallbackThumbnailUrl: String? = null,
) {
    val compactDate = remember(song.song.date) { formatPodcastEpisodeDate(song.song.date?.toLocalDate()) }
    val showName = song.song.albumName.orEmpty().takeIf { showPodcastName && it.isNotBlank() }
    val playbackState = resolveEpisodePlaybackState(song.song.playbackPosition, song.song.duration)
    val showRemainingInlineWithProgress =
        showPodcastName && playbackState is EpisodePlaybackState.InProgress && playbackState.durationMs > 0L
    SongListItem(
        song = song,
        fallbackThumbnailUrl = fallbackThumbnailUrl,
        showLikedIcon = false,
        showInLibraryIcon = false,
        showDownloadIcon = true,
        badges = {
            if (song.song.explicit) {
                ItemBadgeIcon.Explicit()
            }
            if (song.song.inLibrary != null) {
                ItemBadgeIcon.Favorite()
            }
            val download by LocalDownloadUtil.current.getDownload(song.id).collectAsStateWithLifecycle(initialValue = null)
            ItemBadgeIcon.Download(download?.state)
        },
        customSubtitleContent = {
            PodcastEpisodeSubtitleRow(
                state = playbackState,
                durationSeconds = song.song.duration,
                leadingMetadata = showName ?: compactDate.ifBlank { null },
                secondaryMetadata = if (showName != null) compactDate.ifBlank { null } else null,
                omitInProgressStatus = showRemainingInlineWithProgress,
            )
        },
        extraSubtitleContent =
            if (playbackState is EpisodePlaybackState.InProgress && playbackState.durationMs > 0L) {
                {
                    PodcastEpisodeProgressRow(
                        state = playbackState,
                        showRemainingTime = showRemainingInlineWithProgress,
                    )
                }
            } else {
                null
            },
        titleColor = podcastEpisodeTitleColor(playbackState, isActive),
        isActive = isActive,
        isPlaying = isPlaying,
        itemHeight = 80.dp,
        thumbnailSize = 64.dp,
        titleMaxLines = 2,
        trailingContent = {
            IconButton(onClick = onMenuClick) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = stringResource(R.string.more_options),
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    )
}

@Composable
internal fun AddRssFeedDialog(
    feedUrl: String,
    onFeedUrlChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val trimmed = feedUrl.trim()
    val normalized = remember(trimmed) {
        if (trimmed.isEmpty()) null else runCatching { normalizeFeedUrl(trimmed) }.getOrNull()
    }
    val isValid = normalized != null
    val showError = trimmed.isNotEmpty() && !isValid && (
        trimmed.contains(' ') || (
            trimmed.length >= 4 &&
                !"http://".startsWith(trimmed, ignoreCase = true) &&
                !"https://".startsWith(trimmed, ignoreCase = true) &&
                !trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            )
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 360.dp)
            .fillMaxWidth(),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 6.dp,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.podcast),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(R.string.add_podcast_feed),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.add_podcast_feed_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = feedUrl,
                    onValueChange = onFeedUrlChange,
                    label = { Text(stringResource(R.string.podcast_feed_url)) },
                    placeholder = {
                        Text(
                            text = "https://example.com/feed.xml",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.link),
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (feedUrl.isNotEmpty()) {
                            IconButton(onClick = { onFeedUrlChange("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.close),
                                    contentDescription = stringResource(R.string.clear),
                                )
                            }
                        }
                    },
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.podcast_feed_url_invalid)) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { normalized?.let(onConfirm) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = { normalized?.let(onConfirm) },
                shape = CircleShape,
            ) {
                Text(stringResource(R.string.add_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
