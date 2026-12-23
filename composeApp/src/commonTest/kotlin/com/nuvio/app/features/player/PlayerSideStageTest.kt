package com.nuvio.app.features.player

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSideStageTest {

    private val wide = 16f / 9f

    private fun sideways(width: Dp, height: Dp, aspect: Float = wide, safe: Dp = 59.dp) =
        sideStageLayout(width, height, safeStart = safe, safeEnd = safe, safeTop = 0.dp, safeBottom = 21.dp, videoAspectRatio = aspect)

    private fun upright(width: Dp, height: Dp, aspect: Float = wide) =
        sideStageLayout(width, height, safeStart = 0.dp, safeEnd = 0.dp, safeTop = 59.dp, safeBottom = 34.dp, videoAspectRatio = aspect)

    private fun SideStageLayout.assertFits(width: Dp, height: Dp) {
        listOf(video, info, panel).forEach { rect ->
            assertTrue(rect.x >= 0.dp && rect.y >= 0.dp, "$rect")
            assertTrue(rect.x + rect.width <= width + 0.01.dp && rect.y + rect.height <= height + 0.01.dp, "$rect")
        }
        assertTrue(info.y >= video.y + video.height, "the title lies over the film")
    }

    @Test
    fun `sideways on iPhones the film and the panel sit next to each other`() {
        listOf(844.dp to 390.dp, 852.dp to 393.dp, 874.dp to 402.dp, 932.dp to 430.dp, 956.dp to 440.dp).forEach { (w, h) ->
            listOf(4f / 3f, wide, 2.39f).forEach { aspect ->
                val layout = assertNotNull(sideways(w, h, aspect), "$w x $h, $aspect")
                layout.assertFits(w, h)
                assertTrue(layout.panel.x >= layout.video.x + layout.video.width)
                assertTrue(abs(layout.video.width / layout.video.height - aspect) < 0.01f)
            }
        }
    }

    @Test
    fun `upright the panel sits below the film and the title`() {
        listOf(390.dp to 844.dp, 440.dp to 956.dp, 834.dp to 1194.dp).forEach { (w, h) ->
            listOf(4f / 3f, wide, 2.39f).forEach { aspect ->
                val layout = assertNotNull(upright(w, h, aspect), "$w x $h, $aspect")
                layout.assertFits(w, h)
                assertTrue(layout.panel.y >= layout.info.y + layout.info.height)
            }
        }
    }

    @Test
    fun `an unknown video size counts as widescreen`() {
        assertEquals(sideways(844.dp, 390.dp, wide), sideways(844.dp, 390.dp, 0f))
    }

    @Test
    fun `a small phone without a notch still fits`() {
        assertNotNull(sideways(667.dp, 375.dp, safe = 0.dp)).assertFits(667.dp, 375.dp)
    }

    @Test
    fun `without enough room the panel stays over the film`() {
        assertNull(sideways(480.dp, 320.dp))
        assertNull(upright(320.dp, 480.dp))
        assertNull(sideways(1.dp, 1.dp))
    }
}
