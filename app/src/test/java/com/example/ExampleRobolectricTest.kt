package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Praat Studio", appName)
    }

    @Test
    fun `load sample utterance and inspect actions`() {
        composeRule.setContent {
            // Verify MainActivity theme & screen components via sample load
            val vm = com.example.viewmodel.PraatWorkspaceViewModel(ApplicationProvider.getApplicationContext())
            val state = vm.workspace.value
            com.example.ui.theme.PraatStudioTheme {
                com.example.ui.ObjectsWorkspaceScreen(
                    uiState = state,
                    preferences = com.example.io.PraatPreferences(),
                    recorderTelemetry = com.example.audio.RecorderTelemetry(),
                    isPlaying = false,
                    viewModel = vm,
                    onRequestMicAndOpenRecorder = {},
                    onOpenFilePicker = {},
                    onSaveWav = {},
                    onSaveTextGrid = {},
                    onSaveTable = {}
                )
            }
        }

        composeRule.onNodeWithText("Praat Objects").assertIsDisplayed()
        composeRule.onNodeWithTag("load_sample_button").assertIsDisplayed()
    }
}
