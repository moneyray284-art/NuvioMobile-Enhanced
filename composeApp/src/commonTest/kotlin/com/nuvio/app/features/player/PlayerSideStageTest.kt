package com.nuvio.app.features.player

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSideStageTest {
    @Test
    fun aZoomedFilmKeepsTheShapeOfTheScreen() {
        assertTrue(smallFilmKeepsScreenShape(932.dp, 430.dp, PlayerResizeMode.Zoom, 1f))
        assertTrue(smallFilmKeepsScreenShape(932.dp, 430.dp, PlayerResizeMode.Fill, 1f))
        assertTrue(smallFilmKeepsScreenShape(932.dp, 430.dp, PlayerResizeMode.Fit, 1.2f), "zoomed in with two fingers")
        assertFalse(smallFilmKeepsScreenShape(932.dp, 430.dp, PlayerResizeMode.Fit, 1f))
        assertFalse(smallFilmKeepsScreenShape(430.dp, 932.dp, PlayerResizeMode.Zoom, 1f), "upright")

        val stage = assertNotNull(sideStageLayout(932.dp, 430.dp, 59.dp, 59.dp, 0.dp, 21.dp, 932f / 430f))
        assertEquals(932f / 430f, stage.video.width / stage.video.height, 0.001f)
        // So its picture covers the small film and the whole screen without being cut off, both ways.
        val full = SideStageRect(0.dp, 0.dp, 932.dp, 430.dp)
        assertEquals(stage.video.width / full.width, stage.video.height / full.height, 0.001f)
    }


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

    private val saved = PlayerToolbarLayout.Default
        .withPlacement(PlayerToolbarButton.SOURCES, PlayerToolbarPlacement.BAR)
        .withPlacement(PlayerToolbarButton.AUDIO, PlayerToolbarPlacement.BAR)
        .withPlacement(PlayerToolbarButton.RATE, PlayerToolbarPlacement.HIDDEN)

    @Test
    fun `buttons that do not fit go under the three dots`() {
        val fitted = saved.fittedToDock(250.dp) { true }
        assertEquals(saved.visibleButtons.take(5), fitted.visibleButtons)
        assertEquals((saved.visibleButtons.drop(5) + saved.overflowButtons).toSet(), fitted.overflowButtons.toSet())
        assertEquals(listOf(PlayerToolbarButton.RATE), fitted.hiddenButtons)
    }

    @Test
    fun `the button of the open panel is always in the strip`() {
        val layout = saved.withPlacement(PlayerToolbarButton.QUALITY, PlayerToolbarPlacement.OVERFLOW)
        val roomy = layout.fittedToDock(500.dp, PlayerToolbarButton.QUALITY) { true }
        assertEquals((layout.visibleButtons + PlayerToolbarButton.QUALITY).toSet(), roomy.visibleButtons.toSet())
        val tight = layout.fittedToDock(250.dp, PlayerToolbarButton.QUALITY) { true }
        assertEquals((layout.visibleButtons.take(4) + PlayerToolbarButton.QUALITY).toSet(), tight.visibleButtons.toSet())
        assertEquals(5, tight.visibleButtons.size)
        assertEquals(saved.hiddenButtons, saved.fittedToDock(500.dp, PlayerToolbarButton.RATE) { true }.hiddenButtons)
    }

    @Test
    fun `the picture of a chapter is from inside it`() {
        assertEquals(65_000L, chapterPictureMs(60_000L, 120_000L))
        assertEquals(62_000L, chapterPictureMs(60_000L, 64_000L))
        assertEquals(65_000L, chapterPictureMs(60_000L, null))
    }

    @Test
    fun `a button with nothing to do takes no room`() {
        val unavailable = setOf(
            PlayerToolbarButton.NEXT_EPISODE,
            PlayerToolbarButton.LIVE_CHANNELS,
            PlayerToolbarButton.MATCH_DETAILS,
            PlayerToolbarButton.CHAPTERS,
        )
        val movie = saved.fittedToDock(250.dp) { it !in unavailable }
        assertEquals(saved.visibleButtons, movie.visibleButtons)
    }

    @Test
    fun `with room for every button the saved layout is kept`() {
        assertEquals(saved, saved.fittedToDock(500.dp) { true })
        assertEquals(emptyList(), saved.fittedToDock(20.dp) { true }.visibleButtons)
    }

    @Test
    fun `what is about to happen by itself comes before skipping`() {
        fun notice(still: Boolean = false, counting: Boolean = false, offered: Boolean = false, skip: Boolean = false) =
            sideStageNotice(still, counting, offered, skip)

        assertNull(notice())
        assertEquals(SideStageNotice.SKIP, notice(skip = true, offered = true))
        assertEquals(SideStageNotice.NEXT_EPISODE, notice(skip = true, counting = true, offered = true))
        assertEquals(SideStageNotice.NEXT_EPISODE, notice(offered = true))
        assertEquals(SideStageNotice.STILL_WATCHING, notice(still = true, counting = true, skip = true))
    }

    @Test
    fun `the party leaves more of the screen to the film`() {
        listOf(844.dp to 390.dp, 932.dp to 430.dp).forEach { (w, h) ->
            val usual = assertNotNull(sideways(w, h))
            val party = assertNotNull(sideStageLayout(w, h, 59.dp, 59.dp, 0.dp, 21.dp, wide, StagePartyPanelShare))
            party.assertFits(w, h)
            assertTrue(party.video.width > usual.video.width + 40.dp && party.panel.width >= 300.dp, "$party")
        }
    }

    @Test
    fun `the chat stays between the film and the keyboard`() {
        val sideways = assertNotNull(sideways(844.dp, 390.dp))
        val lifted = sideways.aboveKeyboard(390.dp, 200.dp)
        assertEquals(sideways.video, lifted.video)
        assertEquals(sideways.panel.y, lifted.panel.y)
        assertTrue(lifted.panel.y + lifted.panel.height <= 190.dp && lifted.showsInfo)

        listOf(390.dp to 844.dp, 440.dp to 956.dp, 375.dp to 812.dp).forEach { (w, h) ->
            val layout = assertNotNull(upright(w, h))
            val open = layout.aboveKeyboard(h, 336.dp)
            assertTrue(open.panel.y >= open.video.y + open.video.height, "$open")
            assertTrue(open.panel.y + open.panel.height <= h - 336.dp && open.panel.height > 70.dp, "$open")
            assertTrue(!open.showsInfo && layout.showsInfo)
            assertEquals(layout, layout.aboveKeyboard(h, 0.dp))
        }
    }
}
