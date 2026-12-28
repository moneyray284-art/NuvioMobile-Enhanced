package com.nuvio.app.features.player

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import kotlinx.coroutines.flow.first

private val CinemaTopButtonsHeight = 44.dp

/** Low enough to stay clear of the buttons at the top, and it cuts off a row to show that there is more. */
private val CinemaListMaxHeight = 206.dp

/**
 * How high a list of a button may be in the Cinema controls. [cinemaMaxHeight] is the room between the top of the
 * screen and the seek bar, unspecified in the other layouts, where a list is as high as it needs to be.
 */
internal fun cinemaListHeight(cinemaMaxHeight: Dp): Dp =
    if (cinemaMaxHeight == Dp.Unspecified) {
        Dp.Unspecified
    } else {
        minOf(CinemaListMaxHeight, cinemaMaxHeight - CinemaTopButtonsHeight).coerceAtLeast(96.dp)
    }

/**
 * In Cinema a list stands as high as the menu of the three dots, so that it never lies over the seek bar. [atMenu]
 * puts its side in line with the button too, as the menu's is.
 */
@Composable
internal fun rememberButtonListPosition(aboveSeekBar: Boolean, atMenu: Boolean, edge: Dp = 0.dp): PopupPositionProvider {
    val density = LocalDensity.current
    return remember(density, aboveSeekBar, atMenu, edge) {
        with(density) {
            if (aboveSeekBar) {
                AboveSeekBarPositionProvider(CinemaMoreMenuLift.roundToPx(), atMenu)
            } else {
                AboveAnchorPositionProvider(gapPx = 8.dp.roundToPx(), edgePx = edge.roundToPx())
            }
        }
    }
}

private class AboveSeekBarPositionProvider(private val liftPx: Int, private val atMenu: Boolean) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = when {
            !atMenu -> anchorBounds.center.x - popupContentSize.width / 2
            layoutDirection == LayoutDirection.Ltr -> anchorBounds.right - popupContentSize.width
            else -> anchorBounds.left
        }
        return IntOffset(
            x = x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y = (anchorBounds.bottom - liftPx - popupContentSize.height).coerceAtLeast(0),
        )
    }
}

/** [count] rows of the same height. They scroll where there is no room for all, and open at the [chosen] one. */
@Composable
internal fun PlayerButtonList(count: Int, chosen: Int, modifier: Modifier = Modifier, rows: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) {
        val visible = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val row = (visible + scroll.maxValue) / count
        val chosenEnd = (chosen + 1) * row
        if (chosenEnd > visible) scroll.scrollTo(chosenEnd - visible + row / 2)
    }
    Column(
        modifier = modifier.fadeWhereItScrolls(scroll).verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = rows,
    )
}

private fun Modifier.fadeWhereItScrolls(scroll: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val edge = 14.dp.toPx().coerceAtMost(size.height / 2)
            fun shade(left: Int) = Color.Black.copy(alpha = 1f - (left / edge).coerceIn(0f, 1f))
            drawRect(
                brush = Brush.verticalGradient(listOf(shade(scroll.value), Color.Black), startY = 0f, endY = edge),
                size = Size(size.width, edge),
                blendMode = BlendMode.DstIn,
            )
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Black, shade(scroll.maxValue - scroll.value)),
                    startY = size.height - edge,
                    endY = size.height,
                ),
                topLeft = Offset(0f, size.height - edge),
                size = Size(size.width, edge),
                blendMode = BlendMode.DstIn,
            )
        }
