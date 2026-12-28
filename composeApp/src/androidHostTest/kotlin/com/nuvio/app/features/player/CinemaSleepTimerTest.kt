package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w874dp-h402dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaSleepTimerTest {
    @get:Rule val compose = createComposeRule()

    private var timer by mutableStateOf<PlayerSleepTimer?>(null)
    private var pickerOpen by mutableStateOf(false)

    private fun show() = compose.setContent {
        NuvioTheme(appTheme = AppTheme.MIDNIGHT_SAPPHIRE) {
            Box(Modifier.size(874.dp, 402.dp)) {
                TestCinemaControls(
                    metrics = PlayerLayoutMetrics.fromWidth(874.dp),
                    showControls = true,
                    warnings = emptyList(),
                    showGuide = false,
                    interrupted = false,
                    partyActive = false,
                    onGuideDone = {},
                    sleepTimer = PlayerSleepTimerControl(
                        timer = timer,
                        minutesLeft = (timer as? PlayerSleepTimer.After)?.minutes,
                        pickerVisible = pickerOpen,
                        endOfEpisodeAvailable = true,
                        onClick = { pickerOpen = !pickerOpen },
                        onSelected = { choice ->
                            timer = choice
                            pickerOpen = false
                        },
                        onDismiss = { pickerOpen = false },
                    ),
                )
            }
        }
    }

    private fun openRow() {
        compose.onNodeWithContentDescription("More controls").performClick()
        compose.waitForIdle()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sleep timer"))
        compose.onNodeWithText("Sleep timer").assertIsDisplayed()
    }

    @Test
    fun theMenuOpensThePickerAndShowsWhatIsLeft() {
        show()
        openRow()
        compose.onNodeWithText("Sleep timer").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("End of episode").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("30 min").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(PlayerSleepTimer.After(30), timer)
        compose.onNodeWithText("End of episode").assertDoesNotExist()

        openRow()
        compose.onNodeWithText("30 min left").assertIsDisplayed()
        compose.onNodeWithText("Sleep timer").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Off").performScrollTo().performClick()
        compose.waitForIdle()
        assertNull(timer)
    }
}
