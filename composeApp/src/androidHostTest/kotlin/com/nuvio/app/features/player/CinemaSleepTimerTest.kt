package com.nuvio.app.features.player

import android.app.Application
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w874dp-h402dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaSleepTimerTest {
    @get:Rule val compose = createComposeRule()

    private var timer by mutableStateOf<PlayerSleepTimer?>(null)
    private var pickerOpen by mutableStateOf(false)
    private val seekRow = 28.dp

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

    private fun popup(): ScreenBox = checkNotNull(screenBoxes().getOrNull(1)) { "no popup is open" }

    private fun screenBoxes(): List<ScreenBox> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>
        return views.map { view ->
            val params = view.layoutParams as? WindowManager.LayoutParams
            ScreenBox(top = params?.y ?: 0, right = (params?.x ?: 0) + view.width, bottom = (params?.y ?: 0) + view.height)
        }
    }

    @Test
    fun thePickerStandsWhereTheMenuStoodAndLeavesTheSeekBarFree() {
        show()
        openRow()
        val menu = popup()
        compose.onNodeWithText("Sleep timer").performClick()
        compose.waitForIdle()
        val picker = popup()
        assertEquals(menu.bottom, picker.bottom)
        assertEquals(menu.right, picker.right)
        with(compose.density) {
            val time = compose.onNodeWithText("-21:00").getBoundsInRoot()
            val seekTop = ((time.top + time.bottom) / 2 - seekRow / 2).roundToPx()
            assertTrue(picker.bottom <= seekTop, "the picker ends at ${picker.bottom}, the seek bar begins at $seekTop")
            val buttonsEnd = compose.onNodeWithContentDescription("Close player").getBoundsInRoot().bottom.roundToPx()
            assertTrue(picker.top >= buttonsEnd, "the picker begins at ${picker.top}, the buttons end at $buttonsEnd")
        }
        compose.onNodeWithText("Off").assertIsDisplayed()
        compose.onNodeWithText("End of episode").assertIsNotDisplayed()
        compose.onNodeWithText("60 min").performTouchInput { swipeUp(startY = centerY, endY = centerY - 300f) }
        compose.waitForIdle()
        compose.onNodeWithText("End of episode").assertIsDisplayed()
    }

    @Test
    fun thePickerOpensAtTheChosenTime() {
        timer = PlayerSleepTimer.EndOfEpisode
        show()
        openRow()
        compose.onNodeWithText("Sleep timer").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("End of episode").assertIsDisplayed()
    }

    private class ScreenBox(val top: Int, val right: Int, val bottom: Int)
}
