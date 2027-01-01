package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.example.ui.StudioUiState
import com.example.ui.screens.ExportPreviewScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.update.AppReleaseInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportUpdateUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun exportTabUpdateControls_toggleRepoInputCheckAndOpenDialogWork() {
        var toggledState = true
        var typedRepo = ""
        var checkClicked = false
        var updateDialogOpened = false

        val sampleRelease = AppReleaseInfo(
            tagName = "v1.2.0",
            versionName = "1.2.0",
            releaseTitle = "Lipi Studio v1.2.0",
            releaseNotes = "New update",
            releasePageUrl = "https://github.com/test/lipi-studio/releases/tag/v1.2.0",
            apkDownloadUrl = "https://github.com/test/lipi-studio/releases/download/v1.2.0/app-release.apk",
            apkSizeBytes = 5_242_880L,
            publishedAt = "2027-01-01T12:00:00Z",
        )

        composeRule.setContent {
            MyApplicationTheme {
                ExportPreviewScreen(
                    state = StudioUiState(
                        autoUpdateEnabled = true,
                        updateRepoSlug = "test/lipi-studio",
                        availableUpdate = sampleRelease,
                        updateStatusText = "പുതിയ പതിപ്പ് ലഭ്യമാണ്: v1.2.0",
                    ),
                    onPreviewTextChange = {},
                    onFontNameChange = {},
                    onBuildSettingsChange = { _, _, _ -> },
                    onApplyAvgSize = {},
                    onExportToUri = {},
                    onRequestResetAll = {},
                    onAutoUpdateToggle = { toggledState = it },
                    onUpdateRepoChange = { typedRepo = it },
                    onCheckUpdatesNow = { checkClicked = true },
                    onOpenUpdateDialog = { updateDialogOpened = true },
                    onSaveApkToUri = {},
                )
            }
        }

        composeRule.onNodeWithTag("auto_update_switch").performScrollTo().assertIsDisplayed().performClick()
        assertFalse(toggledState)

        composeRule.onNodeWithTag("update_repo_input").performScrollTo().assertIsDisplayed()
            .performTextReplacement("arotha/lipi-studio")
        assertEquals("arotha/lipi-studio", typedRepo)

        composeRule.onNodeWithTag("check_updates_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(checkClicked)

        composeRule.onNodeWithTag("open_update_dialog_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(updateDialogOpened)

        composeRule.onNodeWithText("പുതിയ പതിപ്പ് ലഭ്യമാണ്: v1.2.0").performScrollTo().assertIsDisplayed()
    }
}
