package com.nuvio.app.features.player.skip

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.KineticEdge
import com.nuvio.app.core.ui.ThemeColorPalette
import com.nuvio.app.core.ui.drawKineticGlow

/** How much of [interval] has played, or null when it has no usable end. */
internal fun skipIntervalProgress(interval: SkipInterval, positionMs: Long, durationMs: Long): Float? {
    val start = interval.startTime * 1000.0
    // Some providers leave the end open.
    val end = if (durationMs > 0L) minOf(interval.endTime * 1000.0, durationMs.toDouble()) else interval.endTime * 1000.0
    if (!start.isFinite() || !end.isFinite() || end <= start || end >= OPEN_ENDED_MS) return null
    return ((positionMs - start) / (end - start)).toFloat().coerceIn(0f, 1f)
}

/** The wait between two steps of the fuse: about one dp of the edge, and never a constant animation. */
internal fun fuseStepMs(lengthMs: Long): Long = (lengthMs / 360L).coerceIn(33L, 250L)

/**
 * The countdown of the Kinetic Editions: the edge is lit all the way round and burns down like a
 * fuse, clockwise from the top. [progress] is only read while drawing.
 */
internal fun Modifier.kineticFuse(
    palette: ThemeColorPalette,
    cornerRadius: Dp,
    progress: () -> Float,
): Modifier = drawWithCache {
    val radius = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
    val edge = KineticEdge(fuseEdge(size.width, size.height, radius))
    val burning = Path()
    val track = Stroke(width = 5.dp.toPx())
    val halos = FuseHalos.map { (width, alpha) -> Stroke(width.toPx(), cap = StrokeCap.Round) to alpha }
    val core = Stroke(width = 4.4.dp.toPx(), cap = StrokeCap.Round)

    onDrawBehind {
        val burnt = progress().coerceIn(0f, 1f)
        if (burnt >= 1f || edge.length <= 0f) return@onDrawBehind
        edge.part(burning, 0f, edge.length)
        drawPath(burning, Color.White.copy(alpha = 0.12f), style = track)
        val head = burnt * edge.length
        edge.part(burning, head, edge.length - head)
        halos.forEach { (stroke, alpha) -> drawPath(burning, palette.focusRing.copy(alpha = alpha), style = stroke) }
        drawPath(burning, palette.focusRing, style = core)
        val spark = edge.pointAt(head)
        val fade = ((1f - burnt) / 0.04f).coerceAtMost(1f)
        drawKineticGlow(spark, 17.dp.toPx(), palette.focusRing, 0.75f * fade)
        drawKineticGlow(spark, 8.dp.toPx(), Color.White, fade)
    }
}

private const val OPEN_ENDED_MS = 7.0 * 24 * 60 * 60 * 1000

private val FuseHalos = listOf(17.dp to 0.07f, 13.dp to 0.08f, 10.dp to 0.10f, 7.5.dp to 0.14f)

/** A rounded edge that starts in the middle of the top and runs clockwise. */
private fun fuseEdge(width: Float, height: Float, radius: Float): Path = Path().apply {
    val corner = radius * 2f
    moveTo(width / 2f, 0f)
    lineTo(width - radius, 0f)
    arcTo(Rect(width - corner, 0f, width, corner), -90f, 90f, false)
    lineTo(width, height - radius)
    arcTo(Rect(width - corner, height - corner, width, height), 0f, 90f, false)
    lineTo(radius, height)
    arcTo(Rect(0f, height - corner, corner, height), 90f, 90f, false)
    lineTo(0f, radius)
    arcTo(Rect(0f, 0f, corner, corner), 180f, 90f, false)
    close()
}
