/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.component

import android.app.Application
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.metrolist.music.R
import com.metrolist.music.utils.ReleaseAsset
import com.metrolist.music.utils.ReleaseInfo
import com.metrolist.music.utils.UpdateDownloadProgress
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33], qualifiers = "en")
@LooperMode(LooperMode.Mode.PAUSED)
class UpdatePromptUiTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var activity: ActivityController<ComponentActivity>

    private val sampleAsset =
        ReleaseAsset(
            name = "MetroVerse-v1.4.0-foss.apk",
            downloadUrl = "https://github.com/RizkLee/MetroVerse/releases/download/v1.4.0/MetroVerse-v1.4.0-foss.apk",
            size = 50L * 1024L * 1024L,
            variant = "foss",
        )

    private val sampleRelease =
        ReleaseInfo(
            tagName = "v1.4.0",
            versionName = "1.4.0",
            description = "- Improved playback stability\n- Added update progress bar",
            releaseDate = "2026-12-13T00:00:00Z",
            htmlUrl = "https://github.com/RizkLee/MetroVerse/releases/tag/v1.4.0",
            prerelease = false,
            assets = listOf(sampleAsset),
            checksumDownloadUrl = "https://github.com/RizkLee/MetroVerse/releases/download/v1.4.0/MetroVerse-v1.4.0-SHA256SUMS.txt",
        )

    @After
    fun tearDown() {
        if (::activity.isInitialized) {
            compose.runOnUiThread { activity.pause().stop().destroy() }
        }
    }

    @Test
    fun idleStateShowsVersionTransitionMetadataReleaseNotesAndPermissionNotice() {
        var confirmed = false
        show {
            UpdateDownloadDialogContent(
                releaseInfo = sampleRelease,
                asset = sampleAsset,
                currentVersionName = "1.3.4",
                hasInstallPermission = false,
                downloadProgress = null,
                errorMessage = null,
                onConfirmDownload = { confirmed = true },
                onCancelDownload = {},
                onDismiss = {},
            )
        }

        compose.onNodeWithText(activity.get().getString(R.string.update_available_title)).assertExists()
        compose.onNodeWithText("v1.3.4 → v1.4.0").assertExists()
        compose.onNodeWithText("FOSS · 50.0 MB").assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.release_notes)).assertExists()
        compose.onNodeWithText("Improved playback stability").assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.update_install_permission_required)).assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.update_download_and_install)).performClick()
        compose.runOnIdle { assertTrue(confirmed) }
    }

    @Test
    fun preparingStateShowsPreparingLabelAndAllowsCancel() {
        var cancelled = false
        show {
            UpdateDownloadDialogContent(
                releaseInfo = sampleRelease,
                asset = sampleAsset,
                currentVersionName = "1.3.4",
                hasInstallPermission = true,
                downloadProgress = UpdateDownloadProgress.Preparing,
                errorMessage = null,
                onConfirmDownload = {},
                onCancelDownload = { cancelled = true },
                onDismiss = {},
            )
        }

        compose.onNodeWithText(activity.get().getString(R.string.update_preparing_download)).assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.cancel)).assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(cancelled) }
    }

    @Test
    fun downloadingStateShowsPercentageByteProgressAndEnabledCancel() {
        show {
            UpdateDownloadDialogContent(
                releaseInfo = sampleRelease,
                asset = sampleAsset,
                currentVersionName = "1.3.4",
                hasInstallPermission = true,
                downloadProgress =
                    UpdateDownloadProgress.Downloading(
                        bytesDownloaded = 25L * 1024L * 1024L,
                        totalBytes = 50L * 1024L * 1024L,
                    ),
                errorMessage = null,
                onConfirmDownload = {},
                onCancelDownload = {},
                onDismiss = {},
            )
        }

        compose.onNodeWithText(activity.get().getString(R.string.update_downloading_apk)).assertExists()
        compose.onNodeWithText("50%").assertExists()
        compose.onNodeWithText("25.0 MB / 50.0 MB").assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.cancel)).assertIsEnabled()
    }

    @Test
    fun verifyingStateShowsVerificationDetailsAndDisablesCancel() {
        show {
            UpdateDownloadDialogContent(
                releaseInfo = sampleRelease,
                asset = sampleAsset,
                currentVersionName = "1.3.4",
                hasInstallPermission = true,
                downloadProgress = UpdateDownloadProgress.Verifying,
                errorMessage = null,
                onConfirmDownload = {},
                onCancelDownload = {},
                onDismiss = {},
            )
        }

        compose.onNodeWithText(activity.get().getString(R.string.update_verifying_apk)).assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.update_verifying_apk_desc)).assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.cancel)).assertIsNotEnabled()
    }

    @Test
    fun errorStateShowsFailureBannerAndRetryPrimaryAction() {
        var retried = false
        show {
            UpdateDownloadDialogContent(
                releaseInfo = sampleRelease,
                asset = sampleAsset,
                currentVersionName = "1.3.4",
                hasInstallPermission = true,
                downloadProgress = null,
                errorMessage = "Update failed: Connection timed out",
                onConfirmDownload = { retried = true },
                onCancelDownload = {},
                onDismiss = {},
            )
        }

        compose.onNodeWithText("Update failed: Connection timed out").assertExists()
        compose.onNodeWithText(activity.get().getString(R.string.retry)).assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(retried) }
    }

    @Test
    fun chineseLocaleResolvesLocalizedProgressStrings() {
        show {
            val config =
                Configuration(activity.get().resources.configuration).apply {
                    setLocale(Locale.SIMPLIFIED_CHINESE)
                }
            val localizedContext = activity.get().createConfigurationContext(config)
            CompositionLocalProvider(
                LocalConfiguration provides config,
                LocalResources provides localizedContext.resources,
            ) {
                UpdateDownloadDialogContent(
                    releaseInfo = sampleRelease,
                    asset = sampleAsset,
                    currentVersionName = "1.3.4",
                    hasInstallPermission = true,
                    downloadProgress = UpdateDownloadProgress.Verifying,
                    errorMessage = null,
                    onConfirmDownload = {},
                    onCancelDownload = {},
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("正在验证安装包…").assertExists()
        compose.onNodeWithText("正在校验 SHA-256 摘要与签名证书").assertExists()
    }

    private fun show(content: @Composable () -> Unit) {
        activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        compose.runOnUiThread {
            activity.get().setContent {
                MaterialTheme(content = content)
            }
        }
        compose.waitForIdle()
    }
}
