package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.core.ui.glass.LiquidGlassSettings
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.glass.NativeGlassSurfaceHost
import com.nuvio.app.features.player.skip.SkipIntroButton
import com.nuvio.app.features.player.skip.SkipInterval
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What Apple's glass is asked for. It draws nothing here, so the film shows as through the clearest glass. */
private class RecordedGlass : NativeGlassSurfaceHost {
    class Region(val bounds: Rect, val tint: Color)

    val regions = mutableMapOf<Int, Region>()
    private var next = 1
    override val isActive = true
    override val providesNativeRim = true
    override val coverAlpha = 0f
    override fun nextRegionId() = next++
    override fun updateRegion(
        id: Int,
        coordinates: LayoutCoordinates,
        density: Density,
        layoutDirection: LayoutDirection,
        shape: Shape,
        tint: Color,
        alpha: Float,
    ) {
        regions[id] = Region(coordinates.boundsInRoot(), tint)
    }
    override fun removeRegion(id: Int) {
        regions.remove(id)
    }
    override fun updateShade(id: Int, coordinates: LayoutCoordinates, density: Density, topAlpha: Float, bottomAlpha: Float, alpha: Float) = Unit
    override fun removeShade(id: Int) = Unit
    override fun setCover(alpha: State<Float>?) = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w874dp-h402dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CinemaClearGlassTest {
    @get:Rule val compose = createComposeRule()

    private val glass = RecordedGlass()
    private var feedback by mutableStateOf<GestureFeedbackState?>(null)

    @After fun resetGlass() {
        LiquidGlassSettings.systemReduceTransparency = false
    }

    private fun show(width: Dp = 874.dp, height: Dp = 402.dp, content: @Composable (PlayerLayoutMetrics) -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme(appTheme = AppTheme.MIDNIGHT_SAPPHIRE) {
                CompositionLocalProvider(LocalNativeGlassSurfaceHost provides glass) {
                    Box(Modifier.testTag("screen").size(width, height).background(Color.White)) {
                        content(PlayerLayoutMetrics.fromWidth(width))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    private fun showControls(width: Dp = 874.dp, height: Dp = 402.dp, skipButtons: Boolean = false) =
        show(width, height) { metrics ->
            TestCinemaControls(
                metrics = metrics,
                showControls = true,
                warnings = emptyList(),
                showGuide = false,
                interrupted = false,
                partyActive = false,
                onGuideDone = {},
                showSkipButtons = skipButtons,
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

    private fun showLocked(width: Dp = 874.dp, height: Dp = 402.dp) = show(width, height) { metrics ->
        CinemaLockedOverlay(
            playbackSnapshot = PlayerPlaybackSnapshot(positionMs = 5_000_000L, durationMs = 9_000_000L),
            displayedPositionMs = 5_000_000L,
            metrics = metrics,
            horizontalSafePadding = 0.dp,
            showRemainingTime = true,
            onUnlock = {},
        )
    }

    private fun assertClear(what: String, tint: Color) = assertEquals(PlayerGlassSurfaceTint, tint, what)

    private fun set(icon: GestureFeedbackIcon, level: Float) {
        compose.runOnUiThread {
            feedback = GestureFeedbackState(messageArgs = listOf("${(level * 100).toInt()}%"), icon = icon, level = level)
            Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(900)
    }

    private fun pixels(): PixelMap = compose.onNodeWithTag("screen").captureToImage().toPixelMap()
    private fun SemanticsNodeInteraction.glass() = getUnclippedBoundsInRoot().let { place ->
        val x = (place.left + place.right).value / 2
        val y = (place.top + place.bottom).value / 2
        glass.regions.values.single { x in it.bounds.left..it.bounds.right && y in it.bounds.top..it.bounds.bottom }
    }

    private fun lock() = compose.onNodeWithContentDescription("Lock player controls").glass()

    @Test
    fun pauseAndTheBarsAreTheSameClearGlassAsTheOtherButtons() {
        showControls()
        val clear = lock().tint
        assertTrue(clear.alpha <= 0.12f, "Apple's glass gets a colour above this: $clear")
        assertEquals(clear, compose.onNodeWithText("Pause").glass().tint)
        set(GestureFeedbackIcon.Volume, 0.4f)
        assertEquals(clear, compose.onNodeWithContentDescription("Volume").glass().tint)
        set(GestureFeedbackIcon.Brightness, 0.4f)
        assertEquals(clear, compose.onNodeWithContentDescription("Brightness").glass().tint)
    }

    @Test
    fun betweenTheSkipButtonsPauseIsNotPaintedEither() {
        showControls(skipButtons = true)
        assertClear("the capsule", compose.onNodeWithText("Pause").glass().tint)
        val word = compose.onNodeWithText("Pause").getUnclippedBoundsInRoot()
        val image = pixels()
        val y = ((word.top + word.bottom) / 2).value.toInt()
        // Just inside and just outside of where the painted button ended.
        val inside = image[(word.right + 6.dp).value.toInt(), y].luminance()
        val outside = image[(word.right + 16.dp).value.toInt(), y].luminance()
        assertEquals(outside, inside, 0.01f)
    }

    @Test
    fun theLockedPlayerHasTwoPiecesOfClearGlass() {
        showLocked()
        assertEquals(2, glass.regions.size)
        glass.regions.values.forEach { assertClear("${it.bounds}", it.tint) }
        val (button, line) = glass.regions.values.sortedBy { it.bounds.left }
        assertTrue(line.bounds.left - button.bounds.right > 12f, "they would join: ${button.bounds} ${line.bounds}")
        assertEquals(button.bounds.height, line.bounds.height)
    }

    @Test
    @Config(qualifiers = "w320dp-h693dp-port-mdpi")
    fun theLockedPlayerFitsOnAZoomedPhoneHeldUpright() {
        showLocked(width = 320.dp, height = 693.dp)
        val (button, line) = glass.regions.values.sortedBy { it.bounds.left }
        val time = compose.onNodeWithText("-1:06:40").getUnclippedBoundsInRoot()
        assertTrue(time.right.value <= line.bounds.right && line.bounds.right <= 320f, "$time ${line.bounds}")
        assertTrue(time.left.value - line.bounds.left > 40f, "room for the time line: $time ${line.bounds}")
        assertTrue(button.bounds.left >= 0f)
    }

    @Test
    fun theButtonsOfTheLeftPausedPlayerAreClear() {
        show {
            CinemaPickUpOverlay(
                title = "Low Water",
                titleLogo = null,
                showTitleLogo = false,
                detailsLine = "",
                timeLeft = "",
                positionMs = 600_000L,
                finished = false,
                onCarryOn = {},
                onRestart = {},
                onNextEpisode = {},
                onDismiss = {},
            )
        }
        assertEquals(3, glass.regions.size)
        glass.regions.values.forEach { assertClear("${it.bounds}", it.tint) }
    }

    private fun showSkipIntro(clear: Boolean) = show {
        SkipIntroButton(
            interval = SkipInterval(startTime = 10.0, endTime = 90.0, type = "intro", provider = "test"),
            dismissed = false,
            controlsVisible = true,
            onSkip = {},
            onDismiss = {},
            clearGlass = clear,
        )
    }

    @Test
    fun skipIntroIsClearAndStillReadable() {
        showSkipIntro(clear = true)
        assertClear("skip intro", glass.regions.values.single().tint)
        val word = compose.onNodeWithText("Skip Intro", ignoreCase = true).getUnclippedBoundsInRoot()
        val image = pixels()
        val darkest = (word.top.value.toInt()..word.bottom.value.toInt()).minOf { y ->
            (word.left.value.toInt()..word.right.value.toInt()).minOf { x -> image[x, y].luminance() }
        }
        assertTrue(1.05f / (darkest + 0.05f) > 4.5f, "$darkest")
    }

    @Test
    fun outsideCinemaSkipIntroStaysDark() {
        showSkipIntro(clear = false)
        assertTrue(glass.regions.values.single().tint.alpha > 0.5f)
    }

    private fun assertBarsKeepTheirDistance() {
        for ((icon, name) in listOf(GestureFeedbackIcon.Volume to "Volume", GestureFeedbackIcon.Brightness to "Brightness")) {
            set(icon, 0.4f)
            val bar = compose.onNodeWithContentDescription(name).glass()
            for (other in glass.regions.values.filter { it !== bar }) {
                val x = maxOf(bar.bounds.left - other.bounds.right, other.bounds.left - bar.bounds.right, 0f)
                val y = maxOf(bar.bounds.top - other.bounds.bottom, other.bounds.top - bar.bounds.bottom, 0f)
                assertTrue(maxOf(x, y) > 12f, "$name would join with ${other.bounds}: ${bar.bounds}")
            }
        }
    }

    @Test
    fun theBarsNeverJoinWithAnotherButton() {
        showControls()
        assertBarsKeepTheirDistance()
    }

    @Test
    @Config(qualifiers = "w693dp-h320dp-land-mdpi")
    fun theyDoNotJoinOnAZoomedPhoneEither() {
        showControls(width = 693.dp, height = 320.dp)
        assertBarsKeepTheirDistance()
    }

    @Test
    @Config(qualifiers = "w320dp-h693dp-port-mdpi")
    fun orOnAZoomedPhoneHeldUpright() {
        showControls(width = 320.dp, height = 693.dp)
        assertBarsKeepTheirDistance()
    }

    @Test
    fun theNumberAndTheIconStandOutOnAWhiteFilm() {
        showControls()
        for ((icon, name) in listOf(GestureFeedbackIcon.Volume to "Volume", GestureFeedbackIcon.Brightness to "Brightness")) {
            set(icon, 0f)
            val bar = compose.onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
            val image = pixels()
            val middle = ((bar.left + bar.right) / 2).value.toInt()
            fun darkest(top: Dp, bottom: Dp) = (top.value.toInt()..bottom.value.toInt()).minOf { y ->
                (middle - 14..middle + 14).minOf { x -> image[x, y].luminance() }
            }
            val number = darkest(bar.top + 9.dp, bar.top + 25.dp)
            val sign = darkest(bar.bottom - 34.dp, bar.bottom - 12.dp)
            assertTrue(1.05f / (number + 0.05f) > 4.5f, "$name number: $number")
            assertTrue(1.05f / (sign + 0.05f) > 3f, "$name icon: $sign")
            // The rest of the glass stays as clear as it is.
            assertTrue(image[middle, ((bar.top + bar.bottom) / 2).value.toInt()].luminance() > 0.97f)
        }
    }

    @Test
    fun onlyTheColouredPartHasALineOfOurs() {
        showControls()
        set(GestureFeedbackIcon.Volume, 0.4f)
        val bar = compose.onNodeWithContentDescription("Volume").getUnclippedBoundsInRoot()
        val image = pixels()
        val x = bar.left.value.toInt()
        val low = (bar.bottom - 32.dp).value.toInt()
        val lowLine = image[x, low].luminance()
        assertTrue(lowLine > image[x + 5, low].luminance() + 0.03f, "on the colour: $lowLine")
        assertEquals(1f, image[x, ((bar.top + bar.bottom) / 2).value.toInt() - 5].luminance(), 0.02f)
    }

    @Test
    fun withReduceTransparencyTheBarIsDarkAgain() {
        LiquidGlassSettings.systemReduceTransparency = true
        showControls()
        set(GestureFeedbackIcon.Volume, 0.1f)
        val bar = compose.onNodeWithContentDescription("Volume").getUnclippedBoundsInRoot()
        val color = pixels()[bar.left.value.toInt() + 6, ((bar.top + bar.bottom) / 2).value.toInt()]
        assertTrue(color.luminance() < 0.2f, "$color")
    }
}
