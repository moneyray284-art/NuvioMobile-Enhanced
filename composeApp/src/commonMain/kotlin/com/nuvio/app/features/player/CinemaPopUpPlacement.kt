package com.nuvio.app.features.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlin.math.abs
import kotlin.math.roundToInt

internal val CinemaTopButtonSize = 44.dp

/** More than the 12 points within which `PlayerGlassOverlay` lets two pieces of glass join. */
internal val CinemaGlassGap = 14.dp

internal val CinemaLevelBarWidth = 46.dp
private val CinemaLevelBarHeight = 114.dp
private val CinemaLevelBarMinHeight = 72.dp

/** Upright or very narrow: a row does not fit beside the lock and back buttons there. */
internal fun isNarrowCinema(width: Dp, height: Dp): Boolean = width < 560.dp || width < height

/** Where the logo begins, so the pop-ups on its side end above it. */
internal object CinemaTitleAnchor {
    private var topPx by mutableIntStateOf(0)
    private var rootHeightPx by mutableIntStateOf(0)

    fun set(topPx: Int, rootHeightPx: Int) {
        this.topPx = topPx
        this.rootHeightPx = rootHeightPx
    }

    /** Null while it was measured for another screen, such as before the phone was turned. */
    fun topIn(heightPx: Int): Int? = topPx.takeIf { it > 0 && abs(rootHeightPx - heightPx) <= 1 }
}

internal fun Modifier.cinemaTitleAnchor(): Modifier = onGloballyPositioned { coordinates ->
    CinemaTitleAnchor.set(
        topPx = coordinates.positionInRoot().y.roundToInt(),
        rootHeightPx = coordinates.findRootCoordinates().size.height,
    )
}

internal data class CinemaLevelBarPlacement(val top: Dp, val height: Dp)

/**
 * A little above the middle, but always between [topLimit] and [bottomLimit]. Without enough room it
 * gets shorter, and as the last way out it goes over [topLimit] rather than over what is below it.
 */
internal fun cinemaLevelBarPlacement(containerHeight: Dp, topLimit: Dp, bottomLimit: Dp): CinemaLevelBarPlacement {
    val room = (bottomLimit - topLimit).coerceAtLeast(0.dp)
    val height = min(CinemaLevelBarHeight, room)
        .coerceAtLeast(min(CinemaLevelBarMinHeight, containerHeight))
    val lowest = (bottomLimit - height).coerceAtLeast(0.dp)
    val top = (containerHeight * 0.36f - height / 2).coerceIn(topLimit.coerceAtMost(lowest), lowest)
    return CinemaLevelBarPlacement(top = top, height = height)
}

/** The colour of an even gradient at [position], from 0 at its start to 1 at its end. */
internal fun gradientColorAt(colors: List<Color>, position: Float): Color {
    if (colors.size < 2) return colors.firstOrNull() ?: Color.White
    val place = position.coerceIn(0f, 1f) * (colors.size - 1)
    val index = place.toInt().coerceAtMost(colors.size - 2)
    return lerp(colors[index], colors[index + 1], place - index)
}

private val DarkOnBright = Color(0xFF14181E)

/** White or nearly black, whichever is easier to read on [background]. */
internal fun readableOn(background: Color): Color {
    val light = background.luminance() + 0.05f
    val onWhite = 1.05f / light
    val onDark = light / (DarkOnBright.luminance() + 0.05f)
    return if (onDark > onWhite * 1.6f) DarkOnBright else Color.White
}
