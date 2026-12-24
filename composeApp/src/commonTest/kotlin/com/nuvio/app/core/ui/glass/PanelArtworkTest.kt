package com.nuvio.app.core.ui.glass

import androidx.compose.ui.unit.IntSize
import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PanelArtworkTest {
    /** The gray level from 0 to 1 that [pixel] is as bright as once it is on the panel. */
    private fun levelOnPanel(picture: IntArray, pixel: Int): Float {
        val (red, green, blue) = onPanel(picture, pixel)
        return (0.2126f * red.pow(2.2f) + 0.7152f * green.pow(2.2f) + 0.0722f * blue.pow(2.2f)).pow(1 / 2.2f)
    }

    private fun onPanel(picture: IntArray, pixel: Int): List<Float> {
        val colors = panelArtworkColors(picture)
        val from = listOf(pixel ushr 16 and 255, pixel ushr 8 and 255, pixel and 255)
        return (0..2).map { channel ->
            ((0..2).sumOf { (colors[channel, it] * from[it]).toDouble() }.toFloat() + colors[channel, 4])
                .coerceIn(0f, 255f) / 255f
        }
    }

    @Test
    fun noPictureIsTooBrightForTheTextOnIt() {
        val random = Random(7)
        val pictures = listOf(
            intArrayOf(White),
            intArrayOf(Black, White),
            intArrayOf(Red, Blue, White),
            intArrayOf(Red),
            intArrayOf(0xFF00FF00.toInt()),
            intArrayOf(Blue),
        ) + List(50) { IntArray(20) { random.nextInt() or Black } }

        pictures.forEach { picture ->
            picture.forEach { pixel ->
                val level = levelOnPanel(picture, pixel)
                assertTrue(level <= PanelArtworkMaxLevel + 0.005f, "level $level for ${pixel.toUInt().toString(16)}")
            }
        }
    }

    @Test
    fun theDarkPartsOfAColorfulPictureTakeItsColorInsteadOfBlack() {
        val (red, green, blue) = onPanel(intArrayOf(Black, Black, 0xFFE08030.toInt()), Black)

        assertTrue(red > 0.12f, "red was $red")
        assertTrue(red > green && green > blue, "was $red $green $blue")
    }

    @Test
    fun theOneColorOfAPictureLiesBetweenTheColorsOnThePanel() {
        val picture = intArrayOf(Black, 0xFFE08030.toInt())
        val average = panelArtworkAverage(picture, panelArtworkColors(picture))
        val (dark, light) = picture.map { onPanel(picture, it) }
        listOf(average.red, average.green, average.blue).forEachIndexed { channel, shown ->
            assertTrue(shown in dark[channel] - 0.01f..light[channel] + 0.01f, "$channel was $shown")
        }
        assertTrue(average.red > 0.12f && average.red > average.blue, "was $average")
    }

    @Test
    fun aBlackPictureStaysBlack() {
        assertEquals(listOf(0f, 0f, 0f), onPanel(intArrayOf(Black), Black))
    }

    @Test
    fun grayPicturesGetNoColor() {
        val (red, green, blue) = onPanel(intArrayOf(0xFF404040.toInt(), White), 0xFF404040.toInt())

        assertEquals(red, green, 0.002f)
        assertEquals(green, blue, 0.002f)
    }

    @Test
    fun thePictureFillsThePanelWithoutBeingStretched() {
        val panel = IntSize(1560, 1170)

        assertEquals(IntSize(29, 22), panelArtworkCrop(IntSize(40, 22), panel))
        assertEquals(IntSize(27, 20), panelArtworkCrop(IntSize(27, 40), panel))
    }

    @Test
    fun theCropNeverLeavesThePicture() {
        for (panel in listOf(IntSize(1, 4000), IntSize(4000, 1), IntSize(300, 300))) {
            val part = panelArtworkCrop(IntSize(40, 22), panel)
            assertTrue(part.width in 1..40 && part.height in 1..22, "$part for $panel")
        }
    }

    private companion object {
        val Black = 0xFF000000.toInt()
        val White = 0xFFFFFFFF.toInt()
        val Red = 0xFFFF0000.toInt()
        val Blue = 0xFF0000FF.toInt()
    }
}
