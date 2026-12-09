/*
 * MetroVerse modifications (C) 2026 Rizklee
 * Based on Metrolist and licensed under GPL-3.0.
 */

package com.metrolist.music.ui.screens.settings

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.metrolist.music.R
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
class ChangelogScreenTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private var activityController: ActivityController<ComponentActivity>? = null

    @After
    fun tearDown() {
        activityController?.pause()?.stop()?.destroy()
        activityController = null
    }

    @Test
    fun autoUpdateChangelog_showsCloseButtonInsteadOfGithubButton_andDismissesOnClick() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activityController = controller
        val activity = controller.get()
        var dismissed = false

        activity.setContent {
            MaterialTheme {
                ChangelogScreen(
                    onDismiss = { dismissed = true },
                    showGithubButton = false,
                )
            }
        }
        composeRule.waitForIdle()

        val closeText = activity.getString(R.string.close)
        val githubText = activity.getString(R.string.view_on_github)

        composeRule.onNodeWithText(closeText).assertIsDisplayed()
        composeRule.onNodeWithText(githubText).assertDoesNotExist()

        composeRule.onNodeWithText(closeText).performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun updaterChangelog_showsGithubButtonInsteadOfCloseButton() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activityController = controller
        val activity = controller.get()

        activity.setContent {
            MaterialTheme {
                ChangelogScreen(
                    onDismiss = {},
                    showGithubButton = true,
                )
            }
        }
        composeRule.waitForIdle()

        val closeText = activity.getString(R.string.close)
        val githubText = activity.getString(R.string.view_on_github)

        composeRule.onNodeWithText(githubText).assertIsDisplayed()
        composeRule.onNodeWithText(closeText).assertDoesNotExist()
    }
}
