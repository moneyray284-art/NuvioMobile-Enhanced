package com.nuvio.app.core.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w400dp-h300dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KineticIgniteTest {
    @get:Rule val compose = createComposeRule()

    private var taps by mutableIntStateOf(0)
    private var lit by mutableStateOf(true)

    private fun show(theme: AppTheme, tapLights: Boolean = true, selectOnTap: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(Modifier.testTag("button").background(Color.Black)) {
                Box(
                    Modifier
                        .size(200.dp, 48.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .kineticIgnite(
                            enabled = theme.isKineticTheme,
                            lit = lit,
                            palette = ThemeColors.getColorPalette(theme),
                            triggerKey = taps,
                            shape = CircleShape,
                            skipInitialTrigger = true,
                        )
                        .clickable(interactionSource = null, indication = null) {
                            if (tapLights) taps++
                            if (selectOnTap) lit = true
                        },
                )
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun tap(x: Float, y: Float) {
        compose.onNodeWithTag("button").performTouchInput { click(Offset(x, y)) }
        compose.waitForIdle()
    }

    private fun picture(): PixelMap = compose.onNodeWithTag("button").captureToImage().toPixelMap()

    private fun PixelMap.light(x: Int, y: Int): Float = this[x, y].let { it.red + it.green + it.blue }

    private fun PixelMap.isDark(): Boolean =
        (0 until width step 2).all { x -> (0 until height step 2).all { y -> light(x, y) < 0.05f } }

    @Test
    fun `the light starts where the finger lands and meets on the far side`() {
        show(AppTheme.CRIMSON_CARBON)
        assertTrue(picture().isDark(), "nothing shows before a tap")

        tap(x = 50f, y = 44f)
        compose.mainClock.advanceTimeBy(130)
        val early = picture()
        assertTrue(early.light(50, 46) > 0.5f, "lit under the finger")
        assertTrue(early.light(150, 1) < 0.05f, "the far side is still dark")

        compose.mainClock.advanceTimeBy(370)
        assertTrue(picture().light(150, 1) > 0.5f, "the ends reach the far side")

        compose.mainClock.advanceTimeBy(600)
        assertTrue(picture().isDark(), "nothing is left afterwards")
    }

    @Test
    fun `a tap on the other side starts on the other side`() {
        show(AppTheme.LIQUID_CHROME)
        tap(x = 150f, y = 4f)
        compose.mainClock.advanceTimeBy(130)
        val early = picture()
        assertTrue(early.light(150, 1) > 0.5f)
        assertTrue(early.light(50, 46) < 0.05f)
    }

    @Test
    fun `every other theme stays as it is`() {
        val others = AppTheme.entries.filterNot { it.isKineticTheme }
        var theme by mutableStateOf(others.first())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Box(
                Modifier.testTag("button").size(200.dp, 48.dp).background(Color.Black)
                    .kineticIgnite(theme.isKineticTheme, ThemeColors.getColorPalette(theme), taps),
            )
        }
        others.forEach {
            compose.runOnIdle {
                theme = it
                taps++
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(130)
            assertTrue(picture().isDark(), it.name)
        }
    }

    @Test
    fun `the tap that turns something on is where its light starts`() {
        lit = false
        show(AppTheme.RACING_EMERALD, tapLights = false, selectOnTap = true)
        tap(x = 150f, y = 4f)
        compose.mainClock.advanceTimeBy(100)
        assertTrue(picture().isDark(), "not before it is asked for")
        compose.runOnIdle { taps++ }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(150)
        assertTrue(picture().light(150, 1) > 0.5f)
        assertTrue(picture().light(50, 46) < 0.05f)
    }

    @Test
    fun `the light sits on the chip and not on the room around it`() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme(appTheme = AppTheme.CRIMSON_CARBON) {
                Box(Modifier.testTag("button").background(Color.Black)) { Chip("Season 1", selected = true, onClick = {}) }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val rest = picture()
        val top = (0 until rest.height).first { rest.light(rest.width / 2, it) > 0.2f }
        assertTrue(top >= 4, "the chip is smaller than its room: $top")
        assertEquals(48, rest.height)

        tap(x = rest.width / 2f, y = 24f)
        compose.mainClock.advanceTimeBy(400)
        val lit = picture()
        for (y in 0 until top - 1) for (x in 0 until lit.width) {
            assertTrue(lit.light(x, y) < 0.05f, "light outside the chip at $x, $y")
        }
        val inside = (top until 48 - top).sumOf { y -> (0 until lit.width).count { x -> lit[x, y] != rest[x, y] } }
        assertTrue(inside > 100, "the chip itself is lit: $inside")
    }

    @Test
    fun `what is switched off does not light up`() {
        lit = false
        show(AppTheme.MIDNIGHT_SAPPHIRE)
        tap(x = 50f, y = 44f)
        compose.mainClock.advanceTimeBy(130)
        assertTrue(picture().isDark())
        assertEquals(1, taps, "the button itself still works")
    }

    @Test
    fun `the light opens evenly and is gone at the end`() {
        assertEquals(0f, kineticIgniteFrame(0f).lit)
        assertEquals(1f, kineticIgniteFrame(0.62f).lit)
        val reach = (0..62).map { kineticIgniteFrame(it / 100f).lit }
        assertEquals(reach.sorted(), reach)
        val end = kineticIgniteFrame(1f)
        assertEquals(0f, end.edgeAlpha, 0.001f)
        assertEquals(0f, end.touchGlowAlpha, 0.001f)
        assertEquals(0f, end.meetingGlowAlpha, 0.001f)
        assertFalse(end.tipsVisible)
        assertTrue((kineticIgniteRestingOrigin(Size(200f, 100f)) - Offset(60f, 90f)).getDistance() < 0.01f)
    }
}
