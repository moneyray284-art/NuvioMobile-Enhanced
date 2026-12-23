package com.nuvio.app.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope

/** The closed edge of a shape, measured, so that a light can sit on any part of it. */
internal class KineticEdge(edge: Path) {
    private val measure = PathMeasure().apply { setPath(edge, forceClosed = true) }

    val length: Float = measure.length

    fun pointAt(distance: Float): Offset = measure.getPosition(wrap(distance))

    /** How far along the edge the point closest to [target] is. */
    fun nearestTo(target: Offset): Float {
        var best = 0f
        var bestGap = Float.MAX_VALUE
        for (step in 0 until NEAREST_STEPS) {
            val distance = length * step / NEAREST_STEPS
            val gap = (measure.getPosition(distance) - target).getDistanceSquared()
            if (gap < bestGap) {
                bestGap = gap
                best = distance
            }
        }
        return best
    }

    /** Puts [span] of the edge into [into], from [from] onwards, also past the point where the edge closes. */
    fun part(into: Path, from: Float, span: Float) {
        into.reset()
        if (length <= 0f || span <= 0f) return
        val start = wrap(from)
        val end = start + span.coerceAtMost(length)
        measure.getSegment(start, end.coerceAtMost(length), into, startWithMoveTo = true)
        if (end > length) measure.getSegment(0f, end - length, into, startWithMoveTo = true)
    }

    private fun wrap(distance: Float): Float =
        if (length <= 0f) 0f else ((distance % length) + length) % length

    private companion object {
        const val NEAREST_STEPS = 120
    }
}

/** A soft round light. */
internal fun DrawScope.drawKineticGlow(center: Offset, radius: Float, color: Color, alpha: Float) {
    if (alpha <= 0f || radius <= 0f) return
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha.coerceAtMost(1f)), color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}
