package com.nuvio.app.features.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.ThemeColors
import com.nuvio.app.core.ui.isKineticTheme
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CinemaPopUpPlacementTest {
    @Test
    fun onAnIPhoneTheBarFillsThePlaceBetweenTheButtonsAndTheLogo() {
        val place = cinemaLevelBarPlacement(containerHeight = 402.dp, topLimit = 72.dp, bottomLimit = 186.dp)
        assertEquals(72.dp, place.top)
        assertEquals(114.dp, place.height)
    }

    @Test
    fun aTallLogoMakesItShorter() {
        val place = cinemaLevelBarPlacement(containerHeight = 402.dp, topLimit = 72.dp, bottomLimit = 160.dp)
        assertEquals(72.dp, place.top)
        assertEquals(88.dp, place.height)
    }

    @Test
    fun withoutRoomItStaysOffTheLogo() {
        val place = cinemaLevelBarPlacement(containerHeight = 320.dp, topLimit = 72.dp, bottomLimit = 110.dp)
        assertEquals(72.dp, place.height)
        assertEquals(110.dp, place.top + place.height)
    }

    @Test
    fun onAnUprightPhoneItSitsALittleAboveTheMiddle() {
        val place = cinemaLevelBarPlacement(containerHeight = 852.dp, topLimit = 110.dp, bottomLimit = 600.dp)
        assertEquals(114.dp, place.height)
        assertEquals(852f * 0.36f, (place.top + place.height / 2).value, 0.5f)
    }

    @Test
    fun itFitsInTheSmallFilm() {
        val place = cinemaLevelBarPlacement(containerHeight = 120.dp, topLimit = 12.dp, bottomLimit = 108.dp)
        assertTrue(place.top >= 12.dp && place.top + place.height <= 108.dp, "$place")
    }

    @Test
    fun theNumberAndIconAreReadableOnEveryTheme() {
        for (theme in AppTheme.entries.filter { it.isKineticTheme }) {
            val colors = ThemeColors.getColorPalette(theme).accentGradient
            for (position in listOf(0.2f, 0.86f)) {
                val background = gradientColorAt(colors, position)
                val lightness = listOf(background.luminance(), readableOn(background).luminance()).sortedDescending()
                val contrast = (lightness[0] + 0.05f) / (lightness[1] + 0.05f)
                assertTrue(contrast >= 3f, "$theme at $position has a contrast of $contrast")
            }
        }
        assertFalse(readableOn(Color.White) == Color.White)
    }

    @Test
    fun theIconFollowsTheLevel() {
        fun sound(percent: Int, muted: Boolean = false, boosted: Boolean = false) =
            LevelIcon(isBrightness = false, percent = percent, muted = muted, boosted = boosted)
        assertEquals(listOf(0, 1, 1, 2, 2), listOf(20, 34, 66, 67, 100).map { sound(it).waves })
        assertTrue(sound(0).crossedOut)
        assertTrue(sound(40, muted = true).crossedOut)
        assertFalse(sound(1).crossedOut)
        assertEquals(0, sound(100, boosted = true).waves)
        assertFalse(LevelIcon(isBrightness = true, percent = 0, muted = false, boosted = false).crossedOut)
    }

    @Test
    fun theAdvisoryLeavesOnlyForWhatNeedsItsPlace() {
        val held = GestureFeedbackState(message = "2x", icon = GestureFeedbackIcon.Speed, isHeld = true)
        val skip = GestureFeedbackState(icon = GestureFeedbackIcon.SeekForward, skipSeconds = 10)
        val volume = GestureFeedbackState(icon = GestureFeedbackIcon.Volume, level = 0.5f)
        assertTrue(advisoryMakesWay(held, partyActive = false))
        assertFalse(advisoryMakesWay(null, partyActive = false))
        assertFalse(advisoryMakesWay(skip, partyActive = true))
        assertFalse(advisoryMakesWay(volume, partyActive = false))
        assertTrue(advisoryMakesWay(volume, partyActive = true))
    }
}
