package com.nuvio.app.features.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.appTheme
import com.nuvio.app.core.ui.isKineticTheme
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.core.ui.themePalette
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_brightness
import nuvio.composeapp.generated.resources.compose_player_volume
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The theme colour on Kinetic themes. The others stay white. */
@Composable
internal fun cinemaPopUpAccent(): Color =
    if (MaterialTheme.appTheme.isKineticTheme) MaterialTheme.themePalette.focusRing else Color.White

/**
 * The pop-ups of the Cinema layout: words without a background, and a glass bar for volume and
 * brightness. [metrics] is null over the small film, which has no buttons or logo to keep clear of.
 */
@Composable
internal fun CinemaGestureFeedback(
    feedback: GestureFeedbackState,
    metrics: PlayerLayoutMetrics?,
    horizontalSafePadding: Dp,
) {
    // Left and right are places on the screen here, also in languages read from the right.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val toolbarTop = metrics?.let { playerToolbarTopInsets(it).asPaddingValues().calculateTopPadding() }
            val logoTop = if (metrics == null) {
                null
            } else {
                CinemaTitleAnchor.topIn(constraints.maxHeight)?.let { with(density) { it.toDp() } }
            }
            val aboveLogo = (logoTop ?: maxHeight) - 10.dp
            when {
                feedback.level != null -> {
                    val isBrightness = feedback.icon == GestureFeedbackIcon.Brightness
                    // The brightness is below the back button, and Apple's glass flows together up close.
                    val gap = if (isBrightness) CinemaGlassGap else 7.dp
                    val topLimit = toolbarTop?.let { it + CinemaTopButtonSize + gap } ?: 12.dp
                    val bottomLimit = when {
                        metrics == null -> maxHeight - 12.dp
                        isBrightness -> maxHeight - 110.dp
                        else -> aboveLogo.coerceAtMost(maxHeight - 110.dp)
                    }
                    val place = cinemaLevelBarPlacement(maxHeight, topLimit, bottomLimit)
                    CinemaLevelBar(
                        feedback = feedback,
                        isBrightness = isBrightness,
                        modifier = Modifier
                            .align(if (isBrightness) Alignment.TopEnd else Alignment.TopStart)
                            .padding(horizontal = horizontalSafePadding + (metrics?.horizontalPadding ?: 12.dp))
                            .padding(top = place.top)
                            .size(CinemaLevelBarWidth, place.height),
                    )
                }

                feedback.skipSeconds != null -> {
                    val forward = feedback.icon != GestureFeedbackIcon.SeekBackward
                    val height = if (metrics == null) 42.dp else 54.dp
                    val lowest = (if (forward) maxHeight else aboveLogo) - height
                    CinemaSkipWords(
                        feedback = feedback,
                        forward = forward,
                        small = metrics == null,
                        modifier = Modifier
                            .align(if (forward) Alignment.TopEnd else Alignment.TopStart)
                            .padding(top = (maxHeight * 0.3f - height / 2).coerceAtMost(lowest).coerceAtLeast(0.dp))
                            .width(maxWidth * 0.3f),
                    )
                }

                else -> {
                    val safeTop = WindowInsets.safeContent.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
                    val top = when {
                        toolbarTop == null -> 16.dp
                        // Beside the lock and back buttons there is no room for it.
                        isNarrowCinema(maxWidth, maxHeight) -> toolbarTop + CinemaTopButtonSize + 10.dp
                        else -> safeTop + 36.dp
                    }
                    CinemaStatusWords(
                        feedback = feedback,
                        small = metrics == null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = horizontalSafePadding + (metrics?.horizontalPadding ?: 12.dp))
                            .padding(top = top),
                    )
                }
            }
        }
    }
}

/** Words straight on the film: a wide and a tight shadow keep them readable on a white picture. */
@Composable
internal fun CinemaPlainText(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    maxLines: Int = 1,
) {
    val density = LocalDensity.current
    val style = MaterialTheme.nuvioTypeScale.titleSm.copy(
        fontSize = size,
        lineHeight = size * 1.25f,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center,
    )
    @Composable
    fun Layer(modifier: Modifier, shadow: Shadow) = Text(
        text = text,
        color = color,
        style = style.merge(TextStyle(shadow = shadow)),
        maxLines = maxLines,
        softWrap = maxLines > 1,
        overflow = if (maxLines > 1) TextOverflow.Ellipsis else TextOverflow.Visible,
        modifier = modifier,
    )
    with(density) {
        Box(modifier) {
            Layer(Modifier.clearAndSetSemantics {}, Shadow(Color.Black.copy(alpha = 0.6f), Offset.Zero, 12.dp.toPx()))
            Layer(Modifier, Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 1.dp.toPx()), 3.dp.toPx()))
        }
    }
}

@Composable
private fun CinemaStatusWords(feedback: GestureFeedbackState, small: Boolean, modifier: Modifier = Modifier) {
    val message = feedback.text()
    val secondary = feedback.secondaryMessageRes?.let {
        stringResource(it, *feedback.secondaryMessageArgs.toTypedArray())
    } ?: feedback.secondaryMessage
    val isNumber = feedback.icon != null
    val size = when {
        !isNumber -> if (small) 13.sp else 16.sp
        small -> 17.sp
        else -> 22.sp
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (feedback.icon == GestureFeedbackIcon.VideoZoom) {
            Icon(
                imageVector = Icons.Rounded.ZoomOutMap,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(if (small) 15.dp else 19.dp),
            )
        }
        // A message such as the name of the player engine can be long on an upright phone.
        CinemaPlainText(message, size, maxLines = if (isNumber) 1 else 2)
        secondary?.let { CinemaPlainText(it, size, color = feedback.secondaryMessageColor ?: Color.White) }
        if (feedback.isHeld) CinemaRunningArrows(small)
    }
}

private val ArrowWidth = 13.dp
private val ArrowHeight = 18.dp
private const val ArrowCount = 3
private val ArrowShadowWidths = listOf(1.5.dp, 3.dp, 4.5.dp, 6.dp)

/** Runs for as long as the finger holds the film, and is gone with it. */
@Composable
private fun CinemaRunningArrows(small: Boolean) {
    val phase = rememberInfiniteTransition(label = "cinemaSpeedArrows").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 780, easing = LinearEasing)),
        label = "cinemaSpeedArrowsPhase",
    )
    CinemaArrows(small = small, forward = true) { index -> (phase.value - index * 0.2f + 1f) % 1f }
}

/** Three arrows; [progress] says how far each one is through lighting up and fading again. */
@Composable
private fun CinemaArrows(small: Boolean, forward: Boolean, progress: (Int) -> Float) {
    val color = cinemaPopUpAccent()
    val scale = if (small) 0.75f else 1f
    val step = ArrowWidth * scale - 2.dp
    val shape = remember { Path() }
    Canvas(Modifier.size(step * ArrowCount + 2.dp, ArrowHeight * scale)) {
        scale(scaleX = if (forward) 1f else -1f, scaleY = 1f) {
            shape.setToArrow((ArrowWidth * scale).toPx(), size.height)
            repeat(ArrowCount) { index ->
                val glow = sin(PI.toFloat() * progress(index).coerceIn(0f, 1f)).coerceAtLeast(0f)
                translate(left = index * step.toPx()) {
                    // Wider and wider strokes make a soft shadow without a blur on every frame.
                    for (width in ArrowShadowWidths) {
                        drawPath(
                            shape,
                            Color.Black.copy(alpha = 0.06f + 0.06f * glow),
                            style = Stroke(width = width.toPx(), join = StrokeJoin.Round),
                        )
                    }
                    drawPath(shape, color.copy(alpha = 0.3f + 0.7f * glow))
                }
            }
        }
    }
}

private fun Path.setToArrow(width: Float, height: Float) {
    rewind()
    moveTo(0f, 0f)
    lineTo(width * 0.32f, 0f)
    lineTo(width, height / 2)
    lineTo(width * 0.32f, height)
    lineTo(0f, height)
    lineTo(width * 0.66f, height / 2)
    close()
}

@Composable
private fun CinemaSkipWords(
    feedback: GestureFeedbackState,
    forward: Boolean,
    small: Boolean,
    modifier: Modifier = Modifier,
) {
    val message = feedback.text()
    val run = remember { Animatable(0f) }
    LaunchedEffect(feedback.repeat, forward) {
        run.snapTo(0f)
        run.animateTo(1f, tween(durationMillis = 620, easing = LinearEasing))
    }
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = message },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (small) 3.dp else 6.dp),
    ) {
        CinemaArrows(small = small, forward = forward) { index -> (run.value * 620f - index * 90f) / 420f }
        // The arrows already say which way.
        CinemaPlainText(message.trimStart('+', '-', '\u2212', ' '), if (small) 16.sp else 20.sp)
    }
}

/**
 * Soft light from the side of a skip. Drawn below the controls, so the logo and buttons stay as
 * they are. It has no edge anywhere and draws nothing at rest.
 */
@Composable
internal fun CinemaSkipGlow(feedback: GestureFeedbackState?, modifier: Modifier = Modifier) {
    val skip = feedback?.takeIf { it.skipSeconds != null }
    val light = cinemaPopUpAccent()
    val spread = remember { Animatable(0f) }
    val strength = remember { Animatable(0f) }
    var forward by remember { mutableStateOf(true) }
    LaunchedEffect(skip == null, skip?.repeat) {
        if (skip == null) {
            strength.animateTo(0f, tween(280))
            return@LaunchedEffect
        }
        val turned = forward != (skip.icon != GestureFeedbackIcon.SeekBackward)
        if (turned) {
            strength.snapTo(0f)
            forward = !forward
        }
        // Skipping on sends a new wave through the light that is already there.
        spread.snapTo(if (strength.value > 0.05f) 0.4f else 0f)
        launch { strength.animateTo(1f, tween(120)) }
        spread.animateTo(1f, tween(durationMillis = 420, easing = LinearOutSlowInEasing))
    }
    val shown by remember { derivedStateOf { strength.value > 0f } }
    if (!shown) return
    val shade = remember { fadingStops(CinemaGlowShade, 0.34f) }
    val glow = remember(light) { fadingStops(light, 0.5f) }
    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind {
                val reach = size.width * 0.36f * (0.55f + 0.45f * spread.value)
                if (reach <= 0f || size.height <= 0f) return@drawBehind
                val tall = min(size.height * 0.69f, size.width * 0.36f * 2.2f)
                val side = Offset(if (forward) size.width else 0f, size.height / 2)
                scale(scaleX = 1f, scaleY = tall / (size.width * 0.36f), pivot = side) {
                    for (stops in arrayOf(shade, glow)) {
                        drawCircle(
                            brush = Brush.radialGradient(*stops, center = side, radius = reach),
                            radius = reach,
                            center = side,
                            alpha = strength.value,
                        )
                    }
                }
            },
    )
}

private val CinemaGlowShade = Color(0xFF0C0E14)

private fun fadingStops(color: Color, alpha: Float): Array<Pair<Float, Color>> =
    Array(9) { step ->
        val place = step / 8f
        place to color.copy(alpha = alpha * (cos(PI.toFloat() * place) + 1f) / 2f)
    }

private val LevelBarDanger = Color(0xFFFF8A80)
private val LevelBarWithoutGlass = Color(0xFF101218).copy(alpha = 0.74f)

/** More than the 12 points within which `PlayerGlassOverlay` lets two pieces of glass join. */
private val CinemaGlassGap = 14.dp

/** Volume or brightness: a glass bar that fills up, with the number at the top and the icon below. */
@Composable
private fun CinemaLevelBar(feedback: GestureFeedbackState, isBrightness: Boolean, modifier: Modifier = Modifier) {
    val palette = MaterialTheme.themePalette
    val isKinetic = MaterialTheme.appTheme.isKineticTheme
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    val haptic = LocalHapticFeedback.current
    val level = feedback.level?.coerceIn(0f, 1f) ?: 0f
    val percent = (level * 100f).roundToInt()
    val reading = feedback.messageArgs.firstOrNull()?.toString()?.takeIf { it.isNotBlank() } ?: "$percent%"
    val boosted = feedback.isDanger && level > 0f
    val shownLevel = animateFloatAsState(level, tween(25), label = "cinemaLevel")

    val fill = remember(palette, isKinetic, boosted) {
        when {
            boosted -> listOf(LevelBarDanger, LevelBarDanger)
            isKinetic && palette.accentGradient.size >= 2 -> palette.accentGradient
            isKinetic -> listOf(palette.secondary, palette.secondary)
            else -> listOf(Color.White, Color.White)
        }
    }
    val flash = remember(isBrightness) { Animatable(0f) }
    var previous by remember(isBrightness) { mutableIntStateOf(percent) }
    var flashes by remember(isBrightness) { mutableIntStateOf(0) }
    LaunchedEffect(percent) {
        val crossedHalf = (previous < 50 && percent >= 50) || (previous > 50 && percent <= 50)
        val reachedFull = previous < 100 && percent == 100
        previous = percent
        if (!crossedHalf && !reachedFull) return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (isKinetic) flashes++
    }
    // On its own, so the next step of a finger that moves on does not stop it halfway.
    LaunchedEffect(flashes) {
        if (flashes == 0) return@LaunchedEffect
        flash.snapTo(1f)
        flash.animateTo(0f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
    }

    val description = stringResource(
        if (isBrightness) Res.string.compose_player_brightness else Res.string.compose_player_volume,
    )
    Box(
        modifier = modifier
            .semantics {
                contentDescription = description
                stateDescription = reading
                progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
            }
            .then(
                if (glassEnabled) {
                    // The same clear glass as the buttons. Only where there is no real glass is it dark.
                    Modifier.playerLiquidGlass(
                        shape = CircleShape,
                        refractionHeight = 6.dp,
                        refractionAmount = 8.dp,
                        fallback = LevelBarWithoutGlass,
                    )
                } else {
                    Modifier.clip(CircleShape).background(LevelBarWithoutGlass)
                },
            )
            .drawWithContent {
                // The colours keep their place, so what is on top of them stays readable.
                val top = size.height * (1f - shownLevel.value)
                if (top < size.height) {
                    drawRect(
                        brush = Brush.verticalGradient(fill.asReversed(), startY = 0f, endY = size.height),
                        topLeft = Offset(0f, top),
                        size = Size(size.width, size.height - top),
                        alpha = 0.88f,
                    )
                }
                drawContent()
                val line = 1.dp.toPx()
                val radius = CornerRadius(size.width / 2)
                val glow = flash.value
                fun edge(alpha: Float, width: Float) = drawRoundRect(
                    color = Color.White.copy(alpha = alpha),
                    topLeft = Offset(line / 2, line / 2),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius = radius,
                    style = Stroke(width = width),
                )
                // Glass has an edge of its own, which only the colour covers.
                clipRect(top = if (glassEnabled) top else 0f) { edge(alpha = 0.26f, width = line) }
                if (glow > 0f) edge(alpha = 0.5f * glow, width = line * 1.5f)
            },
    ) {
        val icon = LevelIcon(isBrightness = isBrightness, percent = percent, muted = feedback.icon == GestureFeedbackIcon.VolumeMuted, boosted = boosted)
        LevelBarContent(
            reading = reading,
            icon = icon,
            numberColor = Color.White,
            iconColor = Color.White,
            onGlass = true,
            modifier = Modifier.drawWithContent {
                clipRect(bottom = size.height * (1f - shownLevel.value)) { this@drawWithContent.drawContent() }
            },
        )
        LevelBarContent(
            reading = reading,
            icon = icon,
            numberColor = readableOn(gradientColorAt(fill, 0.86f)),
            iconColor = readableOn(gradientColorAt(fill, 0.2f)),
            modifier = Modifier.drawWithContent {
                clipRect(top = size.height * (1f - shownLevel.value)) { this@drawWithContent.drawContent() }
            },
        )
    }
}

@Composable
private fun BoxScope.LevelBarContent(
    reading: String,
    icon: LevelIcon,
    numberColor: Color,
    iconColor: Color,
    modifier: Modifier = Modifier,
    onGlass: Boolean = false,
) {
    // The bar does not grow with the text size of the phone, so neither does the number in it.
    val fontSize = with(LocalDensity.current) { 12.dp.toSp() }
    Box(modifier.matchParentSize().clearAndSetSemantics {}) {
        val style = MaterialTheme.nuvioTypeScale.labelSm.copy(
            fontSize = fontSize,
            lineHeight = fontSize * 1.3f,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
        )
        for (shadow in if (onGlass) levelNumberShadows() else listOf(null)) {
            Text(
                text = reading,
                color = numberColor,
                style = style.copy(shadow = shadow),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 9.dp)
                    .wrapContentWidth(unbounded = true),
            )
        }
        Canvas(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .size(22.dp),
        ) {
            scale(size.width / LevelIconGrid, pivot = Offset.Zero) {
                if (onGlass) {
                    drawCircle(LevelIconGlow, LevelIconGlowRadius, Offset(LevelIconGrid / 2, LevelIconGrid / 2))
                    drawLevelIcon(icon, LevelIconShadow, spread = 1f)
                }
                drawLevelIcon(icon, iconColor)
            }
        }
    }
}

/** A wide and a tight one: clear glass over a white picture is as white as the number. */
@Composable
private fun levelNumberShadows(): List<Shadow> {
    val density = LocalDensity.current
    return remember(density) {
        with(density) {
            listOf(
                Shadow(Color.Black.copy(alpha = 0.9f), Offset.Zero, 6.dp.toPx()),
                Shadow(Color.Black, Offset(0f, 0.5.dp.toPx()), 2.5.dp.toPx()),
            )
        }
    }
}

internal data class LevelIcon(val isBrightness: Boolean, val percent: Int, val muted: Boolean, val boosted: Boolean) {
    /** The sound waves beside the speaker. */
    val waves: Int
        get() = when {
            muted || boosted || percent <= 33 -> 0
            percent <= 66 -> 1
            else -> 2
        }
    val crossedOut: Boolean get() = !isBrightness && (muted || percent <= 0)
}

private const val LevelIconGrid = 24f

// A soft round shadow and a thin one along the icon itself, both without a blur.
private const val LevelIconGlowRadius = 16f
private val LevelIconGlow = Brush.radialGradient(
    *fadingStops(Color.Black, 0.7f),
    center = Offset(LevelIconGrid / 2, LevelIconGrid / 2),
    radius = LevelIconGlowRadius,
)
private val LevelIconShadow = Color.Black.copy(alpha = 0.3f)

/** [spread] makes every part of the icon that much thicker. */
private fun DrawScope.drawLevelIcon(icon: LevelIcon, color: Color, spread: Float = 0f) {
    fun line(from: Offset, to: Offset, width: Float = 2f) =
        drawLine(color, from, to, strokeWidth = width + spread, cap = StrokeCap.Round)
    if (icon.isBrightness) {
        val level = icon.percent / 100f
        val center = Offset(12f, 12f)
        val sun = 3f + 1.8f * level
        val rayStart = sun + 2.6f
        val rayEnd = rayStart + 0.4f + 3f * level
        drawCircle(color, sun + spread / 2, center)
        repeat(8) { index ->
            val angle = index * PI.toFloat() / 4f
            val direction = Offset(cos(angle), sin(angle))
            line(center + direction * rayStart, center + direction * rayEnd, 1.9f)
        }
        return
    }
    val speaker = Path().apply {
        moveTo(4f, 9f)
        lineTo(4f, 15f)
        lineTo(8f, 15f)
        lineTo(13f, 19.5f)
        lineTo(13f, 4.5f)
        lineTo(8f, 9f)
        close()
    }
    if (spread > 0f) drawPath(speaker, color, style = Stroke(width = spread, join = StrokeJoin.Round))
    drawPath(speaker, color)
    fun wave(x: Float, reach: Float, radius: Float) {
        val centerX = x - sqrt(radius * radius - reach * reach)
        val half = asin(reach / radius) * 180f / PI.toFloat()
        drawArc(
            color = color,
            startAngle = -half,
            sweepAngle = half * 2,
            useCenter = false,
            topLeft = Offset(centerX - radius, 12f - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = 1.8f + spread, cap = StrokeCap.Round),
        )
    }
    if (icon.waves >= 1) wave(x = 15.8f, reach = 3f, radius = 4.5f)
    if (icon.waves >= 2) wave(x = 18.3f, reach = 5.5f, radius = 8f)
    when {
        icon.crossedOut -> {
            line(Offset(16.5f, 9.5f), Offset(21.5f, 14.5f))
            line(Offset(21.5f, 9.5f), Offset(16.5f, 14.5f))
        }
        // Louder than the phone itself goes.
        icon.boosted -> {
            line(Offset(16f, 12f), Offset(22f, 12f))
            line(Offset(19f, 9f), Offset(19f, 15f))
        }
    }
}

@Composable
private fun GestureFeedbackState.text(): String =
    messageRes?.let { stringResource(it, *messageArgs.toTypedArray()) } ?: message.orEmpty()
