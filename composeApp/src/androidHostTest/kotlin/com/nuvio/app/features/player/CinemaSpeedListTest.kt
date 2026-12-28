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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w874dp-h402dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaSpeedListTest {
    @get:Rule val compose = createComposeRule()

    private var speed by mutableStateOf(1f)
    private var open by mutableStateOf(false)

    private fun openList() {
        compose.setContent {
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
                        speed = speed,
                        speedListOpen = open,
                        onSpeedClick = { open = !open },
                        onSpeedSelected = {
                            speed = it
                            open = false
                        },
                    )
                }
            }
        }
        compose.onNode(hasContentDescription("Playback speed", substring = true) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theSpeedsLeaveTheSeekBarFree() {
        openList()
        val time = compose.onNodeWithText("-21:00").getBoundsInRoot()
        val seekTop = with(compose.density) { ((time.top + time.bottom) / 2 - 14.dp).roundToPx() }
        val bottom = listBottom()
        assertTrue(bottom <= seekTop, "the list ends at $bottom, the seek bar begins at $seekTop")
        compose.onNodeWithText("2x").assertIsDisplayed()
        compose.onNodeWithText("1x").assertIsDisplayed()
        compose.onNodeWithText("0.25x").assertIsNotDisplayed()
        compose.onNodeWithText("0.25x").performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(0.25f, speed)
    }

    @Test
    fun theListOpensAtTheChosenSpeed() {
        speed = 0.25f
        openList()
        compose.onNodeWithText("0.25x").assertIsDisplayed()
    }

    private fun listBottom(): Int {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>
        return views[1].let { (it.layoutParams as WindowManager.LayoutParams).y + it.height }
    }
}
