package com.nuvio.app.core.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.flow.collectLatest

/**
 * Lets glass surfaces inside a scrolling list drop their per-frame blur and lens while the list
 * moves, then fade them back in once it settles.
 *
 * Every [ambientLiquidGlass] surface re-runs a blur (and a lens shader) on each frame it is
 * redrawn. A list of 10–20 glass cards that all move during a fling is the most expensive thing
 * the glass system does. When the backdrop those cards sample is a fixed, already-blurred image
 * (the cinematic [com.nuvio.app.core.ui.ArtworkBackdrop]), dropping the live blur while moving
 * is almost invisible: the cards still show the pre-blurred artwork, tint, vibrancy and rim.
 *
 * Only glass that samples [backdrop] reacts, so an overlay with its own backdrop is untouched.
 * Only use it for a backdrop that does not move or change while the list scrolls and is already
 * soft; over a sharp or moving backdrop the drop would show.
 */
@Stable
class LiquidGlassScrollMotion internal constructor(
    val backdrop: Backdrop,
    internal val isMoving: State<Boolean>,
    /** 1 = full glass, 0 = blur and lens off. Read only at draw time. */
    val strength: State<Float>,
)

val LocalLiquidGlassScrollMotion = staticCompositionLocalOf<LiquidGlassScrollMotion?> { null }

private const val GlassSettleMillis = 220

/**
 * Remembers a [LiquidGlassScrollMotion] for one scroll container. Returns null when [backdrop]
 * is null, so callers can provide the result as-is. A nested scroller (for example a horizontal
 * row inside a vertical list) passes the parent's backdrop and counts as moving while either
 * scroller moves.
 */
@Composable
fun rememberLiquidGlassScrollMotion(
    backdrop: Backdrop?,
    isScrolling: () -> Boolean,
): LiquidGlassScrollMotion? {
    val parent = LocalLiquidGlassScrollMotion.current?.takeIf { it.backdrop === backdrop }
    val latestIsScrolling = rememberUpdatedState(isScrolling)
    val isMoving = remember(parent) {
        derivedStateOf { latestIsScrolling.value() || parent?.isMoving?.value == true }
    }
    val strength = remember { Animatable(1f) }
    LaunchedEffect(isMoving, strength) {
        snapshotFlow { isMoving.value }.collectLatest { moving ->
            if (moving) {
                // Drop at once so the first frames of a fling are already cheap.
                strength.snapTo(0f)
            } else {
                strength.animateTo(1f, tween(GlassSettleMillis, easing = FastOutSlowInEasing))
            }
        }
    }
    val strengthState = strength.asState()
    return remember(backdrop, isMoving, strengthState) {
        backdrop?.let { LiquidGlassScrollMotion(it, isMoving, strengthState) }
    }
}
