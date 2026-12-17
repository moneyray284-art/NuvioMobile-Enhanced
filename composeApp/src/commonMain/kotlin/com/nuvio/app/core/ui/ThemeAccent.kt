package com.nuvio.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val OrbitalRimEasing = CubicBezierEasing(0.35f, 0f, 0.2f, 1f)

fun ThemeColorPalette.accentBrush(): Brush =
    if (accentGradient.size >= 2) Brush.linearGradient(accentGradient)
    else SolidColor(accentGradient.firstOrNull() ?: secondary)

fun ThemeColorPalette.accentBrush(alpha: Float): Brush =
    if (accentGradient.size >= 2) {
        Brush.linearGradient(accentGradient.map { color -> color.copy(alpha = alpha) })
    } else {
        SolidColor((accentGradient.firstOrNull() ?: secondary).copy(alpha = alpha))
    }

fun ThemeColorPalette.nativeAccentGradientHex(): List<String> =
    if (accentGradient.size >= 2) {
        accentGradient.map { color -> formatHexColor(color.toArgb() and 0xFFFFFF) }
    } else {
        listOf(nativeAccentHex)
    }

fun Modifier.gradientMask(brush: Brush): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            onDrawWithContent {
                drawContent()
                drawRect(brush = brush, blendMode = BlendMode.SrcIn)
            }
        }

/**
 * Zero-heat one-shot Twin-Comet Orbit animation for Kinetic Editions.
 * Races two opposing metallic accent comets with white-hot leading sparks 180° apart around
 * [shape]'s perimeter once per [triggerKey] change, reading animation progress strictly in draw
 * phase (0% GPU at rest).
 */
@Composable
fun Modifier.kineticOrbitalRimTrace(
    enabled: Boolean,
    palette: ThemeColorPalette,
    triggerKey: Any?,
    shape: Shape = RectangleShape,
    durationMillis: Int = 900,
    strokeWidth: Dp = 2.dp,
    skipInitialTrigger: Boolean = false,
): Modifier {
    if (!enabled) return this

    val progress = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(!skipInitialTrigger) }

    LaunchedEffect(triggerKey) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMillis, easing = OrbitalRimEasing),
        )
    }

    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val shapePath = Path().apply { addOutline(outline) }
        val measure = PathMeasure().apply { setPath(shapePath, forceClosed = true) }
        val totalLength = measure.length
        val tailPath = Path()
        val headPath = Path()
        val baseStrokePx = strokeWidth.toPx()
        val glowStroke = Stroke(width = baseStrokePx * 2.4f, cap = StrokeCap.Round)
        val coreStroke = Stroke(width = baseStrokePx * 1.25f, cap = StrokeCap.Round)
        val headStroke = Stroke(width = baseStrokePx * 1.35f, cap = StrokeCap.Round)

        fun populateWrappedSegment(target: Path, startDist: Float, segLen: Float) {
            target.reset()
            if (totalLength <= 0f || segLen <= 0f) return
            val wrappedStart = ((startDist % totalLength) + totalLength) % totalLength
            val endDist = wrappedStart + segLen
            if (endDist <= totalLength) {
                measure.getSegment(wrappedStart, endDist, target, startWithMoveTo = true)
            } else {
                measure.getSegment(wrappedStart, totalLength, target, startWithMoveTo = true)
                measure.getSegment(0f, endDist - totalLength, target, startWithMoveTo = true)
            }
        }

        onDrawWithContent {
            drawContent()
            val p = progress.value
            if (p <= 0f || p >= 1f || totalLength <= 0f || size.width <= 0f || size.height <= 0f) {
                return@onDrawWithContent
            }

            val envelope = when {
                p < 0.10f -> p / 0.10f
                p > 0.86f -> (1f - p) / 0.14f
                else -> 1f
            }.coerceIn(0f, 1f)
            if (envelope <= 0f) return@onDrawWithContent

            val tailLen = totalLength * 0.20f
            val headLen = totalLength * 0.055f
            val headPos1 = p * totalLength
            val headPos2 = headPos1 + totalLength * 0.5f

            fun drawComet(headPos: Float, tailColor: Color) {
                populateWrappedSegment(tailPath, headPos - tailLen, tailLen)
                populateWrappedSegment(headPath, headPos - headLen, headLen)
                drawPath(
                    path = tailPath,
                    color = tailColor.copy(alpha = 0.34f * envelope),
                    style = glowStroke,
                    blendMode = BlendMode.Screen,
                )
                drawPath(
                    path = tailPath,
                    color = tailColor.copy(alpha = 0.88f * envelope),
                    style = coreStroke,
                )
                drawPath(
                    path = headPath,
                    color = Color.White.copy(alpha = 0.96f * envelope),
                    style = headStroke,
                )
            }

            clipPath(shapePath) {
                drawComet(headPos1, palette.focusRing)
                drawComet(headPos2, palette.secondary)
            }
        }
    }
}
