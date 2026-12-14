/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.music.BuildConfig
import com.metrolist.music.R
import com.metrolist.music.constants.CheckForUpdatesKey
import com.metrolist.music.constants.LastUpdateCheckTimeKey
import com.metrolist.music.utils.ReleaseAsset
import com.metrolist.music.utils.ReleaseInfo
import com.metrolist.music.utils.UpdateDownloadProgress
import com.metrolist.music.utils.Updater
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.formatUpdateByteProgress
import com.metrolist.music.utils.formatUpdateFileSize
import com.metrolist.music.utils.get
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.utils.safeDataStoreEdit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val AUTO_UPDATE_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

@Composable
fun AutomaticUpdateChecker(
    onLatestVersionNameChange: (String) -> Unit,
) {
    val context = LocalContext.current
    val (checkForUpdates) = rememberPreference(CheckForUpdatesKey, defaultValue = true)
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    LaunchedEffect(checkForUpdates) {
        if (!Updater.isSupportedBuild || !checkForUpdates) return@LaunchedEffect

        val now = System.currentTimeMillis()
        val lastCheckTime = context.dataStore.get(LastUpdateCheckTimeKey, 0L)
        if (now - lastCheckTime < AUTO_UPDATE_CHECK_INTERVAL_MS) return@LaunchedEffect

        context.safeDataStoreEdit { preferences ->
            preferences[LastUpdateCheckTimeKey] = now
        }
        withContext(Dispatchers.IO) {
            Updater.checkForUpdate(forceRefresh = true)
        }.onSuccess { (releaseInfo, hasUpdate) ->
            if (releaseInfo != null && hasUpdate) {
                onLatestVersionNameChange(releaseInfo.versionName)
                if (Updater.getAssetForCurrentVariant(releaseInfo) != null) {
                    availableRelease = releaseInfo
                }
            } else {
                onLatestVersionNameChange(BuildConfig.VERSION_NAME)
            }
        }
    }

    availableRelease?.let { releaseInfo ->
        UpdateDownloadDialog(
            releaseInfo = releaseInfo,
            onDismiss = { availableRelease = null },
        )
    }
}

@Composable
fun UpdateDownloadDialog(
    releaseInfo: ReleaseInfo,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val asset = remember(releaseInfo) { Updater.getAssetForCurrentVariant(releaseInfo) }
    val downloadProgressFlow =
        remember(releaseInfo) { MutableStateFlow<Pair<Long, UpdateDownloadProgress>?>(null) }
    val trackedProgress by downloadProgressFlow.collectAsStateWithLifecycle()
    var downloadJob by remember(releaseInfo) { mutableStateOf<Job?>(null) }
    var downloadGeneration by remember(releaseInfo) { mutableLongStateOf(0L) }
    val downloadProgress = trackedProgress?.takeIf { it.first == downloadGeneration }?.second
    var hasInstallPermission by remember(releaseInfo) {
        mutableStateOf(context.packageManager.canRequestPackageInstalls())
    }
    var errorMessage by remember(releaseInfo) { mutableStateOf<String?>(null) }
    val downloadFailedTemplate = stringResource(R.string.update_download_failed)
    val permissionDeniedMessage = stringResource(R.string.update_install_permission_denied)

    DisposableEffect(releaseInfo) {
        onDispose {
            downloadGeneration++
            downloadJob?.cancel()
            downloadJob = null
            downloadProgressFlow.value = null
        }
    }

    val startDownload: () -> Unit = {
        if (downloadJob?.isActive != true) {
            val requestGeneration = ++downloadGeneration
            errorMessage = null
            downloadProgressFlow.value = requestGeneration to UpdateDownloadProgress.Preparing
            downloadJob =
                scope.launch {
                    try {
                        Updater
                            .downloadAndVerifyUpdate(context, releaseInfo) { progress ->
                                downloadProgressFlow.value = requestGeneration to progress
                            }.onSuccess { apkFile ->
                                runCatching {
                                    context.startActivity(Updater.createInstallIntent(context, apkFile))
                                }.onSuccess {
                                    onDismiss()
                                }.onFailure { error ->
                                    errorMessage =
                                        String.format(downloadFailedTemplate, error.message ?: "Unknown error")
                                }
                            }.onFailure { error ->
                                errorMessage =
                                    String.format(downloadFailedTemplate, error.message ?: "Unknown error")
                            }
                    } catch (_: CancellationException) {
                        // User cancelled or dialog dismissed; leave error state clear.
                    } finally {
                        val activeJob = currentCoroutineContext()[Job]
                        if (downloadProgressFlow.value?.first == requestGeneration) {
                            downloadProgressFlow.value = null
                        }
                        if (downloadJob === activeJob) {
                            downloadJob = null
                        }
                    }
                }
        }
    }

    val cancelDownload: () -> Unit = {
        downloadGeneration++
        downloadJob?.cancel()
        downloadJob = null
        downloadProgressFlow.value = null
    }

    val installPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val granted = context.packageManager.canRequestPackageInstalls()
            hasInstallPermission = granted
            if (granted) {
                startDownload()
            } else {
                errorMessage = permissionDeniedMessage
            }
        }

    UpdateDownloadDialogContent(
        releaseInfo = releaseInfo,
        asset = asset,
        currentVersionName = BuildConfig.VERSION_NAME,
        hasInstallPermission = hasInstallPermission,
        downloadProgress = downloadProgress,
        errorMessage = errorMessage,
        onConfirmDownload = {
            if (context.packageManager.canRequestPackageInstalls()) {
                hasInstallPermission = true
                startDownload()
            } else {
                val intent =
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${context.packageName}".toUri(),
                    )
                installPermissionLauncher.launch(intent)
            }
        },
        onCancelDownload = cancelDownload,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun UpdateDownloadDialogContent(
    releaseInfo: ReleaseInfo,
    asset: ReleaseAsset?,
    currentVersionName: String,
    hasInstallPermission: Boolean,
    downloadProgress: UpdateDownloadProgress?,
    errorMessage: String?,
    onConfirmDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isDownloading = downloadProgress != null
    val metadataTag =
        remember(asset) {
            buildList {
                asset?.variant?.takeIf(String::isNotBlank)?.uppercase()?.let(::add)
                asset?.size?.takeIf { it > 0L }?.let { add(formatUpdateFileSize(it)) }
            }.joinToString(" · ")
        }

    BasicAlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = !isDownloading,
                dismissOnClickOutside = !isDownloading,
            ),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier =
                Modifier
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(R.drawable.update),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.update_available_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            ) {
                                Text(
                                    text = "v$currentVersionName → v${releaseInfo.versionName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                            if (metadataTag.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                ) {
                                    Text(
                                        text = metadataTag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (releaseInfo.prerelease) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.info),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.update_prerelease_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }

                releaseInfo.description.takeIf(String::isNotBlank)?.let { description ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.release_notes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border =
                                BorderStroke(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = if (isDownloading) 180.dp else 240.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(14.dp),
                            ) {
                                ReleaseNotesMarkdown(markdown = description)
                            }
                        }
                    }
                }

                if (!hasInstallPermission && !isDownloading) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.security),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(top = 1.dp).size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.update_install_permission_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = downloadProgress != null,
                    enter = fadeIn(animationSpec = tween(180)) + expandVertically(),
                    exit = fadeOut(animationSpec = tween(150)) + shrinkVertically(),
                ) {
                    downloadProgress?.let { progress ->
                        UpdateDownloadProgressCard(progress = progress)
                    }
                }

                errorMessage?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.error),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(top = 1.dp).size(18.dp),
                            )
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isDownloading) {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            enabled = downloadProgress !is UpdateDownloadProgress.Verifying,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = stringResource(R.string.update_not_now),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = asset != null,
                            onClick = onConfirmDownload,
                            shape = CircleShape,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.download),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text =
                                    stringResource(
                                        if (errorMessage != null) R.string.retry else R.string.update_download_and_install,
                                    ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateDownloadProgressCard(progress: UpdateDownloadProgress) {
    val stageLabel =
        when (progress) {
            UpdateDownloadProgress.Preparing -> stringResource(R.string.update_preparing_download)
            is UpdateDownloadProgress.Downloading -> stringResource(R.string.update_downloading_apk)
            UpdateDownloadProgress.Verifying -> stringResource(R.string.update_verifying_apk)
        }
    val rawFraction = (progress as? UpdateDownloadProgress.Downloading)?.fraction
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction ?: 0f,
        animationSpec = tween(durationMillis = 160),
        label = "updateDownloadProgress",
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stageLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                if (rawFraction != null) {
                    Text(
                        text = "${(animatedFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (rawFraction != null) {
                LinearProgressIndicator(
                    progress = { animatedFraction },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
            } else {
                LinearProgressIndicator(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )
            }

            when (progress) {
                is UpdateDownloadProgress.Downloading ->
                    Text(
                        text = formatUpdateByteProgress(progress.bytesDownloaded, progress.totalBytes),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                UpdateDownloadProgress.Verifying ->
                    Text(
                        text = stringResource(R.string.update_verifying_apk_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                UpdateDownloadProgress.Preparing -> Unit
            }
        }
    }
}
