package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w900dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaLockedOverlayTest {
    @get:Rule val compose = createComposeRule()

    private var unlocks = 0

    @Test
    fun sidewaysTheRowStaysAtTheBottomAndOnlyTheButtonUnlocks() = check(844.dp, 390.dp)

    @Test
    fun uprightTheRowStillFits() = check(360.dp, 780.dp)

    private fun check(width: Dp, height: Dp) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(width, height)) {
                    CinemaLockedOverlay(
                        playbackSnapshot = PlayerPlaybackSnapshot(positionMs = 5_000_000L, durationMs = 9_000_000L),
                        displayedPositionMs = 5_000_000L,
                        metrics = PlayerLayoutMetrics.fromWidth(width),
                        horizontalSafePadding = 0.dp,
                        showRemainingTime = true,
                        onUnlock = { unlocks++ },
                    )
                }
            }
        }
        val button = compose.onNode(hasText("Tap to unlock") and hasClickAction())
        val buttonBounds = button.getUnclippedBoundsInRoot()
        val time = compose.onNodeWithText("-1:06:40").getUnclippedBoundsInRoot()
        assertTrue(buttonBounds.left >= 0.dp && buttonBounds.top > height - 120.dp && buttonBounds.bottom <= height, "$buttonBounds")
        assertTrue(time.right - time.left > 30.dp, "$time")
        assertTrue(time.left - buttonBounds.right > 60.dp && time.right <= width, "$buttonBounds $time")

        compose.onRoot().performTouchInput { click(center.copy(y = height.toPx() / 2)) }
        assertEquals(0, unlocks)
        button.performClick()
        assertEquals(1, unlocks)
    }
}
