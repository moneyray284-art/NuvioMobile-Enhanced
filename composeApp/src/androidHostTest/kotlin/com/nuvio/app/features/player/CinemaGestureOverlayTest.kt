package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The pop-ups together with the real Cinema controls. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w874dp-h402dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaGestureOverlayTest {
    @get:Rule val compose = createComposeRule()

    private var feedback by mutableStateOf<GestureFeedbackState?>(null)
    private var controls by mutableStateOf(true)
    private var guide by mutableStateOf(false)
    private var party by mutableStateOf(false)
    private var onScreen by mutableStateOf(true)
    private var completed = 0

    private val warnings = listOf(
        ParentalWarning("Violence", "Severe", 3),
        ParentalWarning("Profanity", "Moderate", 2),
        ParentalWarning("Frightening", "Moderate", 2),
        ParentalWarning("Nudity", "Mild", 1),
        ParentalWarning("Alcohol/Drugs", "Mild", 1),
    )

    private fun show(
        theme: AppTheme = AppTheme.WHITE,
        film: Color = Color.Black,
        width: Dp = 874.dp,
        height: Dp = 402.dp,
        glass: Boolean = true,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme(appTheme = theme) {
                CompositionLocalProvider(LocalPlayerControlGlassEnabled provides glass) {
                    val metrics = PlayerLayoutMetrics.fromWidth(width)
                    Box(Modifier.testTag("screen").size(width, height).background(film)) {
                        CinemaSkipGlow(feedback, Modifier.fillMaxSize())
                        if (onScreen) TestCinemaControls(
                            metrics = metrics,
                            showControls = controls,
                            warnings = warnings,
                            showGuide = guide,
                            interrupted = advisoryMakesWay(feedback, party),
                            partyActive = party,
                            onGuideDone = {
                                completed++
                                guide = false
                            },
                        )
                        PlayerGestureOverlay(
                            currentFeedback = feedback,
                            renderedFeedback = null,
                            useLegacyLayout = false,
                            horizontalSafePadding = 0.dp,
                            horizontalPadding = metrics.horizontalPadding,
                            cinemaLayout = true,
                            metrics = metrics,
                        )
                    }
                }
            }
        }
        advance(400)
    }

    /** With a clock that stands still, nobody else passes on what was changed. */
    private fun change(block: () -> Unit) {
        compose.runOnUiThread {
            block()
            Snapshot.sendApplyNotifications()
        }
    }

    private fun advance(ms: Long) = compose.mainClock.advanceTimeBy(ms)

    private fun set(next: GestureFeedbackState?) {
        change { feedback = next }
        advance(300)
    }

    private fun startGuide() {
        change { guide = true }
        advance(1_200)
    }

    private fun pixels(): PixelMap = compose.onNodeWithTag("screen").captureToImage().toPixelMap()

    private fun SemanticsNodeInteraction.bounds(): DpRect = getUnclippedBoundsInRoot()

    private fun assertApart(what: String, a: DpRect, b: DpRect) = assertTrue(
        a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top,
        "$what touch: $a and $b",
    )

    private fun volume(level: Float, text: String = "${(level * 100).toInt()}%", danger: Boolean = false) =
        GestureFeedbackState(messageArgs = listOf(text), icon = GestureFeedbackIcon.Volume, level = level, isDanger = danger)

    private fun brightness(level: Float) = volume(level).copy(icon = GestureFeedbackIcon.Brightness)
    private fun skip(forward: Boolean, seconds: Long = 10, repeat: Int = 1) = GestureFeedbackState(
        message = (if (forward) "+" else "-") + "${seconds}s",
        icon = if (forward) GestureFeedbackIcon.SeekForward else GestureFeedbackIcon.SeekBackward,
        skipSeconds = seconds,
        repeat = repeat,
    )

    private val held = GestureFeedbackState(message = "2x", icon = GestureFeedbackIcon.Speed, isHeld = true)
    private fun logo() = compose.onNodeWithText(TestTitle).bounds()
    private fun lock() = compose.onNodeWithContentDescription("Lock player controls").bounds()

    @Test
    fun nothingTouchesTheLogoOrTheButtons() {
        show()
        set(volume(0.6f))
        val volume = compose.onNodeWithContentDescription("Volume").assertIsDisplayed().bounds()
        assertTrue(volume.bottom <= logo().top - 8.dp, "volume $volume, logo ${logo()}")
        assertTrue(volume.left < 437.dp)
        set(brightness(0.6f))
        val brightness = compose.onNodeWithContentDescription("Brightness").assertIsDisplayed().bounds()
        assertTrue(brightness.top >= lock().bottom, "brightness $brightness, lock ${lock()}")
        assertTrue(brightness.left > 437.dp)
        set(skip(forward = false))
        val back = compose.onNodeWithContentDescription("-10s").bounds()
        assertTrue(back.bottom <= logo().top, "skip $back, logo ${logo()}")
        set(held)
        val speed = compose.onNodeWithText("2x").assertIsDisplayed().bounds()
        assertApart("2x and the lock button", speed, lock())
        assertApart("2x and the logo", speed, logo())
    }

    @Test
    fun theAdvisoryKeepsClearOfEverythingAroundIt() {
        show()
        startGuide()
        val words = warnings.map { compose.onNodeWithContentDescription("${it.label}: ${it.severity}").assertIsDisplayed().bounds() }
        val ends = compose.onNodeWithText("Ends at", substring = true).bounds()
        words.forEach { word ->
            assertApart("a warning and the end time", word, ends)
            assertApart("a warning and the logo", word, logo())
        }
        set(volume(0.6f))
        val bar = compose.onNodeWithContentDescription("Volume").bounds()
        words.forEach { assertApart("a warning and the volume bar", it, bar) }
        assertEquals(0, completed, "the volume bar does not end it")
    }

    @Test
    fun theAdvisoryLeavesForTwoTimesSpeed() {
        show()
        startGuide()
        set(held)
        assertEquals(1, completed)
        compose.onNodeWithContentDescription("Violence: Severe").assertDoesNotExist()
        compose.onNodeWithText("2x").assertIsDisplayed()
    }

    @Test
    fun anAdvisoryThatHasNotStartedWaits() {
        show()
        set(held)
        startGuide()
        compose.onNodeWithContentDescription("Violence: Severe").assertDoesNotExist()
        assertEquals(0, completed)
        set(null)
        advance(1_000)
        compose.onNodeWithContentDescription("Violence: Severe").assertIsDisplayed()
    }

    @Test
    fun theAdvisoryEndsByItselfOnce() {
        show()
        startGuide()
        advance(6_500)
        assertEquals(1, completed)
        compose.onNodeWithContentDescription("Violence: Severe").assertDoesNotExist()
        advance(8_000)
        assertEquals(1, completed)
    }

    @Test
    fun aPanelEndsTheAdvisoryAndItDoesNotStartAgain() {
        show()
        startGuide()
        change { onScreen = false }
        advance(400)
        assertEquals(1, completed)
        change { onScreen = true }
        advance(1_500)
        compose.onNodeWithContentDescription("Violence: Severe").assertDoesNotExist()
        assertEquals(1, completed)
    }

    @Test
    fun inAPartyItLeavesTheMiddleToTheMembers() {
        party = true
        show()
        startGuide()
        val first = compose.onNodeWithContentDescription("Violence: Severe").bounds()
        assertTrue(first.top >= lock().bottom, "$first")
    }

    @Test
    fun theTopIsDarkBehindTheWordsOnAWhiteFilm() {
        controls = false
        show(film = Color.White)
        val before = pixels()
        startGuide()
        val after = pixels()
        val word = compose.onNodeWithContentDescription("Violence: Severe").bounds()
        val y = ((word.top + word.bottom) / 2).value.toInt()
        assertTrue(before[600, y].luminance() > 0.98f)
        assertTrue(after[600, y].luminance() < 0.32f, "behind the words: ${after[600, y].luminance()}")
        assertTrue(after[600, 170].luminance() > 0.98f, "nothing further down")
        assertTrue(abs(after[10, y].luminance() - after[860, y].luminance()) < 0.02f, "it has no edge")
    }

    @Test
    fun twoTimesSpeedAndSkippingHaveNothingBehindThem() {
        controls = false
        show(film = Color.White)
        val before = pixels()
        set(held)
        val speed = pixels()
        for (x in listOf(300, 560)) assertEquals(before[x, 60], speed[x, 60], "beside 2x at $x")
        set(skip(forward = true))
        advance(300)
        val skipping = pixels()
        assertTrue(skipping[870, 201].luminance() < 0.95f, "light at the side")
        assertEquals(before[437, 201], skipping[437, 201], "none in the middle")
        assertEquals(before[10, 201], skipping[10, 201], "none on the other side")
        var last = skipping[873, 201].luminance()
        for (x in 872 downTo 540) {
            val next = skipping[x, 201].luminance()
            assertTrue(abs(next - last) < 0.03f, "an edge at $x: $last to $next")
            last = next
        }
        set(null)
        advance(500)
        assertEquals(before[870, 201], pixels()[870, 201], "gone afterwards")
    }

    @Test
    fun theBarFillsWithTheThemeOnKineticThemesOnly() {
        show(theme = AppTheme.CRIMSON_CARBON)
        set(volume(0.5f))
        val bar = compose.onNodeWithContentDescription("Volume").bounds()
        val x = bar.left.value.toInt() + 6
        val image = pixels()
        val low = image[x, (bar.bottom - 34.dp).value.toInt()]
        val high = image[x, (bar.top + 34.dp).value.toInt()]
        assertTrue(low.red > 0.4f && low.red > low.green * 2.5f, "filled: $low")
        assertTrue(high.red < 0.3f, "empty: $high")
    }

    @Test
    fun theBarIsWhiteOnOtherThemes() {
        show(theme = AppTheme.ARCTIC_BLUE)
        set(volume(1f))
        val bar = compose.onNodeWithContentDescription("Volume").bounds()
        val color = pixels()[bar.left.value.toInt() + 6, ((bar.top + bar.bottom) / 2).value.toInt()]
        assertTrue(color.luminance() > 0.6f, "$color")
    }

    @Test
    fun withoutGlassTheBarStillHasABackground() {
        controls = false
        show(film = Color.White, glass = false)
        set(volume(0.1f))
        val bar = compose.onNodeWithContentDescription("Volume").bounds()
        val color = pixels()[bar.left.value.toInt() + 6, ((bar.top + bar.bottom) / 2).value.toInt()]
        assertTrue(color.luminance() < 0.2f, "$color")
    }

    @Test
    @Config(qualifiers = "w402dp-h874dp-port-mdpi")
    fun onAnUprightPhoneEverythingFitsToo() {
        show(width = 402.dp, height = 874.dp)
        startGuide()
        val words = warnings.map { compose.onNodeWithContentDescription("${it.label}: ${it.severity}").bounds() }
        words.forEach {
            assertTrue(it.left >= 0.dp && it.right <= 402.dp, "$it")
            assertApart("a warning and the lock button", it, lock())
        }
        assertTrue(words.map { it.top }.distinct().size in 2..3, "rows: ${words.map { it.top }}")
        set(volume(0.6f))
        val bar = compose.onNodeWithContentDescription("Volume").bounds()
        words.forEach { assertApart("a warning and the volume bar", it, bar) }
        assertTrue(bar.bottom <= logo().top)
        set(held)
        assertApart("2x and the lock button", compose.onNodeWithText("2x").bounds(), lock())
        assertFalse(guide)
    }

    @Test
    fun aLongMessageStaysOnTheScreen() {
        show(width = 402.dp, height = 402.dp)
        set(GestureFeedbackState(message = "Playback failed, switching automatically to the other video player"))
        val text = compose.onNodeWithText("Playback failed", substring = true).assertIsDisplayed().bounds()
        assertTrue(text.left >= 0.dp && text.right <= 402.dp, "$text")
    }

    /** How bright the edge of the bar is after the finger went through [percents] and then stayed. */
    private fun edgeAfter(percents: IntRange): Float {
        percents.forEach { percent ->
            change { feedback = volume(percent / 100f) }
            advance(32)
        }
        advance(1_000)
        val bar = compose.onNodeWithContentDescription("Volume").bounds()
        val y = ((bar.top.value + bar.bottom.value) / 2 - 20).toInt()
        val x = bar.left.value.toInt()
        val shown = pixels()
        return (x..x + 1).maxOf { shown[it, y].luminance() }
    }

    @Test
    fun theFlashOfTheEdgeEndsAlsoWhenTheFingerMovesOn() {
        show(theme = AppTheme.MIDNIGHT_SAPPHIRE, glass = false)
        val atRest = edgeAfter(40..42)
        assertEquals(atRest, edgeAfter(48..52), 0.02f)
    }
}
