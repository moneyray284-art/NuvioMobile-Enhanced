package com.nuvio.app.features.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.nuvio
import kotlin.math.abs

internal val PlayerPlaybackSpeedOptions: List<Float> =
    listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@Composable
internal fun PlayerSpeedPopup(
    visible: Boolean,
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit,
    cinemaMaxHeight: Dp = Dp.Unspecified,
) {
    var keepMounted by remember { mutableStateOf(visible) }
    val reveal = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        if (visible) {
            keepMounted = true
            reveal.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
        } else if (keepMounted) {
            reveal.animateTo(0f, tween(durationMillis = 110, easing = FastOutSlowInEasing))
            keepMounted = false
        }
    }
    if (!visible && !keepMounted) return
    val positionProvider = rememberButtonListPosition(aboveSeekBar = cinemaMaxHeight != Dp.Unspecified, atMenu = false)

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = visible),
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer { alpha = reveal.value }
                .width(76.dp)
                .heightIn(max = cinemaListHeight(cinemaMaxHeight))
                .playerFrostedPanelSurface(
                    shape = RoundedCornerShape(14.dp),
                    blurRadius = 16.dp,
                    tint = Color.Black.copy(alpha = 0.45f),
                    rim = true,
                )
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CompositionLocalProvider(LocalNativeGlassSurfaceHost provides null) {
                PlayerSpeedOptions(currentSpeed, onSpeedSelected, besideFilm = false, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
internal fun PlayerSpeedOptions(
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    besideFilm: Boolean,
    modifier: Modifier = Modifier,
) {
    val speeds = PlayerPlaybackSpeedOptions.asReversed()
    val accent = MaterialTheme.nuvio.colors.accent
    fun isSelected(speed: Float) = abs(currentSpeed - speed) < 0.01f
    PlayerButtonList(count = speeds.size, chosen = speeds.indexOfFirst(::isSelected), modifier = modifier) {
        speeds.forEach { speed ->
            val selected = isSelected(speed)
            if (besideFilm) {
                SideStageOptionRow(
                    title = formatPlaybackSpeedLabel(speed),
                    selected = selected,
                    onClick = { onSpeedSelected(speed) },
                    minHeight = 36.dp, // All of them fit beside the film on a phone.
                )
            } else {
                Text(
                    text = formatPlaybackSpeedLabel(speed),
                    color = if (selected) accent else Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSpeedSelected(speed) }
                        .padding(vertical = 6.dp)
                        .width(64.dp),
                )
            }
        }
    }
}

internal class AboveAnchorPositionProvider(private val gapPx: Int, private val edgePx: Int = 0) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - edgePx).coerceAtLeast(0)
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxX)
        val above = anchorBounds.top - gapPx - popupContentSize.height
        val below = anchorBounds.bottom + gapPx
        // With room on neither side it covers the button instead of leaving the screen.
        val y = if (above >= 0) above else below.coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}
