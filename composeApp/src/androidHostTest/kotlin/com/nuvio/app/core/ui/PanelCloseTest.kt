package com.nuvio.app.core.ui

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-mdpi")
class PanelCloseTest {
    @get:Rule
    val compose = createComposeRule()

    private var isOpen by mutableStateOf(true)
    private var closed = 0

    private fun close() {
        closed += 1
        isOpen = false
    }

    private fun showSheet(closeEnabled: Boolean = true, showCloseButton: Boolean = true) = show {
        NuvioModalBottomSheet(
            onDismissRequest = ::close,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            scrollContent = false,
            showCloseButton = showCloseButton,
            closeEnabled = closeEnabled,
        ) {
            LazyColumn(Modifier.fillMaxWidth().testTag("list")) {
                items(50) { Text("Icon $it", Modifier.fillMaxWidth().height(60.dp)) }
            }
        }
    }

    private fun showDialog(closeEnabled: Boolean = true) = show {
        DialogSurface(onDismissRequest = ::close, title = "Sort Order", closeEnabled = closeEnabled) {
            Text("Default", Modifier.fillMaxWidth().height(200.dp))
        }
    }

    private fun show(panel: @Composable () -> Unit) {
        compose.setContent { NuvioTheme { if (isOpen) panel() } }
        compose.waitForIdle()
    }

    private fun closeButton() = compose.onNodeWithContentDescription("Close")

    private fun TouchInjectionScope.dragDown(distance: Int) {
        down(center)
        repeat(20) { moveBy(Offset(0f, distance / 20f), delayMillis = 40) }
        up()
    }

    private fun assertClosed(times: Int) {
        compose.waitForIdle()
        assertEquals(times, closed)
    }

    @Test
    fun theXClosesASheet() {
        showSheet()
        closeButton().performClick()
        assertClosed(1)
    }

    @Test
    fun aSheetClosesWhenItsListIsPulledDown() {
        showSheet()
        compose.onNodeWithTag("list").performTouchInput { dragDown(120) }
        assertClosed(1)
    }

    @Test
    fun aSheetClosesFromItsTopEvenHalfwayDownTheList() {
        showSheet()
        compose.onNodeWithTag("list").performScrollToIndex(20)
        compose.onNodeWithTag("list").performTouchInput {
            down(topCenter + Offset(0f, -20f))
            repeat(20) { moveBy(Offset(0f, 6f), delayMillis = 40) }
            up()
        }
        assertClosed(1)
    }

    @Test
    fun aLongSheetLeavesRoomToTapOutside() {
        showSheet()
        val top = closeButton().getUnclippedBoundsInRoot().top
        assertTrue(top >= 72.dp, "The sheet starts at $top")
        compose.onNodeWithTag("list").performTouchInput { click(topCenter + Offset(0f, -100f)) }
        assertClosed(1)
    }

    @Test
    fun aBusySheetStays() {
        showSheet(closeEnabled = false)
        closeButton().assertIsNotEnabled()
        compose.onNodeWithTag("list").performTouchInput { dragDown(200) }
        compose.onNodeWithTag("list").performTouchInput { click(topCenter + Offset(0f, -100f)) }
        assertClosed(0)
        compose.onNodeWithText("Icon 0").assertExists()
    }

    @Test
    fun aSheetWithItsOwnXGetsNoSecondOne() {
        showSheet(showCloseButton = false)
        compose.onAllNodesWithContentDescription("Close").assertCountEquals(0)
    }

    @Test
    fun theXClosesADialog() {
        showDialog()
        closeButton().performClick()
        assertClosed(1)
    }

    @Test
    fun aDialogClosesWhenSwipedDownAnywhere() {
        showDialog()
        compose.onNodeWithText("Default").performTouchInput { dragDown(120) }
        assertClosed(1)
    }

    @Test
    fun aDialogGoesBackAfterASmallSwipe() {
        showDialog()
        val before = closeButton().getUnclippedBoundsInRoot()
        compose.onNodeWithText("Default").performTouchInput { dragDown(50) }
        assertClosed(0)
        assertEquals(before, closeButton().getUnclippedBoundsInRoot())
    }

    @Test
    fun aBusyDialogStays() {
        showDialog(closeEnabled = false)
        closeButton().assertIsNotEnabled()
        compose.onNodeWithText("Default").performTouchInput { dragDown(200) }
        assertClosed(0)
    }

    @Test
    fun aQuestionKeepsItsButtonsAndGetsNoX() {
        show {
            NuvioStatusModal(
                title = "Remove?",
                message = "It leaves your library.",
                isVisible = true,
                dismissText = "Cancel",
                onConfirm = {},
                onDismiss = ::close,
            )
        }
        compose.onAllNodesWithContentDescription("Close").assertCountEquals(0)
        compose.onNodeWithText("It leaves your library.").performTouchInput { dragDown(120) }
        assertClosed(1)
    }
}
