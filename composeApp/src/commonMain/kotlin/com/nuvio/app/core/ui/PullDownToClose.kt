package com.nuvio.app.core.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val PullDownCloseDistance = 64.dp
private val PullDownFlickDistance = 20.dp
private val PullDownFlickSpeed = 500.dp
private val DialogFadeDistance = 320.dp
private const val DialogMaxFade = 0.7f

/**
 * Closes a sheet when a list in it is at its top and gets pulled down. A Compose list keeps every drag
 * to itself, so a native sheet around it never learns that there was nothing left to scroll.
 *
 * Only a pull that starts at the top counts, scrolling back up through a list must not close it.
 */
@Composable
internal fun Modifier.pullDownToClose(onClose: () -> Unit): Modifier =
    pullDownToClose(onPull = {}, onRelease = {}, onClose = onClose)

/** For a dialog, which has nothing else to swipe: works from anywhere on it, and it moves with the finger. */
@Composable
internal fun Modifier.dragDownToClose(enabled: Boolean, onClose: () -> Unit): Modifier {
    if (!enabled) return this
    val scope = rememberCoroutineScope()
    val drag = remember { DialogDrag() }
    return pullDownToClose(
        onPull = { distance ->
            drag.settling?.cancel()
            drag.offset = distance
        },
        onRelease = {
            drag.settling = scope.launch { animate(drag.offset, 0f) { value, _ -> drag.offset = value } }
        },
        onClose = onClose,
    )
        // Parts that do not scroll have to report the pull too.
        .scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
        .graphicsLayer {
            translationY = drag.offset
            alpha = 1f - (drag.offset / DialogFadeDistance.toPx()).coerceAtMost(DialogMaxFade)
        }
}

private class DialogDrag {
    var offset by mutableFloatStateOf(0f)
    var settling: Job? = null
}

@Composable
private fun Modifier.pullDownToClose(
    onPull: (Float) -> Unit,
    onRelease: () -> Unit,
    onClose: () -> Unit,
): Modifier {
    val latestOnClose = rememberUpdatedState(onClose)
    val latestOnPull = rememberUpdatedState(onPull)
    val latestOnRelease = rememberUpdatedState(onRelease)
    val pull = remember { PullDownScroll() }
    return nestedScroll(pull).pointerInput(pull) {
        awaitEachGesture {
            pull.reset()
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val velocity = VelocityTracker().apply { addPointerInputChange(down) }
            var startY: Float? = null
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Final).changes
                    .firstOrNull { change -> change.id == down.id }
                    ?: break
                velocity.addPointerInputChange(change)
                if (startY == null && pull.isPulling) startY = change.previousPosition.y
                startY?.let { start -> latestOnPull.value((change.position.y - start).coerceAtLeast(0f)) }
                if (!change.changedToUpIgnoreConsumed()) continue
                val distance = change.position.y - (startY ?: break)
                val isFlick = velocity.calculateVelocity().y >= PullDownFlickSpeed.toPx() &&
                    distance >= PullDownFlickDistance.toPx()
                if (isFlick || distance >= PullDownCloseDistance.toPx()) latestOnClose.value()
                break
            }
            if (startY != null) latestOnRelease.value()
        }
    }
}

private class PullDownScroll : NestedScrollConnection {
    private var hasScrolled = false
    var isPulling = false
        private set

    fun reset() {
        hasScrolled = false
        isPulling = false
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (!isPulling && consumed.y != 0f) hasScrolled = true
        if (!hasScrolled && available.y > 0f) isPulling = true
        return Offset.Zero
    }
}
