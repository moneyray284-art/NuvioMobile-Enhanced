package com.nuvio.app.features.player.skip

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w400dp-h300dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KineticFuseTest {
    @get:Rule val compose = createComposeRule()

    private val intro = SkipInterval(startTime = 10.0, endTime = 100.0, type = "intro", provider = "test")
    private var at by mutableStateOf(playback(10_000L))

    private fun playback(positionMs: Long) =
        SkipButtonPlayback(positionMs, durationMs = 2_000_000L, isPlaying = false, speed = 1f)

    private fun moveTo(positionMs: Long) {
        compose.runOnIdle { at = playback(positionMs) }
        compose.waitForIdle()
    }

    private fun show(theme: AppTheme, cinema: Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme(appTheme = theme) {
                Box(Modifier.testTag("screen").size(200.dp, 80.dp).background(Color.Black), Alignment.Center) {
                    SkipIntroButton(
                        interval = intro,
                        dismissed = false,
                        controlsVisible = false,
                        onSkip = {},
                        onDismiss = {},
                        keepVisibleWhenHudHidden = cinema,
                        glassEnabled = false,
                        playback = { at }.takeIf { cinema },
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
    }

    private fun picture(): PixelMap = compose.onNodeWithTag("screen").captureToImage().toPixelMap()

    /** Pixels of the red of Crimson Carbon, left and right of the middle, away from the icon and the words. */
    private fun PixelMap.redEdge(): Pair<Int, Int> {
        var left = 0
        var right = 0
        for (x in 0 until width) for (y in 0 until height) {
            val c = this[x, y]
            if (c.red > 0.8f && c.green < 0.45f && c.blue < 0.6f && (y < 24 || y > 56)) {
                if (x < width / 2) left++ else right++
            }
        }
        return left to right
    }

    @Test
    fun `in Cinema the fuse follows the intro`() {
        show(AppTheme.CRIMSON_CARBON, cinema = true)
        val (left, right) = picture().redEdge()
        assertTrue(left > 40 && right > 40, "lit all round at the start: $left $right")

        moveTo(55_000L)
        compose.mainClock.advanceTimeBy(100)
        val half = picture().redEdge()
        assertTrue(half.first > 40, "the left half still burns: $half")
        assertTrue(half.second < right / 4, "the right half is gone: $half")

        moveTo(20_000L)
        compose.mainClock.advanceTimeBy(100)
        assertTrue(picture().redEdge().second > half.second, "going back in the film lights it again")
    }

    @Test
    fun `in Cinema the button stays for the whole intro`() {
        show(AppTheme.CRIMSON_CARBON, cinema = true)
        compose.mainClock.advanceTimeBy(20_000)
        compose.onNodeWithText("Skip Intro", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun `the other players burn it in ten seconds`() {
        show(AppTheme.CRIMSON_CARBON, cinema = false)
        assertTrue(picture().redEdge().first > 40)
        compose.mainClock.advanceTimeBy(6_000)
        val later = picture().redEdge()
        assertTrue(later.first > 10 && later.second < 5, "$later")
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Skip Intro", ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun `a normal theme in Cinema has no countdown`() {
        show(AppTheme.SCARLET_CINEMA, cinema = true)
        val before = picture()
        moveTo(55_000L)
        compose.mainClock.advanceTimeBy(300)
        val after = picture()
        for (x in 0 until before.width) for (y in 0 until before.height) assertEquals(before[x, y], after[x, y])
        assertEquals(0 to 0, after.redEdge())
    }

    @Test
    fun `a normal theme keeps its thin line in the other players`() {
        show(AppTheme.SCARLET_CINEMA, cinema = false)
        compose.mainClock.advanceTimeBy(5_000)
        val picture = picture()
        assertEquals(0 to 0, picture.redEdge())
        val lineRows = (0 until picture.height).count { y -> (75..95).all { x -> picture[x, y].red > 0.8f } }
        assertTrue(lineRows in 1..3, "rows $lineRows")
    }

    @Test
    fun `progress needs a real end`() {
        assertEquals(0f, skipIntervalProgress(intro, 5_000L, 0L))
        assertEquals(0.5f, skipIntervalProgress(intro, 55_000L, 0L))
        assertEquals(1f, skipIntervalProgress(intro, 500_000L, 0L))
        assertNull(skipIntervalProgress(intro.copy(endTime = 10.0), 20_000L, 0L))
        assertNull(skipIntervalProgress(intro.copy(endTime = Double.MAX_VALUE), 20_000L, 0L))
        assertNull(skipIntervalProgress(intro.copy(endTime = Double.NaN), 20_000L, 0L))
        val open = skipIntervalProgress(intro.copy(endTime = Double.MAX_VALUE), 60_000L, 110_000L)!!
        assertTrue(abs(open - 0.5f) < 0.001f, "an open end is the end of the film")
    }

    @Test
    fun `it never steps faster than it has to`() {
        assertEquals(250L, fuseStepMs(90_000L))
        assertEquals(55L, fuseStepMs(20_000L))
        assertEquals(33L, fuseStepMs(1_000L))
    }
}
