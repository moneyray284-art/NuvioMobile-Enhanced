package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.ThemeColorPalette
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.appTheme
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState
import com.nuvio.app.core.ui.isKineticTheme
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.core.ui.themePalette
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_brightness
import nuvio.composeapp.generated.resources.compose_player_volume
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val GestureHudTint = Color(0xFF101218).copy(alpha = 0.54f)
private val GestureHudFallback = Color(0xFF101218).copy(alpha = 0.74f)
private val GestureHudDangerColor = Color(0xFFFF8A80)

@Composable
internal fun Modifier.gestureHudGlass(shape: Shape = CircleShape): Modifier =
    playerLiquidGlass(
        shape = shape,
        blurRadius = 18.dp,
        refractionHeight = 6.dp,
        refractionAmount = 10.dp,
        tint = GestureHudTint,
        fallback = GestureHudFallback,
        backdropOpacity = 0.65f,
        rim = true,
        isControl = true,
    )

/**
 * One-shot 850ms Liquid Mercury meniscus sweep matching NextEpisodeCard's Kinetic Editions feel.
 * Runs once per [triggerKey] when [enabled] is true and rests at 0% GPU.
 */
@Composable
private fun Modifier.liquidMercurySweep(
    enabled: Boolean,
    palette: ThemeColorPalette,
    triggerKey: Any?,
): Modifier {
    if (!enabled) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        )
    }
    return drawBehind {
        val p = progress.value.coerceIn(0f, 1f)
        if (p <= 0f || size.width <= 0f || size.height <= 0f) return@drawBehind
        val fillW = size.width * p
        val restingAlpha = if (p >= 1f) 0.12f else 1f
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    palette.secondary.copy(alpha = 0.08f * restingAlpha),
                    palette.secondary.copy(alpha = 0.22f * restingAlpha),
                    palette.focusRing.copy(alpha = 0.34f * restingAlpha),
                ),
                startX = 0f,
                endX = fillW.coerceAtLeast(1f),
            ),
            size = Size(width = fillW, height = size.height),
        )
        val edgeAlpha = when {
            p < 0.05f -> p / 0.05f
            p > 0.90f -> (1f - p) / 0.10f
            else -> 1f
        }.coerceIn(0f, 1f)
        if (edgeAlpha > 0f) {
            val glowWidthPx = 6.dp.toPx()
            val glowStart = (fillW - glowWidthPx).coerceAtLeast(0f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        palette.focusRing.copy(alpha = 0.36f * edgeAlpha),
                    ),
                    startX = glowStart,
                    endX = fillW.coerceAtLeast(glowStart + 1f),
                ),
                topLeft = Offset(glowStart, 0f),
                size = Size(width = fillW - glowStart, height = size.height),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.88f * edgeAlpha),
                start = Offset(fillW, 0f),
                end = Offset(fillW, size.height),
                strokeWidth = 1.8.dp.toPx(),
            )
        }
    }
}

/**
 * One-shot 650ms metallic shimmer masked to the text/icon glyphs via SrcAtop when glass is off.
 * Draws zero background box and rests at 0% GPU.
 */
@Composable
private fun Modifier.kineticTextShimmer(
    enabled: Boolean,
    accentColor: Color,
    triggerKey: Any?,
): Modifier {
    if (!enabled) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        )
    }
    return graphicsLayer {
        val p = progress.value
        compositingStrategy = if (p > 0.001f && p < 0.999f) {
            CompositingStrategy.Offscreen
        } else {
            CompositingStrategy.Auto
        }
    }
        .drawWithContent {
            drawContent()
            val p = progress.value
            if (p <= 0.001f || p >= 0.999f || size.width <= 0f || size.height <= 0f) return@drawWithContent
            val bandW = (size.width * 0.55f).coerceAtLeast(12f)
            val startX = -bandW + (size.width + bandW * 2f) * p
            val edgeAlpha = when {
                p < 0.15f -> p / 0.15f
                p > 0.85f -> (1f - p) / 0.15f
                else -> 1f
            }.coerceIn(0f, 1f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = 0.50f * edgeAlpha),
                        Color.White.copy(alpha = 0.65f * edgeAlpha),
                        Color.Transparent,
                    ),
                    startX = startX,
                    endX = startX + bandW,
                ),
                blendMode = BlendMode.SrcAtop,
            )
        }
}

@Composable
internal fun PlayerGestureOverlay(
    currentFeedback: GestureFeedbackState?,
    renderedFeedback: GestureFeedbackState?,
    useLegacyLayout: Boolean,
    horizontalSafePadding: Dp,
    horizontalPadding: Dp,
    cinemaLayout: Boolean = false,
    // Of the whole screen, null over the small film. Only the Cinema layout uses them.
    metrics: PlayerLayoutMetrics? = null,
) {
    AnimatedVisibility(
        visible = currentFeedback != null,
        enter = when {
            useLegacyLayout -> fadeIn(tween(150))
            cinemaLayout -> fadeIn(tween(140))
            else -> fadeIn(tween(140)) + scaleIn(initialScale = 0.94f, animationSpec = tween(160))
        },
        exit = when {
            useLegacyLayout -> fadeOut(tween(150))
            cinemaLayout -> fadeOut(tween(160))
            else -> fadeOut(tween(160)) + scaleOut(targetScale = 0.94f, animationSpec = tween(160))
        },
    ) {
        @OptIn(ExperimentalAnimationApi::class)
        val gestureGlassAlpha = transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) {
                    tween(if (useLegacyLayout) 150 else 140)
                } else {
                    tween(if (useLegacyLayout) 150 else 160)
                }
            },
            label = "gesture_overlay_glass_alpha",
        ) { state ->
            if (state == EnterExitState.Visible) 1f else 0f
        }
        CompositionLocalProvider(LocalNativeGlassAlphaState provides gestureGlassAlpha) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (useLegacyLayout) {
                    renderedFeedback?.let { feedback ->
                        GestureFeedbackPill(
                            feedback = feedback,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                                .padding(horizontal = horizontalSafePadding)
                                .padding(top = 40.dp),
                        )
                    }
                } else {
                    (currentFeedback ?: renderedFeedback)?.let { feedback ->
                        if (cinemaLayout) {
                            CinemaGestureFeedback(feedback, metrics, horizontalSafePadding)
                            return@let
                        }
                        PlayerGestureFeedback(
                            feedback = feedback,
                            horizontalSafePadding = horizontalSafePadding,
                            horizontalPadding = horizontalPadding,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerGestureFeedback(
    feedback: GestureFeedbackState,
    horizontalSafePadding: Dp,
    horizontalPadding: Dp,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            when (feedback.icon) {
                GestureFeedbackIcon.Brightness, GestureFeedbackIcon.Volume, GestureFeedbackIcon.VolumeMuted -> {
                    val isBrightness = feedback.icon == GestureFeedbackIcon.Brightness
                    val trackHeight = minOf(maxHeight / 4.8f, 74.dp)
                    GestureVerticalMeterPill(
                        feedback = feedback,
                        isBrightness = isBrightness,
                        trackHeight = trackHeight,
                        modifier = Modifier
                            .align(BiasAlignment(horizontalBias = if (isBrightness) 1f else -1f, verticalBias = -0.34f))
                            .padding(horizontal = horizontalSafePadding + 10.dp),
                    )
                }
                GestureFeedbackIcon.Speed, GestureFeedbackIcon.SeekForward, GestureFeedbackIcon.SeekBackward,
                GestureFeedbackIcon.VideoZoom, null -> {
                    GestureStatusPill(
                        feedback = feedback,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                            .padding(horizontal = horizontalSafePadding + horizontalPadding)
                            .padding(top = 36.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GestureVerticalMeterPill(
    feedback: GestureFeedbackState,
    isBrightness: Boolean,
    trackHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.themePalette
    val isKinetic = MaterialTheme.appTheme.isKineticTheme
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    val accentColor = palette.focusRing
    val haptic = LocalHapticFeedback.current

    val description = stringResource(
        if (isBrightness) Res.string.compose_player_brightness else Res.string.compose_player_volume,
    )
    val level = feedback.level?.coerceIn(0f, 1f) ?: 0f
    val animatedLevel by animateFloatAsState(level, tween(25), label = "playerGestureLevel")
    val percent = (level * 100f).roundToInt()
    // Preserve custom gesture readings (e.g. boosted volume) and append % when purely numeric.
    val rawReading = feedback.messageArgs.firstOrNull()?.toString()?.takeIf { it.isNotBlank() } ?: "$percent%"
    val reading = if (rawReading.all { it.isDigit() }) "$rawReading%" else rawReading

    var previousPercent by remember(isBrightness) { mutableIntStateOf(percent) }
    var detentTrigger by remember(isBrightness) { mutableIntStateOf(0) }
    val detentGlow = remember(isBrightness) { Animatable(0f) }
    val barFlash = remember(isBrightness) { Animatable(0f) }
    val iconScale = remember(isBrightness) { Animatable(1f) }
    LaunchedEffect(percent) {
        val crossedFifty = (previousPercent < 50 && percent >= 50) || (previousPercent > 50 && percent <= 50)
        val hitFull = previousPercent < 100 && percent == 100
        previousPercent = percent
        if (crossedFifty || hitFull) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (isKinetic) detentTrigger++
        }
    }
    LaunchedEffect(detentTrigger) {
        if (detentTrigger == 0) return@LaunchedEffect
        launch {
            iconScale.snapTo(1.22f)
            iconScale.animateTo(1f, tween(140))
        }
        if (glassEnabled) {
            launch {
                detentGlow.snapTo(1f)
                detentGlow.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
            }
        } else {
            launch {
                barFlash.snapTo(1f)
                barFlash.animateTo(0f, tween(350, easing = FastOutSlowInEasing))
            }
        }
    }

    val icon = when (feedback.icon) {
        GestureFeedbackIcon.Brightness -> if (level < 0.5f) Icons.Rounded.BrightnessLow else Icons.Rounded.BrightnessHigh
        GestureFeedbackIcon.VolumeMuted -> Icons.AutoMirrored.Rounded.VolumeOff
        else -> if (level < 0.5f) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp
    }
    val iconTint = if (feedback.isDanger) GestureHudDangerColor else accentColor
    val fillBrush = if (feedback.isDanger) SolidColor(GestureHudDangerColor) else palette.accentBrush()

    Column(
        modifier = modifier.width(26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Floating % above the 26dp capsule keeps the glass slim while preserving exact readout.
        Text(
            text = reading,
            color = Color.White,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                shadow = Shadow(Color.Black.copy(alpha = 0.85f), blurRadius = 8f),
            ),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.wrapContentWidth(unbounded = true),
        )
        Spacer(Modifier.height(5.dp))
        Column(
            modifier = Modifier
                .width(26.dp)
                .gestureHudGlass(CircleShape)
                .drawWithContent {
                    drawContent()
                    val glow = detentGlow.value
                    if (glow > 0.001f) {
                        val radius = size.width / 2f
                        drawRoundRect(
                            color = palette.focusRing.copy(alpha = 0.22f * glow),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.58f * glow),
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                }
                .padding(horizontal = 4.dp, vertical = if (glassEnabled) 8.dp else 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        val s = iconScale.value
                        scaleX = s
                        scaleY = s
                    },
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .semantics {
                        contentDescription = description
                        progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                    }
                    .width(4.dp)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f))
                    .drawWithContent {
                        drawContent()
                        val f = barFlash.value
                        if (f > 0.001f) {
                            val r = 2.dp.toPx()
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.42f * f),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    },
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(animatedLevel)
                        .clip(RoundedCornerShape(2.dp))
                        .background(fillBrush),
                )
                val tickColor = when {
                    percent in 49..51 -> Color.White
                    percent > 51 -> Color.Black.copy(alpha = 0.55f)
                    else -> Color.White.copy(alpha = 0.45f)
                }
                val tickHeight = if (percent in 49..51) 1.5.dp else 1.dp
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .height(tickHeight)
                        .background(tickColor),
                )
            }
        }
    }
}

@Composable
private fun GestureStatusPill(
    feedback: GestureFeedbackState,
    modifier: Modifier = Modifier,
) {
    val palette = MaterialTheme.themePalette
    val isKinetic = MaterialTheme.appTheme.isKineticTheme
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    val accentColor = palette.focusRing
    val textShadow = if (glassEnabled) null else Shadow(Color.Black.copy(alpha = 0.85f), blurRadius = 8f)

    val message = feedback.messageRes?.let { stringResource(it, *feedback.messageArgs.toTypedArray()) }
        ?: feedback.message.orEmpty()
    val secondaryMessage = feedback.secondaryMessageRes?.let {
        stringResource(it, *feedback.secondaryMessageArgs.toTypedArray())
    } ?: feedback.secondaryMessage

    val icon = when (feedback.icon) {
        GestureFeedbackIcon.Speed, GestureFeedbackIcon.SeekForward -> Icons.Rounded.FastForward
        GestureFeedbackIcon.SeekBackward -> Icons.Rounded.FastRewind
        GestureFeedbackIcon.VideoZoom -> Icons.Rounded.ZoomOutMap
        else -> null
    }
    val iconAfterText = feedback.icon == GestureFeedbackIcon.SeekForward

    Row(
        modifier = modifier
            .gestureHudGlass(CircleShape)
            .clip(CircleShape)
            .liquidMercurySweep(
                enabled = glassEnabled && isKinetic && feedback.icon == GestureFeedbackIcon.Speed,
                palette = palette,
                triggerKey = feedback.icon to message,
            )
            .kineticTextShimmer(
                enabled = !glassEnabled && isKinetic && feedback.icon == GestureFeedbackIcon.Speed,
                accentColor = accentColor,
                triggerKey = feedback.icon to message,
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && !iconAfterText) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = message,
            color = Color.White,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                shadow = textShadow,
            ),
            maxLines = 1,
            softWrap = false,
        )
        secondaryMessage?.let {
            Text(
                text = "·",
                color = Color.White.copy(alpha = 0.45f),
                style = MaterialTheme.nuvioTypeScale.labelSm.copy(shadow = textShadow),
            )
            Text(
                text = it,
                color = feedback.secondaryMessageColor ?: Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    shadow = textShadow,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
        if (icon != null && iconAfterText) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
