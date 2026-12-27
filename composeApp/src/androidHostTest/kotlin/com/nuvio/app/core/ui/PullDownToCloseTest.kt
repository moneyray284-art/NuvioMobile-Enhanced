package com.nuvio.app.core.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-mdpi")
class PullDownToCloseTest {
    @get:Rule
    val compose = createComposeRule()

    private var closed = 0

    private fun show(firstVisibleItem: Int = 0) = compose.setContent {
        Box(Modifier.size(300.dp, 600.dp).pullDownToClose { closed += 1 }) {
            LazyColumn(Modifier.testTag("list"), state = LazyListState(firstVisibleItem)) {
                items(50) { Box(Modifier.fillMaxWidth().height(60.dp)) }
            }
        }
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit): Int {
        compose.onNodeWithTag("list").performTouchInput(gesture)
        compose.waitForIdle()
        return closed
    }

    /** Slow enough not to be a flick. */
    private fun TouchInjectionScope.dragBy(distance: Int) =
        repeat(20) { moveBy(Offset(0f, distance / 20f), delayMillis = 40) }

    @Test
    fun pullingTheTopOfTheListDownCloses() {
        show()
        assertEquals(1, touch { down(center); dragBy(110); up() })
    }

    @Test
    fun aShortFlickClosesToo() {
        show()
        assertEquals(1, touch { down(center); repeat(5) { moveBy(Offset(0f, 12f), delayMillis = 8) }; up() })
    }

    @Test
    fun aSmallPullOrOneTakenBackDoesNot() {
        show()
        assertEquals(0, touch { down(center); dragBy(40); up() })
        assertEquals(0, touch { down(center); dragBy(110); dragBy(-100); up() })
    }

    @Test
    fun scrollingBackToTheTopDoesNot() {
        show(firstVisibleItem = 1)
        assertEquals(0, touch { down(center); dragBy(250); up() })
        assertEquals(1, touch { down(center); dragBy(110); up() })
    }

    @Test
    fun scrollingDownThroughTheListDoesNot() {
        show()
        assertEquals(0, touch { down(center); dragBy(-200); up() })
    }
}
