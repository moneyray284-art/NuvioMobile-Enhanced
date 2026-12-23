package com.nuvio.app.features.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState
import com.nuvio.app.core.ui.glass.shadeBehindGlass
import com.nuvio.app.core.ui.nuvioTypeScale
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val AdvisoryReadingMs = 5_000L
private const val AdvisoryShadeAlpha = 0.74f
private const val AdvisoryLowShadeAlpha = 0.86f

/** The shade already behind the buttons, see CinemaPlayerControls. */
internal const val CinemaTopShadeAlpha = 0.52f
internal val CinemaTopShadeHeight = 156.dp

/** Shows the content advisory once, from its shade to its last word. */
@Stable
internal class CinemaAdvisoryState(count: Int) {
    val shade = Animatable(0f)
    val items = List(count) { Animatable(0f) }
    var isShown by mutableStateOf(false)
        private set

    suspend fun play() {
        isShown = true
        coroutineScope {
            launch { shade.animateTo(1f, tween(300)) }
            items.forEachIndexed { index, item ->
                launch { item.animateTo(1f, tween(durationMillis = 250, delayMillis = 100 + index * 80)) }
            }
        }
        delay(AdvisoryReadingMs)
        leave(300)
    }

    suspend fun leave(durationMs: Int) {
        coroutineScope {
            launch { shade.animateTo(0f, tween(durationMs)) }
            items.forEach { item -> launch { item.animateTo(0f, tween(durationMs)) } }
        }
        isShown = false
    }
}

/**
 * [interrupted] while something else needs the top of the film. An advisory that is on screen leaves
 * for it, and one that has not started yet waits, so it is never missed.
 */
@Composable
internal fun rememberCinemaAdvisory(
    count: Int,
    visible: Boolean,
    interrupted: Boolean,
    onComplete: () -> Unit,
): CinemaAdvisoryState {
    val state = remember(count) { CinemaAdvisoryState(count) }
    val complete by rememberUpdatedState(onComplete)
    LaunchedEffect(state, visible, interrupted) {
        when {
            count == 0 -> return@LaunchedEffect
            state.isShown && (!visible || interrupted) -> state.leave(180)
            visible && !interrupted -> state.play()
            else -> return@LaunchedEffect
        }
        complete()
    }
    // A panel or the lock takes it off the screen half way. It has been seen then, and does not start again.
    DisposableEffect(state) {
        onDispose { if (state.isShown) complete() }
    }
    return state
}

/**
 * Darkens the top of the film behind the words, down to [height]. Lighter when the buttons already
 * have their shade, and stronger when the words sit below those buttons ([low]).
 */
@Composable
internal fun CinemaAdvisoryShade(
    state: CinemaAdvisoryState,
    besideControls: Boolean,
    low: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val parentAlpha = LocalNativeGlassAlphaState.current
    val fade: State<Float> = remember(state, parentAlpha) {
        derivedStateOf { state.shade.value * (parentAlpha?.value ?: 1f) }
    }
    val wanted = if (low) AdvisoryLowShadeAlpha else AdvisoryShadeAlpha
    val alpha = if (besideControls) 1f - (1f - wanted) / (1f - CinemaTopShadeAlpha) else wanted
    CompositionLocalProvider(LocalNativeGlassAlphaState provides fade) {
        Box(
            modifier
                .fillMaxWidth()
                .height(height)
                // Never quite zero: a transparent layer is not drawn, and drawing updates the native shade.
                .graphicsLayer { this.alpha = state.shade.value.coerceAtLeast(0.01f) }
                .shadeBehindGlass(topAlpha = alpha, bottomAlpha = 0f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CinemaAdvisoryRow(
    warnings: List<ParentalWarning>,
    state: CinemaAdvisoryState,
    modifier: Modifier = Modifier,
) {
    val accent = cinemaPopUpAccent()
    val density = LocalDensity.current
    val shadow = remember(density) {
        with(density) { Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 1.dp.toPx()), 3.dp.toPx()) }
    }
    // As tall as the buttons beside it, so one line sits level with them and two still fit.
    Box(modifier.heightIn(min = CinemaTopButtonSize), contentAlignment = Alignment.CenterStart) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            warnings.forEachIndexed { index, warning ->
                Row(
                    modifier = Modifier
                        .graphicsLayer {
                            val shown = state.items.getOrNull(index)?.value ?: 0f
                            alpha = shown
                            translationY = (1f - shown) * 5.dp.toPx()
                        }
                        .clearAndSetSemantics { contentDescription = "${warning.label}: ${warning.severity}" },
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = warning.label,
                        color = Color.White,
                        style = MaterialTheme.nuvioTypeScale.bodyMd.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = shadow,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                    AdvisoryStrength(warning.strength, accent)
                }
            }
        }
    }
}

@Composable
private fun AdvisoryStrength(strength: Int, accent: Color) {
    Canvas(Modifier.size(width = 15.5.dp, height = 11.dp)) {
        val bar = Size(3.5.dp.toPx(), size.height)
        repeat(3) { index ->
            drawRoundRect(
                color = if (index < strength) accent else Color.White.copy(alpha = 0.32f),
                topLeft = Offset(index * 6.dp.toPx(), 0f),
                size = bar,
                cornerRadius = CornerRadius(bar.width / 2),
            )
        }
    }
}
