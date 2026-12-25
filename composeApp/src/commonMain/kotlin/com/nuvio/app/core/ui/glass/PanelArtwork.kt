package com.nuvio.app.core.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.nuvio.app.core.ui.rememberArtworkBackdrop
import kotlin.math.pow
import kotlin.math.roundToInt

/** So small that the shared blur, stretched over a panel, leaves only soft patches of color. */
private const val PanelArtworkDecodeSize = 40

/** The brightest a panel may get, as a level of gray from 0 to 1: small gray text stays readable on it. */
internal const val PanelArtworkMaxLevel = 0.30f

/** How much of the picture's average color lies over all of it, so that no part is left black. */
private const val PanelArtworkAverageShare = 0.3f
private const val PanelArtworkSaturation = 1.7f
private const val PanelArtworkMaxGain = 1.6f
private const val PanelArtworkMaxAverageGain = 3f
private const val DisplayGamma = 2.2f

/**
 * A title's picture as the back of a panel: blurred once when it loads, then only stretched, so it
 * costs next to nothing while a video plays or a list scrolls. [colors] fits it to the panel's text.
 */
@Immutable
internal class PanelArtwork(val image: ImageBitmap, colors: ColorMatrix, val averageColor: Color = Color.Black) {
    val filter: ColorFilter = ColorFilter.colorMatrix(colors)
}

@Composable
internal fun rememberPanelArtwork(imageUrl: String?): PanelArtwork? {
    val image = rememberArtworkBackdrop(imageUrl, decodeSize = PanelArtworkDecodeSize)
    return remember(image) {
        image?.let {
            val pixels = IntArray(it.width * it.height)
            it.readPixels(pixels)
            val colors = panelArtworkColors(pixels)
            PanelArtwork(it, colors, panelArtworkAverage(pixels, colors))
        }
    }
}

internal fun Modifier.panelArtwork(artwork: PanelArtwork): Modifier = drawBehind {
    val target = IntSize(size.width.roundToInt(), size.height.roundToInt())
    if (target.width <= 0 || target.height <= 0) return@drawBehind
    val source = IntSize(artwork.image.width, artwork.image.height)
    val part = panelArtworkCrop(source, target)
    drawImage(
        image = artwork.image,
        srcOffset = IntOffset((source.width - part.width) / 2, (source.height - part.height) / 2),
        srcSize = part,
        dstSize = target,
        colorFilter = artwork.filter,
        filterQuality = FilterQuality.High,
    )
}

/** How much of [source] fills [target] without distorting it. */
internal fun panelArtworkCrop(source: IntSize, target: IntSize): IntSize {
    val scale = maxOf(target.width / source.width.toFloat(), target.height / source.height.toFloat())
    return IntSize(
        (target.width / scale).roundToInt().coerceIn(1, source.width),
        (target.height / scale).roundToInt().coerceIn(1, source.height),
    )
}

/**
 * Makes the picture's colors stronger, since dimming alone turns them muddy, brings its brightest part to [PanelArtworkMaxLevel]
 * and mixes in its average color, no brighter than that either.
 */
internal fun panelArtworkColors(pixels: IntArray): ColorMatrix {
    val saturation = ColorMatrix().apply { setToSaturation(PanelArtworkSaturation) }
    var brightest = 0f
    val average = FloatArray(3)
    val color = FloatArray(3)
    pixels.forEach { pixel ->
        for (channel in 0..2) {
            color[channel] = (
                saturation[channel, 0] * ((pixel ushr 16) and 255) +
                    saturation[channel, 1] * ((pixel ushr 8) and 255) +
                    saturation[channel, 2] * (pixel and 255)
                ).coerceAtLeast(0f) / 255f
            average[channel] += color[channel] / pixels.size
        }
        brightest = maxOf(brightest, grayLevel(color))
    }
    val gain = gainToMaxLevel(brightest, PanelArtworkMaxGain) * (1f - PanelArtworkAverageShare)
    val averageGain = gainToMaxLevel(grayLevel(average), PanelArtworkMaxAverageGain) * PanelArtworkAverageShare
    return ColorMatrix().apply {
        for (channel in 0..2) {
            for (from in 0..2) this[channel, from] = saturation[channel, from] * gain
            this[channel, 4] = average[channel] * averageGain * 255f
        }
    }
}

/** One color for the whole picture, as [colors] shows it. */
internal fun panelArtworkAverage(pixels: IntArray, colors: ColorMatrix): Color {
    if (pixels.isEmpty()) return Color.Black
    val mean = FloatArray(3) { channel -> pixels.sumOf { (it ushr (16 - 8 * channel)) and 255 } / pixels.size.toFloat() }
    fun shown(channel: Int): Float =
        ((0..2).fold(colors[channel, 4]) { sum, from -> sum + colors[channel, from] * mean[from] } / 255f).coerceIn(0f, 1f)
    return Color(shown(0), shown(1), shown(2))
}

/** The gray that is as bright to the eye as [color], since pure red or blue looks darker than white. */
private fun grayLevel(color: FloatArray): Float =
    (0.2126f * color[0].pow(DisplayGamma) + 0.7152f * color[1].pow(DisplayGamma) + 0.0722f * color[2].pow(DisplayGamma))
        .pow(1f / DisplayGamma)

private fun gainToMaxLevel(level: Float, maxGain: Float): Float =
    if (level <= 0f) 1f else (PanelArtworkMaxLevel / level).coerceAtMost(maxGain)
