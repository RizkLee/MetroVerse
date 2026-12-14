/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalListenTogetherManager
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.AiProviderKey
import com.metrolist.music.constants.AiSystemPromptKey
import com.metrolist.music.constants.AlwaysUseAiTranslationKey
import com.metrolist.music.constants.DEFAULT_LYRICS_LINE_SPACING
import com.metrolist.music.constants.DEFAULT_LYRICS_TEXT_SIZE
import com.metrolist.music.constants.DeeplApiKey
import com.metrolist.music.constants.DeeplFormalityKey
import com.metrolist.music.constants.LYRICS_LINE_SPACING_RANGE
import com.metrolist.music.constants.LYRICS_TEXT_SIZE_RANGE
import com.metrolist.music.constants.LyricsAnimationStyle
import com.metrolist.music.constants.LyricsAnimationStyleKey
import com.metrolist.music.constants.LyricsClickKey
import com.metrolist.music.constants.LyricsLineSpacingKey
import com.metrolist.music.constants.LyricsProgressiveBlurKey
import com.metrolist.music.constants.LyricsRomanizeAsMainKey
import com.metrolist.music.constants.LyricsRomanizeCyrillicByLineKey
import com.metrolist.music.constants.LyricsRomanizeList
import com.metrolist.music.constants.LyricsScrollKey
import com.metrolist.music.constants.LyricsTextPositionKey
import com.metrolist.music.constants.LyricsTextSizeKey
import com.metrolist.music.constants.OpenRouterApiKey
import com.metrolist.music.constants.OpenRouterBaseUrlKey
import com.metrolist.music.constants.OpenRouterDefaultBaseUrl
import com.metrolist.music.constants.OpenRouterDefaultModel
import com.metrolist.music.constants.OpenRouterModelKey
import com.metrolist.music.constants.PlayerBackgroundStyle
import com.metrolist.music.constants.PlayerBackgroundStyleKey
import com.metrolist.music.constants.RespectAgentPositioningKey
import com.metrolist.music.constants.ShowIntervalIndicatorKey
import com.metrolist.music.constants.TranslateLanguageKey
import com.metrolist.music.constants.TranslateModeKey
import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.metrolist.music.lyrics.LyricsResyncHelper
import com.metrolist.music.lyrics.LyricsTranslationHelper
import com.metrolist.music.lyrics.LyricsUtils.findActiveLineIndices
import com.metrolist.music.lyrics.hasMatchingStoredLyricsTranslation
import com.metrolist.music.lyrics.isAutomaticTranslationNetworkAllowed
import com.metrolist.music.lyrics.shouldRequestAutomaticLyricsTranslation
import com.metrolist.music.lyrics.verifiedLyricsSongId
import com.metrolist.music.ui.component.lyrics.appendLyricsAttributionItem
import com.metrolist.music.ui.component.lyrics.computeProgressiveLyricsBlurDp
import com.metrolist.music.ui.component.lyrics.words.resolveWordTimedLineEndMs
import com.metrolist.music.ui.component.lyrics.zoomedLyricsTextSize
import com.metrolist.music.ui.screens.settings.LyricsPosition
import com.metrolist.music.ui.utils.defaultRomanizationLanguageSettings
import com.metrolist.music.ui.utils.fadingEdge
import com.metrolist.music.ui.utils.rememberEffectiveAppLanguageCode
import com.metrolist.music.utils.ComposeToImage
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.utils.rememberSecurePreference
import com.metrolist.music.viewmodels.LyricsViewModel
import com.metrolist.music.viewmodels.processedLyricsBelongToCurrentMedia
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

private const val LYRICS_ANCHOR_RATIO = 0.35f
private val LYRICS_ITEM_FALLBACK_HEIGHT_DP = 68.dp
private val LYRICS_ITEM_GAP_DP = 16.dp
private val LYRICS_FADE_TOP_DP = 130.dp
private val LYRICS_FADE_BOTTOM_DP = 160.dp
private val LYRICS_SCROLL_TOP_PADDING_DP = 100.dp
private val LYRICS_SCROLL_BOTTOM_PADDING_DP = 130.dp
private const val LYRICS_PREVIEW_TIME = 8000L
private const val LYRICS_TEXT_MEASURER_CACHE_SIZE = 384

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@SuppressLint("UnusedBoxWithConstraintsScope", "StringFormatInvalid")
@Composable
fun Lyrics(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    showLyrics: Boolean,
    lyricsViewModel: LyricsViewModel = hiltViewModel(),
    playbackPositionProvider: (() -> Long)? = null,
    isCasting: Boolean = false,
    onSeekRequested: (Long) -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val appLanguageCode = rememberEffectiveAppLanguageCode()
    val defaultRomanizationList = remember(appLanguageCode) { defaultRomanizationLanguageSettings(appLanguageCode) }
    val listenTogetherManager = LocalListenTogetherManager.current
    val isGuest = listenTogetherManager?.isInRoom == true && !listenTogetherManager.isHost

    val lyricsTextPosition by rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.CENTER)
    val changeLyrics by rememberPreference(LyricsClickKey, true)
    val autoScrollDefault by rememberPreference(LyricsScrollKey, true)
    val romanizeLyricsList = rememberPreference(LyricsRomanizeList, "")
    val romanizeAsMain by rememberPreference(LyricsRomanizeAsMainKey, false)
    val romanizeCyrillicByLine by rememberPreference(LyricsRomanizeCyrillicByLineKey, false)
    val respectAgentPositioning by rememberPreference(RespectAgentPositioningKey, true)
    val showIntervalIndicator by rememberPreference(ShowIntervalIndicatorKey, true)

    val rawAnimationStyle by rememberPreference(
        LyricsAnimationStyleKey,
        LyricsAnimationStyle.APPLE.name,
    )
    val animationStyle = remember(rawAnimationStyle) {
        LyricsAnimationStyle.fromStoredValue(rawAnimationStyle)
    }
    val (storedTextSize, onLyricsTextSizeChange) = rememberPreference(
        LyricsTextSizeKey,
        DEFAULT_LYRICS_TEXT_SIZE,
    )
    val lyricsTextSize = storedTextSize.coerceIn(LYRICS_TEXT_SIZE_RANGE)
    val storedLineSpacing by rememberPreference(
        LyricsLineSpacingKey,
        DEFAULT_LYRICS_LINE_SPACING,
    )
    val lyricsLineSpacing = storedLineSpacing.coerceIn(LYRICS_LINE_SPACING_RANGE)
    val lyricsProgressiveBlur by rememberPreference(LyricsProgressiveBlurKey, false)

    // AI Translation Preferences
    val openRouterApiKey by rememberSecurePreference(OpenRouterApiKey, "")
    val deeplApiKey by rememberSecurePreference(DeeplApiKey, "")
    val aiProvider by rememberPreference(AiProviderKey, "OpenRouter")
    val openRouterBaseUrl by rememberPreference(OpenRouterBaseUrlKey, OpenRouterDefaultBaseUrl)
    val openRouterModel by rememberPreference(OpenRouterModelKey, OpenRouterDefaultModel)
    val translateLanguage by rememberPreference(TranslateLanguageKey, appLanguageCode)
    val translateMode by rememberPreference(TranslateModeKey, "Literal")
    val deeplFormality by rememberPreference(DeeplFormalityKey, "default")
    val aiSystemPrompt by rememberPreference(AiSystemPromptKey, "")
    val alwaysUseAiTranslation by rememberPreference(AlwaysUseAiTranslationKey, false)

    val scope = rememberCoroutineScope()
    val sharedTextMeasurer = rememberTextMeasurer(cacheSize = LYRICS_TEXT_MEASURER_CACHE_SIZE)

    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val isNetworkConnected by playerConnection.service.isNetworkConnected.collectAsStateWithLifecycle()
    val translationStatus by LyricsTranslationHelper.status.collectAsStateWithLifecycle()
    val currentLyricsEntity by playerConnection.currentLyrics.collectAsStateWithLifecycle(initialValue = null)
    var lastValidLyricsEntity by remember { mutableStateOf<LyricsEntity?>(null) }

    val mediaId = mediaMetadata?.id
    LaunchedEffect(currentLyricsEntity, mediaId) {
        if (currentLyricsEntity != null && (mediaId == null || currentLyricsEntity?.id == mediaId)) {
            lastValidLyricsEntity = currentLyricsEntity
        } else if (lastValidLyricsEntity != null && lastValidLyricsEntity?.id != mediaId) {
            lastValidLyricsEntity = null
        }
    }

    val lyricsEntity =
        remember(currentLyricsEntity, lastValidLyricsEntity, mediaId, translationStatus) {
            resolveScopedLyricsEntity(
                currentLyricsEntity = currentLyricsEntity,
                lastValidLyricsEntity = lastValidLyricsEntity,
                mediaId = mediaId,
                translationStatus = translationStatus,
            )
        }
    val currentSong by playerConnection.currentSong.collectAsStateWithLifecycle(initialValue = null)
    val lyrics = remember(lyricsEntity) { lyricsEntity?.lyrics?.trim() }

    val songwritersState by lyricsViewModel.songwriters.collectAsStateWithLifecycle()
    LaunchedEffect(
        mediaMetadata?.id,
        mediaMetadata?.title,
        mediaMetadata?.artists,
        lyricsEntity?.lyrics,
        showLyrics,
    ) {
        if (showLyrics) {
            lyricsViewModel.loadSongwriters(mediaMetadata)
        }
    }
    val currentSongwriters = remember(songwritersState, mediaMetadata?.id) {
        if (songwritersState.first == mediaMetadata?.id) songwritersState.second else emptyList()
    }

    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.BLUR,
    )

    val enabledLanguages = remember(romanizeLyricsList.value, defaultRomanizationList) {
        if (romanizeLyricsList.value.isEmpty()) {
            defaultRomanizationList
        } else {
            romanizeLyricsList.value.split(",").mapNotNull { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) Pair(parts[0], parts[1].toBoolean()) else null
            }
        }.filter { it.second }.map { it.first }
    }

    val processedLyricsState by lyricsViewModel.processedLyricsState.collectAsStateWithLifecycle()
    val processedLyricsMatchesCurrent =
        processedLyricsBelongToCurrentMedia(
            processedSourceLyrics = processedLyricsState.sourceLyrics,
            currentLyrics = lyrics,
            lyricsEntityId = lyricsEntity?.id,
            mediaId = mediaMetadata?.id,
        )
    val lines = if (processedLyricsMatchesCurrent) processedLyricsState.lines else emptyList()
    val mergedLyricsList =
        if (processedLyricsMatchesCurrent) processedLyricsState.mergedLyricsList else emptyList()

    val displayItems =
        remember(mergedLyricsList, lyricsEntity?.provider, currentSongwriters, lyricsEntity == null) {
            if (lyricsEntity == null) {
                emptyList()
            } else {
                appendLyricsAttributionItem(mergedLyricsList, lyricsEntity.provider, currentSongwriters)
            }
        }

    LaunchedEffect(lyrics, enabledLanguages, romanizeCyrillicByLine, showIntervalIndicator) {
        lyricsViewModel.processLyrics(lyrics, enabledLanguages, romanizeCyrillicByLine, showIntervalIndicator)
    }

    val rawStage =
        remember(
            mediaId,
            lyricsEntity,
            lyrics,
            processedLyricsMatchesCurrent,
            lines,
            mergedLyricsList,
            displayItems,
        ) {
            resolveRawLyricsStage(
                mediaId = mediaId,
                lyricsEntity = lyricsEntity,
                lyrics = lyrics,
                processedLyricsMatchesCurrent = processedLyricsMatchesCurrent,
                lines = lines,
                mergedLyricsList = mergedLyricsList,
                displayItems = displayItems,
            )
        }
    var displayedStage by remember { mutableStateOf(rawStage) }
    LaunchedEffect(rawStage) {
        val isSameReadyContent =
            displayedStage.stage == LyricsStageKind.READY &&
                rawStage.stage == LyricsStageKind.READY &&
                displayedStage.songId == rawStage.songId &&
                displayedStage.lyricsHash == rawStage.lyricsHash
        if (isSameReadyContent) {
            displayedStage = rawStage
        } else if (shouldDebounceLyricsLoadingTransition(displayedStage, rawStage)) {
            delay(LYRICS_LOADING_DEBOUNCE_MS)
            displayedStage = rawStage
        } else {
            displayedStage = rawStage
        }
    }
    val isAwaitingNextSong =
        mediaId != null &&
            displayedStage.songId != null &&
            mediaId != displayedStage.songId &&
            rawStage.stage == LyricsStageKind.LOADING
    val activeReadyKey = if (rawStage.stage == LyricsStageKind.READY) rawStage.transitionKey() else null

    DisposableEffect(Unit) {
        LyricsTranslationHelper.setCompositionActive(true)
        onDispose {
            LyricsTranslationHelper.setCompositionActive(false)
            LyricsTranslationHelper.cancelTranslation()
        }
    }

    LaunchedEffect(lines, lyricsEntity, translateLanguage, translateMode) {
        if (lines.isNotEmpty() && lyricsEntity != null) {
            LyricsTranslationHelper.loadTranslationsFromDatabase(
                lyrics = lines,
                lyricsEntity = lyricsEntity,
                targetLanguage = translateLanguage,
                mode = translateMode,
            )
        }
    }

    LaunchedEffect(
        alwaysUseAiTranslation,
        showLyrics,
        lines,
        lyricsEntity,
        aiProvider,
        openRouterApiKey,
        deeplApiKey,
        openRouterBaseUrl,
        openRouterModel,
        translateLanguage,
        translateMode,
        deeplFormality,
        aiSystemPrompt,
        mediaMetadata?.id,
        isNetworkConnected,
    ) {
        val mediaSongId = mediaMetadata?.id.orEmpty()
        LyricsTranslationHelper.updateCurrentLyricsSong(mediaSongId)
        if (!showLyrics || !alwaysUseAiTranslation) {
            LyricsTranslationHelper.cancelAutomaticTranslation()
            return@LaunchedEffect
        }
        LyricsTranslationHelper.cancelAutomaticTranslationForOtherSong(mediaSongId)

        val effectiveApiKey = if (aiProvider == "DeepL") deeplApiKey else openRouterApiKey
        val songId = verifiedLyricsSongId(mediaSongId, lyricsEntity?.id).orEmpty()
        val requiredLineCount = lines.count { it.text.isNotBlank() }
        val hasMatchingStoredTranslation =
            hasMatchingStoredLyricsTranslation(
                lyricsEntity = lyricsEntity,
                targetLanguage = translateLanguage,
                mode = translateMode,
                requiredLineCount = requiredLineCount,
            )
        if (
            shouldRequestAutomaticLyricsTranslation(
                alwaysUseAiTranslation = alwaysUseAiTranslation,
                showLyrics = showLyrics,
                hasLyrics = requiredLineCount > 0,
                hasApiKey = effectiveApiKey.isNotBlank(),
                hasVerifiedSongId = songId.isNotBlank(),
                hasMatchingStoredTranslation = hasMatchingStoredTranslation,
                translationInProgress = LyricsTranslationHelper.isTranslationInProgress(),
                automaticTranslationSuppressed =
                    LyricsTranslationHelper.isAutomaticTranslationSuppressed(songId),
                isNetworkAllowed =
                    isAutomaticTranslationNetworkAllowed(
                        isOnline = isNetworkConnected,
                        provider = aiProvider,
                        baseUrl = openRouterBaseUrl,
                    ),
            )
        ) {
            LyricsTranslationHelper.translateLyrics(
                lyrics = lines,
                targetLanguage = translateLanguage,
                apiKey = openRouterApiKey,
                baseUrl = openRouterBaseUrl,
                model = openRouterModel,
                mode = translateMode,
                scope = scope,
                context = context,
                provider = aiProvider,
                deeplApiKey = deeplApiKey,
                deeplFormality = deeplFormality,
                useStreaming = true,
                songId = songId,
                database = database,
                systemPrompt = aiSystemPrompt,
                automaticRequest = true,
            )
        }
    }

    LaunchedEffect(
        showLyrics,
        lines,
        aiProvider,
        openRouterApiKey,
        deeplApiKey,
        openRouterBaseUrl,
        openRouterModel,
        translateLanguage,
        translateMode,
        deeplFormality,
        aiSystemPrompt,
        currentSong,
        database,
    ) {
        LyricsTranslationHelper.manualTrigger.collectLatest {
            val effectiveApiKey = if (aiProvider == "DeepL") deeplApiKey else openRouterApiKey
            if (showLyrics && lines.isNotEmpty() && effectiveApiKey.isNotBlank()) {
                LyricsTranslationHelper.translateLyrics(
                    lyrics = lines,
                    targetLanguage = translateLanguage,
                    apiKey = openRouterApiKey,
                    baseUrl = openRouterBaseUrl,
                    model = openRouterModel,
                    mode = translateMode,
                    scope = scope,
                    context = context,
                    provider = aiProvider,
                    deeplApiKey = deeplApiKey,
                    deeplFormality = deeplFormality,
                    useStreaming = true,
                    songId = currentSong?.id ?: "",
                    database = database,
                    systemPrompt = aiSystemPrompt,
                )
            } else if (effectiveApiKey.isBlank()) {
                Toast.makeText(context, context.getString(R.string.ai_api_key_required), Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(lines) {
        LyricsTranslationHelper.clearTranslationsTrigger.collectLatest {
            lines.forEach { it.translatedTextFlow.value = null }
        }
    }

    val expressiveAccent = when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.primary
        PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT -> Color.White
    }

    var showProgressDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showColorPickerDialog by remember { mutableStateOf(false) }
    var shareDialogData by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var isSelectionModeActive by rememberSaveable { mutableStateOf(false) }
    val selectedIndices = remember { mutableStateListOf<Int>() }
    var showMaxSelectionToast by remember { mutableStateOf(false) }
    var isAutoScrollEnabled by rememberSaveable { mutableStateOf(autoScrollDefault) }
    var resyncRequestToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(autoScrollDefault) {
        isAutoScrollEnabled = autoScrollDefault
    }
    LaunchedEffect(mediaId) {
        isSelectionModeActive = false
        selectedIndices.clear()
        isAutoScrollEnabled = autoScrollDefault
    }

    BackHandler(enabled = isSelectionModeActive) {
        isSelectionModeActive = false
        selectedIndices.clear()
    }

    val maxSelectionLimit = 5
    LaunchedEffect(showMaxSelectionToast) {
        if (showMaxSelectionToast) {
            Toast.makeText(context, context.getString(R.string.max_selection_limit, maxSelectionLimit), Toast.LENGTH_SHORT).show()
            showMaxSelectionToast = false
        }
    }

    val latestShowLyrics by rememberUpdatedState(showLyrics)
    LaunchedEffect(Unit) {
        LyricsResyncHelper.resyncTrigger.collect {
            if (latestShowLyrics) {
                resyncRequestToken++
            }
        }
    }

    DisposableEffect(showLyrics) {
        val activity = context as? Activity
        if (showLyrics) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val latestTextSize by rememberUpdatedState(lyricsTextSize)
    val scopedCurrentSong = remember(currentSong, mediaId) { currentSong?.takeIf { it.id == mediaId } }
    val lyricsOffsetMs = (scopedCurrentSong?.song?.lyricsOffset ?: 0).toLong()
    val stageExitDriftPx = with(density) { 10.dp.roundToPx() }

    BoxWithConstraints(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier.fillMaxSize().padding(bottom = 12.dp),
    ) {
        val maxHeightPx = constraints.maxHeight.toFloat()

        LyricsTranslationHeader(
            status = translationStatus,
            modifier = Modifier.zIndex(1f).padding(top = 56.dp),
        )

        AnimatedContent(
            targetState = displayedStage,
            contentKey = { it.transitionKey() },
            transitionSpec = {
                val enter =
                    when (targetState.stage) {
                        LyricsStageKind.READY -> EnterTransition.None
                        LyricsStageKind.LOADING, LyricsStageKind.NOT_FOUND ->
                            fadeIn(tween(durationMillis = 240, delayMillis = 60, easing = LinearOutSlowInEasing))
                    }
                val exit =
                    when (initialState.stage) {
                        LyricsStageKind.READY ->
                            fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing)) +
                                slideOutVertically(tween(durationMillis = 220, easing = FastOutSlowInEasing)) { -stageExitDriftPx }
                        LyricsStageKind.LOADING, LyricsStageKind.NOT_FOUND ->
                            fadeOut(tween(durationMillis = 180, easing = LinearOutSlowInEasing))
                    }
                enter togetherWith exit
            },
            modifier = Modifier.fillMaxSize(),
            label = "LyricsSongTransition",
        ) { stage ->
            when (stage.stage) {
                LyricsStageKind.NOT_FOUND -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.alpha(0.5f),
                        )
                    }
                }

                LyricsStageKind.LOADING -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ContainedLoadingIndicator()
                    }
                }

                LyricsStageKind.READY -> {
                    val isActiveStage = activeReadyKey == stage.transitionKey()
                    LyricsReadyStageContent(
                        stage = stage,
                        isActiveStage = isActiveStage,
                        isAwaitingNextSong = isAwaitingNextSong,
                        showLyrics = showLyrics,
                        maxHeightPx = maxHeightPx,
                        lyricsOffsetMs = lyricsOffsetMs,
                        playbackPositionProvider = playbackPositionProvider,
                        sliderPositionProvider = sliderPositionProvider,
                        playerConnection = playerConnection,
                        isPlaying = isPlaying,
                        isCasting = isCasting,
                        animationStyle = animationStyle,
                        lyricsTextSize = lyricsTextSize,
                        lyricsLineSpacing = lyricsLineSpacing,
                        lyricsProgressiveBlur = lyricsProgressiveBlur,
                        expressiveAccent = expressiveAccent,
                        sharedTextMeasurer = sharedTextMeasurer,
                        lyricsTextPosition = lyricsTextPosition,
                        respectAgentPositioning = respectAgentPositioning,
                        romanizeAsMain = romanizeAsMain,
                        enabledLanguages = enabledLanguages,
                        romanizeLyrics = scopedCurrentSong?.romanizeLyrics == true,
                        changeLyrics = changeLyrics,
                        isGuest = isGuest,
                        isAutoScrollEnabled = isAutoScrollEnabled,
                        isSelectionModeActive = isSelectionModeActive,
                        selectedIndices = selectedIndices,
                        maxSelectionLimit = maxSelectionLimit,
                        resyncRequestToken = resyncRequestToken,
                        latestTextSizeProvider = { latestTextSize },
                        onLyricsTextSizeChange = onLyricsTextSizeChange,
                        onAutoScrollChange = { enabled -> if (isActiveStage) isAutoScrollEnabled = enabled },
                        onSelectionModeChange = { active -> if (isActiveStage) isSelectionModeActive = active },
                        onShowMaxSelectionToast = { showMaxSelectionToast = true },
                        onSeekRequested = onSeekRequested,
                    )
                }
            }
        }

        LyricsActionOverlay(
            modifier = Modifier.align(Alignment.BottomCenter),
            isAutoScrollEnabled = isAutoScrollEnabled,
            isSynced = displayedStage.stage == LyricsStageKind.READY && displayedStage.isSynced,
            isSelectionModeActive = isSelectionModeActive,
            anySelected = selectedIndices.isNotEmpty(),
            onSyncClick = { resyncRequestToken++ },
            onCancelSelection = {
                isSelectionModeActive = false
                selectedIndices.clear()
            },
            onShareSelection = {
                val activeLines = displayedStage.lines
                val text = selectedIndices.sorted().mapNotNull { activeLines.getOrNull(it)?.text }.joinToString("\n")
                if (text.isNotBlank()) {
                    shareDialogData = Triple(text, mediaMetadata?.title ?: "", mediaMetadata?.artists?.joinToString { it.name } ?: "")
                    showShareDialog = true
                }
                isSelectionModeActive = false
                selectedIndices.clear()
            },
        )
    }

    if (showProgressDialog) {
        BasicAlertDialog(onDismissRequest = {}) {
            Card(shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Box(Modifier.padding(32.dp)) { Text(stringResource(R.string.generating_image) + "\n" + stringResource(R.string.please_wait)) }
            }
        }
    }

    if (showShareDialog && shareDialogData != null) {
        val (txt, title, arts) = shareDialogData!!
        LyricsShareDialog(
            txt = txt,
            title = title,
            arts = arts,
            songId = mediaMetadata?.id ?: "",
            onDismiss = { showShareDialog = false },
            onShareAsImage = {
                showShareDialog = false
                showColorPickerDialog = true
            },
        )
    }

    if (showColorPickerDialog && shareDialogData != null) {
        val (txt, title, arts) = shareDialogData!!
        LyricsColorPickerDialog(
            txt = txt,
            title = title,
            arts = arts,
            thumbnailUrl = mediaMetadata?.thumbnailUrl,
            lyricsTextPosition = lyricsTextPosition,
            onDismiss = { showColorPickerDialog = false },
            onShare = { bgColor, textColor, secTextColor, style ->
                showColorPickerDialog = false
                showProgressDialog = true
                scope.launch {
                    try {
                        val image = ComposeToImage.createLyricsImage(
                            context,
                            mediaMetadata?.thumbnailUrl,
                            title,
                            arts,
                            txt,
                            (configuration.screenWidthDp * density.density).toInt(),
                            (configuration.screenHeightDp * density.density).toInt(),
                            bgColor.toArgb(),
                            when (style) {
                                LyricsBackgroundStyle.SOLID -> LyricsBackgroundStyle.SOLID
                                LyricsBackgroundStyle.BLUR -> LyricsBackgroundStyle.BLUR
                                LyricsBackgroundStyle.GRADIENT -> LyricsBackgroundStyle.GRADIENT
                            },
                            textColor.toArgb(),
                            secTextColor.toArgb(),
                            when (lyricsTextPosition) {
                                LyricsPosition.LEFT -> Layout.Alignment.ALIGN_NORMAL
                                LyricsPosition.CENTER -> Layout.Alignment.ALIGN_CENTER
                                else -> Layout.Alignment.ALIGN_OPPOSITE
                            },
                        )
                        val uri = ComposeToImage.saveBitmapAsFile(context, image, "lyrics_${System.currentTimeMillis()}")
                        context.startActivity(
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                                context.getString(R.string.share_lyrics),
                            ),
                        )
                    } catch (e: Exception) {
                        Toast.makeText(context, context.getString(R.string.failed_to_create_image, e.message), Toast.LENGTH_SHORT).show()
                    } finally {
                        showProgressDialog = false
                    }
                }
            },
        )
    }
}

@Composable
private fun LyricsReadyStageContent(
    stage: LyricsStageSnapshot,
    isActiveStage: Boolean,
    isAwaitingNextSong: Boolean,
    showLyrics: Boolean,
    maxHeightPx: Float,
    lyricsOffsetMs: Long,
    playbackPositionProvider: (() -> Long)?,
    sliderPositionProvider: () -> Long?,
    playerConnection: com.metrolist.music.playback.PlayerConnection,
    isPlaying: Boolean,
    isCasting: Boolean,
    animationStyle: LyricsAnimationStyle,
    lyricsTextSize: Float,
    lyricsLineSpacing: Float,
    lyricsProgressiveBlur: Boolean,
    expressiveAccent: Color,
    sharedTextMeasurer: androidx.compose.ui.text.TextMeasurer,
    lyricsTextPosition: LyricsPosition,
    respectAgentPositioning: Boolean,
    romanizeAsMain: Boolean,
    enabledLanguages: List<String>,
    romanizeLyrics: Boolean,
    changeLyrics: Boolean,
    isGuest: Boolean,
    isAutoScrollEnabled: Boolean,
    isSelectionModeActive: Boolean,
    selectedIndices: MutableList<Int>,
    maxSelectionLimit: Int,
    resyncRequestToken: Int,
    latestTextSizeProvider: () -> Float,
    onLyricsTextSizeChange: (Float) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit,
    onShowMaxSelectionToast: () -> Unit,
    onSeekRequested: (Long) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val lines = stage.lines
    val displayItems = stage.displayItems
    val isSynced = stage.isSynced
    val hasWordTimings = stage.hasWordTimings
    val lineEndTimesByIndex = remember(lines) {
        LongArray(lines.size) { i ->
            val entry = lines[i]
            val wordEnd = entry.words?.lastOrNull()?.let { (it.endTime * 1000).toLong() }
            val nextStart = lines.drop(i + 1).firstOrNull { !it.isBackground && it.text.isNotBlank() }?.time
            resolveWordTimedLineEndMs(wordEndMs = wordEnd, nextMainStartMs = nextStart)
        }
    }

    val initialPositionMs = remember(stage.songId, stage.lyricsHash) {
        val currentMediaMatches = playerConnection.player.currentMediaItem?.mediaId == stage.songId
        if (currentMediaMatches) {
            (playbackPositionProvider?.invoke() ?: playerConnection.player.currentPosition).coerceAtLeast(0L)
        } else {
            0L
        }
    }
    val initialEffectivePosMs = initialPositionMs + lyricsOffsetMs
    val initialAnchor = remember(stage.songId, stage.lyricsHash) {
        if (lines.isEmpty()) 0 else findLyricsScrollAnchor(lines, initialEffectivePosMs).coerceAtLeast(0)
    }

    var activeLineIndices by remember { mutableStateOf(resolveDisplayedActiveLineIndices(lines, initialEffectivePosMs)) }
    var scrollTargetIndex by remember { mutableIntStateOf(if (lines.isEmpty()) -1 else initialAnchor) }
    var previousScrollActiveIndices by remember { mutableStateOf(emptySet<Int>()) }
    var currentPositionState by remember { mutableLongStateOf(initialPositionMs) }
    val smoothEffectivePositionState = remember { mutableLongStateOf(initialEffectivePosMs) }
    val stablePositionProvider = remember { { smoothEffectivePositionState.longValue } }
    var deferredCurrentLineIndex by remember { mutableIntStateOf(initialAnchor) }
    var lastPreviewTime by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var isDraggingOrFlinging by remember { mutableStateOf(false) }
    var pendingSeek by remember { mutableStateOf<LyricsSeekTarget?>(null) }
    var seekTriggerToken by remember { mutableIntStateOf(0) }
    var lastMainMaxSeen by remember { mutableIntStateOf(initialAnchor) }

    val latestPlaybackPositionProvider by rememberUpdatedState(playbackPositionProvider)
    val latestSliderPositionProvider by rememberUpdatedState(sliderPositionProvider)
    val latestIsCasting by rememberUpdatedState(isCasting)
    val latestAnimationStyle by rememberUpdatedState(animationStyle)
    val latestLyricsOffsetMs by rememberUpdatedState(lyricsOffsetMs)
    val latestTextSize by rememberUpdatedState(latestTextSizeProvider())
    val latestDisplayItems by rememberUpdatedState(displayItems)

    LaunchedEffect(isActiveStage, showLyrics, lines) {
        if (!isActiveStage || !showLyrics || lines.isEmpty()) {
            return@LaunchedEffect
        }

        val initialRawPos = (latestPlaybackPositionProvider?.invoke() ?: playerConnection.player.currentPosition).coerceAtLeast(0L)
        var clockState = LyricsPlaybackClockState(lastRawPlayerPosMs = initialRawPos, lastSampleWallMs = System.currentTimeMillis())
        var lastSeenSeekToken = seekTriggerToken
        val mainLineIndices = lines.indices.filter { !lines[it].isBackground }.toSet()

        while (isActive) {
            withFrameNanos { _ -> }
            val now = System.currentTimeMillis()
            val sliderPosition = latestSliderPositionProvider()
            val previousPlayerPos = clockState.lastRawPlayerPosMs
            val playerPos = (latestPlaybackPositionProvider?.invoke() ?: playerConnection.player.currentPosition).coerceAtLeast(0L)
            val currentSeekToken = seekTriggerToken
            val seekTriggered = currentSeekToken != lastSeenSeekToken
            lastSeenSeekToken = currentSeekToken
            val castHandler = if (latestIsCasting) playerConnection.service.castConnectionHandler else null
            val speed = if (latestIsCasting) 1f else playerConnection.player.playbackParameters.speed.coerceAtLeast(0.1f)
            val isActivelyPlaying =
                if (latestIsCasting) {
                    castHandler?.castIsPlaying?.value == true
                } else {
                    playerConnection.player.isPlaying
                }
            val isBuffering =
                if (latestIsCasting) {
                    castHandler?.castIsBuffering?.value == true
                } else {
                    playerConnection.player.playbackState == Player.STATE_BUFFERING
                }
            val currentPendingSeek = pendingSeek
            val sampled = sampleLyricsObservedPosition(
                state = clockState,
                rawPlayerPosMs = playerPos,
                sliderPositionMs = sliderPosition,
                nowMs = now,
                playbackSpeed = speed,
                isActivelyPlaying = isActivelyPlaying,
                isBuffering = isBuffering,
                isCasting = latestIsCasting,
                hasPendingSeek = currentPendingSeek != null,
                seekTriggered = seekTriggered,
            )
            clockState = sampled.clockState
            val observedPosition = sampled.observedPositionMs

            val offset = latestLyricsOffsetMs
            val observedIndex = if (currentPendingSeek != null) {
                val activeAtObserved = findActiveLineIndices(lines, observedPosition + offset)
                if (
                    isLyricsSeekConfirmed(
                        observedPositionMs = observedPosition,
                        target = currentPendingSeek,
                        isBuffering = isBuffering,
                        activeIndicesAtObserved = activeAtObserved,
                    )
                ) {
                    currentPendingSeek.index
                } else {
                    -1
                }
            } else {
                -1
            }
            val playback = resolveLyricsPlaybackPosition(
                observedPositionMs = observedPosition,
                previewPositionMs = sliderPosition,
                observedIndex = observedIndex,
                requestedSeek = currentPendingSeek,
                nowMs = SystemClock.uptimeMillis(),
            )
            val waitingForSeek = playback.pendingSeek
            pendingSeek = waitingForSeek
            isSeeking = playback.isSeeking
            val position = playback.positionMs
            currentPositionState = position

            val effectivePosition = position + offset
            smoothEffectivePositionState.longValue = effectivePosition

            val scrollLookAheadMs =
                computeLyricsScrollLookAheadMs(
                    lines = lines,
                    currentAnchorIndex = scrollTargetIndex,
                    hasWordTimings = hasWordTimings,
                    animationStyle = latestAnimationStyle,
                )
            val scrollActiveIndicesRaw = findActiveLineIndices(lines, effectivePosition + scrollLookAheadMs)

            val scrollActiveIndices = scrollActiveIndicesRaw.toMutableSet()
            for (i in scrollActiveIndicesRaw) {
                if (lines.getOrNull(i)?.isBackground == true) {
                    for (j in i - 1 downTo 0) {
                        if (lines.getOrNull(j)?.isBackground == false) {
                            scrollActiveIndices.add(j)
                            break
                        }
                    }
                }
            }

            val newActiveIndices = resolveDisplayedActiveLineIndices(lines, effectivePosition)
            val resetAnchor = isSeeking || playerPos < previousPlayerPos
            val scrollState = resolveLyricsScrollTarget(
                state = LyricsScrollTargetState(scrollTargetIndex, lastMainMaxSeen, previousScrollActiveIndices),
                activeIndices = scrollActiveIndices,
                mainLineIndices = mainLineIndices,
                previousPlaybackPositionMs = previousPlayerPos,
                playbackPositionMs = playerPos,
                isSeeking = isSeeking,
                pendingSeekIndex = waitingForSeek?.index,
                advanceDuringGap = !hasWordTimings || scrollActiveIndices.isNotEmpty() || latestDisplayItems.any { item ->
                    item is LyricsListItem.Indicator &&
                        effectivePosition >= item.gapStartMs && effectivePosition <= item.gapEndMs - 650L
                },
                fallbackAnchorIndex = if (resetAnchor && scrollActiveIndices.isEmpty()) {
                    findLyricsScrollAnchor(lines, effectivePosition)
                } else {
                    -1
                },
            )
            scrollTargetIndex = scrollState.index
            lastMainMaxSeen = scrollState.lastMainIndex
            previousScrollActiveIndices = scrollState.previousActiveIndices
            activeLineIndices = newActiveIndices
        }
    }

    LaunchedEffect(isSeeking, lastPreviewTime) {
        if (isSeeking) {
            lastPreviewTime = 0L
        } else if (lastPreviewTime != 0L) {
            delay(LYRICS_PREVIEW_TIME)
            lastPreviewTime = 0L
        }
    }

    LaunchedEffect(scrollTargetIndex, isAutoScrollEnabled, isActiveStage) {
        if (isActiveStage && scrollTargetIndex != -1 && isAutoScrollEnabled) {
            deferredCurrentLineIndex = scrollTargetIndex
        }
    }

    var userManualOffset by remember { mutableFloatStateOf(0f) }
    var directScrollRequest by remember { mutableIntStateOf(0) }
    var isDirectScroll by remember { mutableStateOf(false) }

    var flingJob by remember { mutableStateOf<Job?>(null) }
    val velocityTracker = remember { VelocityTracker() }
    val decayAnimSpec = remember { exponentialDecay<Float>(frictionMultiplier = 1.8f) }
    val itemHeights = remember(stage.lyricsHash, stage.mergedLyricsList, animationStyle, lyricsTextSize, lyricsLineSpacing) {
        mutableStateMapOf<Int, Int>()
    }
    var isInitialLayout by remember(stage.lyricsHash, stage.mergedLyricsList, animationStyle, lyricsTextSize, lyricsLineSpacing) {
        mutableStateOf(true)
    }
    var hasRevealedStage by remember { mutableStateOf(false) }

    val anchorY = maxHeightPx * LYRICS_ANCHOR_RATIO
    val lineHeightPx = with(density) { LYRICS_ITEM_FALLBACK_HEIGHT_DP.toPx() }
    val indicatorHeightPx = with(density) { 72.dp.toPx() }
    val constraintLineHeightPx = with(density) { 120.dp.toPx() }

    val activeListIndex by remember(displayItems, deferredCurrentLineIndex) {
        derivedStateOf {
            resolveLyricsListAnchorIndex(displayItems, deferredCurrentLineIndex)
        }
    }

    val activeListIndexTracker = remember { intArrayOf(activeListIndex, activeListIndex) }
    if (activeListIndexTracker[1] != activeListIndex) {
        activeListIndexTracker[0] = activeListIndexTracker[1]
        activeListIndexTracker[1] = activeListIndex
    }
    val previousActiveListIndex = activeListIndexTracker[0]

    val visibleLinePositions = remember(displayItems) {
        buildMap {
            var pos = 0
            displayItems.forEach { item ->
                if (item is LyricsListItem.Line) put(item.index, pos++)
            }
        }
    }

    val resolveItemHeight: (Int) -> Float = remember(itemHeights.toMap(), displayItems) {
        val measuredAverage = if (itemHeights.isEmpty()) {
            null
        } else {
            itemHeights.values.average().toFloat().coerceAtLeast(lineHeightPx)
        }
        { index: Int ->
            itemHeights[index]?.toFloat()
                ?: measuredAverage
                ?: if (displayItems.getOrNull(index) is LyricsListItem.Indicator) {
                    indicatorHeightPx
                } else {
                    constraintLineHeightPx
                }
        }
    }

    val positions = remember(itemHeights.toMap(), activeListIndex, displayItems, density) {
        val gapPx = with(density) { LYRICS_ITEM_GAP_DP.toPx() }
        computeLyricsItemPositions(
            itemHeights = displayItems.indices.map(resolveItemHeight),
            gapsBeforeItems = displayItems.map { item ->
                if ((item as? LyricsListItem.Line)?.entry?.isBackground == true || item is LyricsListItem.Indicator) 0f else gapPx
            },
            anchorIndex = activeListIndex,
        )
    }

    val scrollLayout = remember(itemHeights.toMap(), positions, displayItems, activeListIndex, anchorY, maxHeightPx, density) {
        if (displayItems.isEmpty() || activeListIndex == -1) {
            LyricsScrollBounds(minOffset = 0f, maxOffset = 0f) to 0f
        } else {
            val totalAbove = -(positions[0] ?: 0f)
            val totalBelow = positions[displayItems.lastIndex] ?: 0f
            val lastHeight = resolveItemHeight(displayItems.size - 1)
            val topPad = with(density) { LYRICS_SCROLL_TOP_PADDING_DP.toPx() }
            val bottomPad = with(density) { LYRICS_SCROLL_BOTTOM_PADDING_DP.toPx() }
            val bounds = computeLyricsScrollBounds(
                contentAbove = totalAbove,
                contentBelow = totalBelow,
                lastItemHeight = lastHeight,
                viewportHeight = maxHeightPx,
                anchorY = anchorY,
                topPadding = topPad,
                bottomPadding = bottomPad,
            )
            val rest = computeAutoRestOffset(
                contentAbove = totalAbove,
                contentBelow = totalBelow,
                lastItemHeight = lastHeight,
                viewportHeight = maxHeightPx,
                anchorY = anchorY,
                topPadding = topPad,
                bottomPadding = bottomPad,
            )
            bounds to rest
        }
    }
    val lyricsScrollBounds = scrollLayout.first
    val autoRestOffset = scrollLayout.second

    val manualScrollBounds = LyricsScrollBounds(
        lyricsScrollBounds.minOffset - autoRestOffset,
        lyricsScrollBounds.maxOffset - autoRestOffset,
    )
    val scrollClampMin = manualScrollBounds.clampMin
    val scrollClampMax = manualScrollBounds.clampMax
    val latestScrollBounds by rememberUpdatedState(manualScrollBounds)

    LaunchedEffect(scrollClampMin, scrollClampMax, isAutoScrollEnabled) {
        if (!isAutoScrollEnabled && (userManualOffset < scrollClampMin || userManualOffset > scrollClampMax)) {
            userManualOffset = userManualOffset.coerceIn(scrollClampMin, scrollClampMax)
        }
    }

    fun restOffsetForAnchor(listIndex: Int): Float {
        val shift = positions[listIndex] ?: 0f
        return computeAutoRestOffset(
            contentAbove = shift - (positions[0] ?: 0f),
            contentBelow = (positions[displayItems.lastIndex] ?: 0f) - shift,
            lastItemHeight = resolveItemHeight(displayItems.lastIndex),
            viewportHeight = maxHeightPx,
            anchorY = anchorY,
            topPadding = with(density) { LYRICS_SCROLL_TOP_PADDING_DP.toPx() },
            bottomPadding = with(density) { LYRICS_SCROLL_BOTTOM_PADDING_DP.toPx() },
        )
    }

    LaunchedEffect(isAutoScrollEnabled, lines, directScrollRequest, isActiveStage) {
        if (isActiveStage && isAutoScrollEnabled) {
            val start = userManualOffset
            val target = 0f
            if (abs(start - target) < 1f) {
                userManualOffset = target
                withFrameNanos { }
                isDirectScroll = false
                return@LaunchedEffect
            }
            val anim = Animatable(start)
            var lastValue = start
            val spec =
                if (animationStyle == LyricsAnimationStyle.APPLE) {
                    spring<Float>(dampingRatio = 0.92f, stiffness = 200f, visibilityThreshold = 0.5f)
                } else {
                    tween((abs(start - target) / 4f).toInt().coerceIn(150, 350), easing = FastOutSlowInEasing)
                }
            anim.animateTo(target, spec) {
                userManualOffset += (value - lastValue)
                lastValue = value
            }
            userManualOffset = target
            isDirectScroll = false
        }
    }

    LaunchedEffect(showLyrics, stage.lyricsHash, stage.mergedLyricsList, animationStyle, lyricsTextSize, lyricsLineSpacing) {
        if (showLyrics && displayItems.isNotEmpty()) {
            val windowStart = (activeListIndex - 8).coerceAtLeast(0)
            val windowEnd = (activeListIndex + 12).coerceAtMost(displayItems.size - 1)
            if ((windowStart..windowEnd).all { itemHeights.containsKey(it) }) {
                isInitialLayout = false
            } else {
                isInitialLayout = true
                withTimeoutOrNull(LYRICS_INITIAL_LAYOUT_TIMEOUT_MS) {
                    snapshotFlow {
                        val h = itemHeights.toMap()
                        (windowStart..windowEnd).all { h.containsKey(it) }
                    }.first { it }
                }
                isInitialLayout = false
            }
        }
    }

    LaunchedEffect(activeListIndex) {
        if (displayItems.isNotEmpty()) {
            val h = itemHeights.toMap()
            val windowStart = (activeListIndex - 3).coerceAtLeast(0)
            val windowEnd = (activeListIndex + 3).coerceAtMost(displayItems.size - 1)
            val needsMeasurement = (windowStart..windowEnd).any { !h.containsKey(it) }
            if (needsMeasurement) {
                isInitialLayout = true
                withTimeoutOrNull(LYRICS_INITIAL_LAYOUT_TIMEOUT_MS) {
                    snapshotFlow {
                        val hh = itemHeights.toMap()
                        (windowStart..windowEnd).all { hh.containsKey(it) }
                    }.first { it }
                }
                isInitialLayout = false
            }
        }
    }

    LaunchedEffect(isInitialLayout) {
        if (!isInitialLayout) {
            hasRevealedStage = true
        }
    }

    var lastHandledResyncToken by remember { mutableIntStateOf(resyncRequestToken) }
    LaunchedEffect(resyncRequestToken, isActiveStage) {
        if (isActiveStage && resyncRequestToken != lastHandledResyncToken) {
            lastHandledResyncToken = resyncRequestToken
            flingJob?.cancel()
            isDraggingOrFlinging = false
            val target = findLyricsScrollAnchor(lines, currentPositionState + latestLyricsOffsetMs)
            if (target != -1) {
                val listIdx = resolveLyricsListAnchorIndex(displayItems, target)
                userManualOffset += (positions[listIdx] ?: 0f) + autoRestOffset - restOffsetForAnchor(listIdx)
                deferredCurrentLineIndex = target
                scrollTargetIndex = target
                lastMainMaxSeen = target
                previousScrollActiveIndices = emptySet()
            }
            isDirectScroll = true
            directScrollRequest++
            onAutoScrollChange(true)
        }
    }

    val revealAlpha by animateFloatAsState(
        targetValue = when {
            !hasRevealedStage -> 0f
            isAwaitingNextSong && !isActiveStage -> 0.35f
            else -> 1f
        },
        animationSpec = tween(
            durationMillis = if (isAwaitingNextSong && !isActiveStage) 200 else 280,
            easing = LinearOutSlowInEasing,
        ),
        label = "lyricsStageAlpha",
    )
    val revealOffsetYPx by animateFloatAsState(
        targetValue = if (hasRevealedStage) 0f else with(density) { 10.dp.toPx() },
        animationSpec = tween(durationMillis = 320, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)),
        label = "lyricsStageOffsetY",
    )

    val activeVisibleIdx = visibleLinePositions[deferredCurrentLineIndex]
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = revealAlpha
                translationY = revealOffsetYPx
            }
            .fadingEdge(top = LYRICS_FADE_TOP_DP, bottom = LYRICS_FADE_BOTTOM_DP)
            .clipToBounds()
            .pointerInput(isSelectionModeActive, stage.lyricsHash, isActiveStage) {
                if (!isActiveStage || isSelectionModeActive) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var pinching = false
                    var sizeTracker = latestTextSize
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } >= 2) {
                            pinching = true
                            sizeTracker = zoomedLyricsTextSize(sizeTracker, event.calculateZoom())
                            val rounded = sizeTracker.roundToInt().toFloat()
                            if (rounded != latestTextSize) {
                                onLyricsTextSizeChange(rounded)
                            }
                        }
                        if (pinching) event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
            .nestedScroll(remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        if (isActiveStage) {
                            if (source == NestedScrollSource.UserInput) onAutoScrollChange(false)
                            if (!isSelectionModeActive) lastPreviewTime = System.currentTimeMillis()
                        }
                        return super.onPostScroll(consumed, available, source)
                    }

                    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                        if (isActiveStage) {
                            onAutoScrollChange(false)
                            if (!isSelectionModeActive) lastPreviewTime = System.currentTimeMillis()
                        }
                        return super.onPostFling(consumed, available)
                    }
                }
            })
            .pointerInput(stage.lyricsHash, stage.mergedLyricsList, isActiveStage) {
                if (!isActiveStage) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (isInitialLayout) return@awaitEachGesture
                    flingJob?.cancel()
                    isDraggingOrFlinging = false
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        onAutoScrollChange(false)
                        isDirectScroll = false
                        isDraggingOrFlinging = true
                        lastPreviewTime = System.currentTimeMillis()
                        userManualOffset = (userManualOffset + overSlop).coerceIn(latestScrollBounds.clampMin, latestScrollBounds.clampMax)
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                    } ?: return@awaitEachGesture
                    val released = verticalDrag(drag.id) { change ->
                        userManualOffset = (userManualOffset + change.positionChange().y).coerceIn(latestScrollBounds.clampMin, latestScrollBounds.clampMax)
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                    }
                    if (released) {
                        val velocity = velocityTracker.calculateVelocity().y
                        flingJob = scope.launch {
                            try {
                                AnimationState(initialValue = userManualOffset, initialVelocity = velocity).animateDecay(decayAnimSpec) {
                                    val clamped = value.coerceIn(latestScrollBounds.clampMin, latestScrollBounds.clampMax)
                                    userManualOffset = clamped
                                    if (value != clamped) cancelAnimation()
                                }
                            } finally {
                                isDraggingOrFlinging = false
                            }
                        }
                    } else {
                        isDraggingOrFlinging = false
                    }
                }
            },
    ) {
        val playbackSpeed = playerConnection.player.playbackParameters.speed.coerceAtLeast(0.1f)
        val scrollMotion = remember(animationStyle) { lyricsScrollMotionSpec(animationStyle) }

        displayItems.forEachIndexed { listIndex, listItem ->
            val stableKey = when (listItem) {
                is LyricsListItem.Line -> "line_${listItem.index}"
                is LyricsListItem.Indicator -> "ind_${listItem.afterLineIndex}_${listItem.gapStartMs}"
                is LyricsListItem.Provider -> "provider_footer"
            }
            key(stage.songId, stage.lyricsHash, stableKey, animationStyle) {
                val distance = abs(listIndex - activeListIndex)
                val targetOffset = lyricsItemScreenOffset(
                    anchorY,
                    positions.getOrDefault(listIndex, (listIndex - activeListIndex) * lineHeightPx),
                    autoRestOffset,
                )
                val appleStaggerMs =
                    if (scrollMotion.useSpring) {
                        computeAppleScrollStaggerDelayMs(
                            listIndex = listIndex,
                            activeListIndex = activeListIndex,
                            previousActiveListIndex = previousActiveListIndex,
                        )
                    } else {
                        0
                    }
                val offsetAnim = remember { Animatable(targetOffset) }
                var lastAnchorForRow by remember { mutableIntStateOf(activeListIndex) }
                val latestAppleStaggerMs by rememberUpdatedState(appleStaggerMs)
                val latestDistance by rememberUpdatedState(distance)
                LaunchedEffect(targetOffset, isInitialLayout, isAutoScrollEnabled, isDirectScroll, isActiveStage) {
                    if (!isActiveStage) return@LaunchedEffect
                    val anchorChanged = activeListIndex != lastAnchorForRow
                    lastAnchorForRow = activeListIndex
                    if (isInitialLayout || !isAutoScrollEnabled || isDirectScroll || abs(offsetAnim.value - targetOffset) < 0.5f) {
                        offsetAnim.snapTo(targetOffset)
                    } else if (scrollMotion.useSpring) {
                        val staggerMs = latestAppleStaggerMs
                        if (anchorChanged && staggerMs > 0 && !offsetAnim.isRunning) {
                            delay(staggerMs.toLong())
                        }
                        offsetAnim.animateTo(
                            targetValue = targetOffset,
                            animationSpec = spring(
                                dampingRatio = scrollMotion.springDampingRatio,
                                stiffness = scrollMotion.springStiffness,
                                visibilityThreshold = 0.5f,
                            ),
                        )
                    } else {
                        val legacyStaggerMs =
                            if (anchorChanged) {
                                (latestDistance * scrollMotion.staggerDelayPerDistanceMs).coerceAtMost(scrollMotion.staggerDelayMaxMs)
                            } else {
                                0
                            }
                        offsetAnim.animateTo(
                            targetValue = targetOffset,
                            animationSpec = tween(
                                durationMillis = scrollMotion.durationMs,
                                delayMillis = legacyStaggerMs,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { m, c ->
                            val p = m.measure(c.copy(maxHeight = Constraints.Infinity))
                            layout(p.width, 0) { p.place(0, 0) }
                        }
                        .offset { IntOffset(0, (offsetAnim.value + userManualOffset).roundToInt()) },
                ) {
                    when (listItem) {
                        is LyricsListItem.Indicator -> {
                            val visible =
                                isAutoScrollEnabled &&
                                    smoothEffectivePositionState.longValue >= listItem.gapStartMs &&
                                    smoothEffectivePositionState.longValue <= listItem.gapEndMs - 650L
                            val indicatorBlurDp = computeProgressiveLyricsBlurDp(
                                distance = distance,
                                enabled = lyricsProgressiveBlur,
                                isSynced = isSynced,
                                isAutoScrollEnabled = isAutoScrollEnabled,
                                isManualScrolling = isDraggingOrFlinging,
                                isSelectionMode = isSelectionModeActive,
                                isAttributionItem = false,
                            )
                            val animatedIndicatorBlur by animateFloatAsState(
                                targetValue = indicatorBlurDp,
                                animationSpec = tween(durationMillis = 300),
                                label = "indicatorBlur",
                            )
                            IntervalIndicator(
                                gapStartMs = listItem.gapStartMs,
                                gapEndMs = listItem.gapEndMs - 650L,
                                currentPositionProvider = stablePositionProvider,
                                visible = visible,
                                color = expressiveAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { itemHeights[listIndex] = it.height }
                                    .padding(horizontal = 24.dp)
                                    .graphicsLayer {
                                        renderEffect =
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && animatedIndicatorBlur > 0.25f) {
                                                val rawPx = animatedIndicatorBlur.dp.toPx()
                                                val qPx = (rawPx * 4f).roundToInt() / 4f
                                                if (qPx > 0.25f) BlurEffect(qPx, qPx, TileMode.Decal) else null
                                            } else {
                                                null
                                            }
                                    }
                                    .wrapContentWidth(Alignment.CenterHorizontally),
                            )
                        }

                        is LyricsListItem.Line -> {
                            val index = listItem.index
                            val item = listItem.entry
                            val isActiveLine = activeLineIndices.contains(index)
                            val pairedMainLineIndex =
                                if (item.isBackground) {
                                    (index - 1 downTo 0).firstOrNull { lines.getOrNull(it)?.isBackground == false } ?: -1
                                } else {
                                    -1
                                }

                            val isInGapWithMain = if (item.isBackground && pairedMainLineIndex != -1) {
                                val pairedMainLine = lines[pairedMainLineIndex]
                                val pos = smoothEffectivePositionState.longValue
                                pos >= pairedMainLine.time && pos <= item.time
                            } else {
                                false
                            }

                            val bgVisible =
                                item.isBackground && (
                                    activeLineIndices.contains(pairedMainLineIndex) ||
                                        activeLineIndices.contains(index) ||
                                        isInGapWithMain
                                )

                            val itemVisIdx = visibleLinePositions[index]
                            val lineDistance =
                                if (activeVisibleIdx != null && itemVisIdx != null) {
                                    abs(itemVisIdx - activeVisibleIdx)
                                } else if (deferredCurrentLineIndex >= 0) {
                                    abs(index - deferredCurrentLineIndex)
                                } else {
                                    0
                                }
                            val lineBlurDp =
                                if (lineDistance > 12) {
                                    0f
                                } else {
                                    computeProgressiveLyricsBlurDp(
                                        distance = lineDistance,
                                        enabled = lyricsProgressiveBlur,
                                        isSynced = isSynced,
                                        isAutoScrollEnabled = isAutoScrollEnabled,
                                        isManualScrolling = isDraggingOrFlinging,
                                        isSelectionMode = isSelectionModeActive,
                                        isAttributionItem = false,
                                    )
                                }

                            LyricsLine(
                                index = index,
                                item = item,
                                isSynced = isSynced,
                                isActiveLine = isActiveLine,
                                bgVisible = bgVisible,
                                isSelected = selectedIndices.contains(index),
                                isSelectionModeActive = isSelectionModeActive,
                                positionProvider = stablePositionProvider,
                                adjustedEndTimeMs = lineEndTimesByIndex.getOrNull(index),
                                isPlaying = isPlaying,
                                playbackSpeed = playbackSpeed,
                                lyricsTextSize = lyricsTextSize,
                                lyricsLineSpacing = lyricsLineSpacing,
                                animationStyle = animationStyle,
                                progressiveBlurDp = lineBlurDp,
                                distance = lineDistance,
                                expressiveAccent = expressiveAccent,
                                textMeasurer = sharedTextMeasurer,
                                lyricsTextPosition = lyricsTextPosition,
                                respectAgentPositioning = respectAgentPositioning,
                                isAutoScrollEnabled = isAutoScrollEnabled,
                                displayedCurrentLineIndex = deferredCurrentLineIndex,
                                romanizeAsMain = romanizeAsMain,
                                enabledLanguages = enabledLanguages,
                                romanizeLyrics = romanizeLyrics,
                                onSizeChanged = { itemHeights[listIndex] = it },
                                onClick = {
                                    if (!isActiveStage) return@LyricsLine
                                    if (isSelectionModeActive) {
                                        if (selectedIndices.contains(index)) {
                                            selectedIndices.remove(index)
                                            if (selectedIndices.isEmpty()) onSelectionModeChange(false)
                                        } else if (selectedIndices.size < maxSelectionLimit) {
                                            selectedIndices.add(index)
                                        } else {
                                            onShowMaxSelectionToast()
                                        }
                                    } else if (changeLyrics && !isGuest) {
                                        val playerDuration = playerConnection.player.duration
                                        val canSeek = playerDuration <= 0L || item.time < playerDuration + 30_000L
                                        if (canSeek) {
                                            val targetPosition = (item.time - latestLyricsOffsetMs.toInt()).coerceAtLeast(0L)
                                            playerConnection.seekTo(targetPosition)
                                            seekTriggerToken++
                                            pendingSeek = LyricsSeekTarget(index, targetPosition, SystemClock.uptimeMillis())
                                            onSeekRequested(targetPosition)
                                            smoothEffectivePositionState.longValue = targetPosition + latestLyricsOffsetMs
                                            activeLineIndices = setOf(index)
                                        } else {
                                            pendingSeek = null
                                        }
                                        flingJob?.cancel()
                                        isDraggingOrFlinging = false
                                        userManualOffset += offsetAnim.value - anchorY - restOffsetForAnchor(listIndex)
                                        scrollTargetIndex = index
                                        deferredCurrentLineIndex = index
                                        lastMainMaxSeen = index
                                        previousScrollActiveIndices = emptySet()
                                        isDirectScroll = true
                                        directScrollRequest++
                                        onAutoScrollChange(true)
                                        lastPreviewTime = 0L
                                    }
                                },
                                onLongClick = {
                                    if (isActiveStage && !isSelectionModeActive) {
                                        onSelectionModeChange(true)
                                        selectedIndices.add(index)
                                    }
                                },
                                appleScrollStaggerDelayMs = appleStaggerMs,
                            )
                        }

                        is LyricsListItem.Provider -> {
                            LyricsAttributionFooter(
                                provider = listItem.provider,
                                songwriters = listItem.songwriters,
                                textColor = expressiveAccent,
                                textAlign = when (lyricsTextPosition) {
                                    LyricsPosition.LEFT -> TextAlign.Left
                                    LyricsPosition.CENTER -> TextAlign.Center
                                    LyricsPosition.RIGHT -> TextAlign.Right
                                },
                                modifier = Modifier.onSizeChanged { itemHeights[listIndex] = it.height },
                            )
                        }
                    }
                }
            }
        }
    }
}
