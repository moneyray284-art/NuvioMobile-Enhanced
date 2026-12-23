package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
class CinemaPickUpOverlayTest {
    @get:Rule val compose = createComposeRule()

    private val taps = mutableListOf<String>()
    private var finished by mutableStateOf(false)

    private fun show(width: Int = 844, height: Int = 390, next: Boolean = true) = compose.setContent {
        MaterialTheme {
            Box(Modifier.size(width.dp, height.dp)) {
                CinemaPickUpOverlay(
                    title = "The Last Harbour",
                    titleLogo = null,
                    showTitleLogo = false,
                    detailsLine = "S2E3 · Low Tide",
                    timeLeft = "28m left",
                    positionMs = 1_458_000L,
                    finished = finished,
                    onCarryOn = { taps += "carry on" },
                    onRestart = { taps += "restart" },
                    onNextEpisode = if (next) ({ taps += "next" }) else null,
                    onDismiss = { taps += "dismiss" },
                )
            }
        }
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun waitForGuard() {
        // The question has to be on screen before the clock moves on.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(PausedQuestionGuardMs * 2)
        compose.waitForIdle()
    }

    @Test
    fun carryingOnTakesOneTap() {
        show()
        button("Carry on").performClick()
        assertEquals(listOf("carry on"), taps)
    }

    @Test
    fun startingAgainAsksFirst() {
        show()
        button("Start again").performClick()
        compose.onNodeWithText("Start from the beginning?").assertExists()
        waitForGuard()
        button("Keep my place").performClick()
        button("Carry on").assertExists()
        assertTrue(taps.isEmpty())

        button("Start again").performClick()
        waitForGuard()
        button("Start again").performClick()
        assertEquals(listOf("restart"), taps)
    }

    @Test
    fun aQuickDoubleTapDoesNotAnswerTheQuestion() {
        compose.mainClock.autoAdvance = false
        show()
        compose.mainClock.advanceTimeByFrame()
        button("Next Episode").performClick()
        compose.mainClock.advanceTimeBy(150)
        button("Next Episode").performClick()
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithText("Play the next episode now?").assertExists()
        assertTrue(taps.isEmpty())
        compose.mainClock.advanceTimeBy(PausedQuestionGuardMs)
        button("Next Episode").performClick()
        assertEquals(listOf("next"), taps)
    }

    @Test
    fun aFinishedFilmDoesNotAsk() {
        finished = true
        show()
        button("Next Episode").performClick()
        button("Start again").performClick()
        assertEquals(listOf("next", "restart"), taps)
    }

    @Test
    fun aTapBesideTakesTheQuestionAwayBeforeTheScreen() {
        show(next = false)
        button("Next Episode").assertDoesNotExist()
        button("Start again").performClick()
        compose.onRoot().performTouchInput { click(Offset(700f, 60f)) }
        button("Carry on").assertExists()
        assertTrue(taps.isEmpty())
        compose.onRoot().performTouchInput { click(Offset(700f, 60f)) }
        assertEquals(listOf("dismiss"), taps)
    }

    @Test
    fun theButtonsStayOnANarrowScreen() {
        show(width = 360, height = 780)
        for (label in listOf("Carry on", "Start again", "Next Episode")) {
            val bounds = button(label).getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= 360.dp && bounds.bottom <= 780.dp, "$label $bounds")
        }
    }

    @Test
    fun startingAgainIsFreeInTheFirstSeconds() {
        assertEquals(false, pausedRestartNeedsQuestion(20_000L, finished = false))
        assertEquals(true, pausedRestartNeedsQuestion(60_000L, finished = false))
        assertEquals(false, pausedRestartNeedsQuestion(60_000L, finished = true))
    }
}
