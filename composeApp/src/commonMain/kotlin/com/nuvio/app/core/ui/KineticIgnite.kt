package com.nuvio.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val IgniteDurationMillis = 820
private val IgniteEasing = CubicBezierEasing(0.45f, 0f, 0.3f, 1f)

/** One moment of the light, [time] going from 0 to 1. */
internal data class KineticIgniteFrame(
    /** How much of the edge is lit, half of it on each side of the touch. */
    val lit: Float,
    val edgeAlpha: Float,
    /** The white tips, until they meet on the far side. */
    val tipsVisible: Boolean,
    val touchGlowAlpha: Float,
    val touchGlowScale: Float,
    val meetingGlowAlpha: Float,
)

internal fun kineticIgniteFrame(time: Float): KineticIgniteFrame {
    fun part(from: Float, span: Float) = ((time - from) / span).coerceIn(0f, 1f)
    return KineticIgniteFrame(
        lit = IgniteEasing.transform(part(0f, 0.62f)),
        edgeAlpha = 1f - part(0.66f, 0.34f),
        tipsVisible = time < 0.64f,
        touchGlowAlpha = 0.42f * (1f - part(0f, 0.4f)),
        touchGlowScale = 0.5f + time,
        meetingGlowAlpha = 0.85f * part(0.54f, 0.12f) * (1f - part(0.68f, 0.3f)),
    )
}

/** Where the light starts when nothing was touched, such as a selection made from elsewhere. */
internal fun kineticIgniteRestingOrigin(size: Size): Offset = Offset(size.width * 0.3f, size.height * 0.9f)

/** Where the finger landed, held until the light uses it. Never read while composing or drawing. */
private class KineticTouch(var position: Offset? = null)

/**
 * The light of the Kinetic Editions: the edge of [shape] catches fire where the finger landed, and
 * the two ends run round to meet on the far side. It runs once for each new [triggerKey], and
 * nothing is running or drawn at rest.
 *
 * [enabled] is off for every other theme, where this adds nothing at all. [lit] is for things that
 * only light up while they are on or selected: the touch that turns them on is still noticed.
 */
@Composable
fun Modifier.kineticIgnite(
    enabled: Boolean,
    palette: ThemeColorPalette,
    triggerKey: Any?,
    shape: Shape = RectangleShape,
    lit: Boolean = true,
    strokeWidth: Dp = 2.dp,
    skipInitialTrigger: Boolean = false,
    /** The background is part of the content, so the glow has to go over it to be seen. */
    glowOverContent: Boolean = false,
    /** A fixed start, in place of the touch. */
    origin: ((Size) -> Offset)? = null,
): Modifier {
    if (!enabled) return this

    val progress = remember { Animatable(0f) }
    val touch = remember { KineticTouch() }
    var touched by remember { mutableStateOf<Offset?>(null) }
    var initialized by remember { mutableStateOf(!skipInitialTrigger) }

    LaunchedEffect(lit) {
        if (!lit) progress.snapTo(0f)
    }
    LaunchedEffect(triggerKey) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (!lit) return@LaunchedEffect
        touched = touch.position
        touch.position = null
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = IgniteDurationMillis, easing = LinearEasing),
        )
    }

    val listening = if (origin != null) {
        this
    } else {
        pointerInput(touch) {
            awaitEachGesture {
                // Only watched on its way in: the press itself still belongs to the button.
                touch.position = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
                if (waitForUpOrCancellation(PointerEventPass.Initial) == null) touch.position = null
            }
        }
    }

    return listening.drawWithCache {
        val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val edge = KineticEdge(outline)
        val litPath = Path()
        val tipPath = Path()
        val width = strokeWidth.toPx()
        val haloStroke = Stroke(width = width * 4.5f, cap = StrokeCap.Round)
        val coreStroke = Stroke(width = width * 1.4f, cap = StrokeCap.Round)
        val tipStroke = Stroke(width = width * 1.7f, cap = StrokeCap.Round)
        val glowBase = maxOf(size.height, 40.dp.toPx())
        val meetingRadius = minOf(size.height * 1.1f, 60.dp.toPx())
        var startOf: Offset? = null
        var start = 0f
        var far = Offset.Zero

        fun DrawScope.drawGlows(frame: KineticIgniteFrame, from: Offset) {
            drawKineticGlow(from, glowBase * frame.touchGlowScale, Color.White, frame.touchGlowAlpha)
            drawKineticGlow(far, meetingRadius, Color.White, frame.meetingGlowAlpha)
        }

        onDrawWithContent {
            val time = progress.value
            if (!lit || time <= 0f || time >= 1f || edge.length <= 0f || size.minDimension <= 0f) {
                drawContent()
                return@onDrawWithContent
            }
            val from = origin?.invoke(size) ?: touched ?: kineticIgniteRestingOrigin(size)
            if (startOf != from) {
                startOf = from
                start = edge.nearestTo(from)
                far = edge.pointAt(start + edge.length / 2f)
            }
            val frame = kineticIgniteFrame(time)

            if (!glowOverContent) clipPath(outline) { drawGlows(frame, from) }
            drawContent()
            clipPath(outline) {
                val reach = frame.lit * edge.length / 2f
                edge.part(litPath, start - reach, reach * 2f)
                drawPath(litPath, palette.focusRing.copy(alpha = 0.30f * frame.edgeAlpha), style = haloStroke)
                drawPath(litPath, palette.focusRing.copy(alpha = 0.95f * frame.edgeAlpha), style = coreStroke)
                if (frame.tipsVisible) {
                    val tip = minOf(reach, edge.length * 0.05f)
                    edge.part(tipPath, start + reach - tip, tip)
                    drawPath(tipPath, Color.White, style = tipStroke)
                    edge.part(tipPath, start - reach, tip)
                    drawPath(tipPath, Color.White, style = tipStroke)
                }
                if (glowOverContent) drawGlows(frame, from)
            }
        }
    }
}
