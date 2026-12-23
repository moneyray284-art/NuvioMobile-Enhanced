package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
class CinemaEndTimeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun itFollowsTheSettingAndNeedsALength() {
        var enabled by mutableStateOf(true)
        var durationMs by mutableStateOf(3_600_000L)
        compose.setContent {
            CinemaEndTime(positionMs = 0L, durationMs = durationMs, playbackSpeed = 1f, enabled = enabled)
        }
        compose.onNodeWithText("Ends at", substring = true).assertExists().assertHasNoClickAction()

        compose.runOnUiThread { enabled = false }
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Ends at", substring = true).fetchSemanticsNodes().size)

        compose.runOnUiThread { enabled = true; durationMs = 0L }
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithText("Ends at", substring = true).fetchSemanticsNodes().size)
    }
}
