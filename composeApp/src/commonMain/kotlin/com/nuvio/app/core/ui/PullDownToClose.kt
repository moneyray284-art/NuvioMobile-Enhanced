package com.nuvio.app.core.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp

private val PullDownCloseDistance = 64.dp
private val PullDownFlickDistance = 20.dp
private val PullDownFlickSpeed = 500.dp

/**
 * Closes a sheet when a list in it is at its top and gets pulled down. A Compose list keeps every drag
 * to itself, so a native sheet around it never learns that there was nothing left to scroll.
 *
 * Only a pull that starts at the top counts, scrolling back up through a list must not close it.
 */
@Composable
internal fun Modifier.pullDownToClose(onClose: () -> Unit): Modifier {
    val latestOnClose = rememberUpdatedState(onClose)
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
                if (!change.changedToUpIgnoreConsumed()) continue
                val distance = change.position.y - (startY ?: break)
                val isFlick = velocity.calculateVelocity().y >= PullDownFlickSpeed.toPx() &&
                    distance >= PullDownFlickDistance.toPx()
                if (isFlick || distance >= PullDownCloseDistance.toPx()) latestOnClose.value()
                break
            }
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
