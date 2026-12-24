package com.nuvio.app.features.player.skip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.LocalAppTheme
import com.nuvio.app.core.ui.LocalThemePalette
import com.nuvio.app.core.ui.isKineticTheme
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_skip
import nuvio.composeapp.generated.resources.player_skip_intro
import nuvio.composeapp.generated.resources.player_skip_outro
import nuvio.composeapp.generated.resources.player_skip_recap
import nuvio.composeapp.generated.resources.player_skip_movie_credits
import nuvio.composeapp.generated.resources.player_skip_to_post_credits
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.features.player.PlayerGlassSurfaceTint
import com.nuvio.app.features.player.PlayerGlassText
import com.nuvio.app.features.player.glassOutline
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.time.TimeSource

private object FixedMotionDurationScale : MotionDurationScale {
    override val scaleFactor: Float = 1f
}

private val SkipButtonCorner = 16.dp

/** What the player last reported. */
@Immutable
data class SkipButtonPlayback(
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val speed: Float,
)

/** Carries [into] on between two reports of the position, in steps too small to notice. */
@Composable
private fun FollowInterval(interval: SkipInterval, playback: SkipButtonPlayback, into: MutableFloatState) {
    LaunchedEffect(interval) { into.floatValue = 0f }
    LaunchedEffect(interval, playback) {
        val lengthMs = ((interval.endTime - interval.startTime) * 1000.0).toLong().coerceAtLeast(1L)
        val stepMs = fuseStepMs(lengthMs)
        val since = TimeSource.Monotonic.markNow()
        while (true) {
            val passedMs = since.elapsedNow().inWholeMilliseconds
            val ahead = if (playback.isPlaying) (passedMs.coerceAtMost(LongestGuessMs) * playback.speed).toLong() else 0L
            val next = skipIntervalProgress(interval, playback.positionMs + ahead, playback.durationMs) ?: return@LaunchedEffect
            // A report slightly behind the last guess does not send the fuse back; a jump back in the film does.
            if (next > into.floatValue || (into.floatValue - next) * lengthMs > SeekBackMs) into.floatValue = next
            if (!playback.isPlaying || passedMs >= LongestGuessMs) return@LaunchedEffect
            delay(stepMs)
        }
    }
}

private const val LongestGuessMs = 500L
private const val SeekBackMs = 1_000f

@Composable
fun SkipIntroButton(
    interval: SkipInterval?,
    dismissed: Boolean,
    controlsVisible: Boolean,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    skipsToPostCredits: Boolean = false,
    overlayEnabled: Boolean = true,
    keepVisibleWhenHudHidden: Boolean = false,
    glassEnabled: Boolean = true,
    /** The same clear glass as the player's buttons instead of a dark one. */
    clearGlass: Boolean = false,
    /** Where the film is, for a button that stays as long as the interval does. Only this button reads it. */
    playback: (() -> SkipButtonPlayback)? = null,
) {
    var lastType by remember { mutableStateOf(interval?.type) }
    var lastSkipsToPostCredits by remember { mutableStateOf(skipsToPostCredits) }
    val canSkip = interval?.internalSkipAction(emptyList()) != null
    if (canSkip) {
        lastType = interval?.type
        lastSkipsToPostCredits = skipsToPostCredits
    }
    val shouldShow = overlayEnabled && canSkip && (!dismissed || controlsVisible)

    var autoHidden by remember { mutableStateOf(false) }
    var manuallyDismissed by remember { mutableStateOf(false) }
    var reduceMotionActive by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val isKineticTheme = LocalAppTheme.current.isKineticTheme
    val palette = LocalThemePalette.current

    // Reset auto-hide and progress when interval category changes (opening/ending/recap),
    // but not when the same category switches provider (e.g. op[aniskip] -> intro[chapters]).
    val intervalCategory = interval?.type?.let { segmentCategory(it) }
    LaunchedEffect(intervalCategory) {
        autoHidden = false
        manuallyDismissed = false
        progress.snapTo(0f)
    }

    LaunchedEffect(dismissed) {
        if (!dismissed) {
            if (!manuallyDismissed) {
                autoHidden = false
                progress.snapTo(0f)
            }
        } else {
            manuallyDismissed = true
        }
    }

    LaunchedEffect(shouldShow, autoHidden, controlsVisible, keepVisibleWhenHudHidden) {
        reduceMotionActive = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (shouldShow && !autoHidden && !controlsVisible && !keepVisibleWhenHudHidden) {
            withContext(FixedMotionDurationScale) {
                progress.animateTo(
                    1f,
                    animationSpec = tween(
                        durationMillis = ((1f - progress.value) * 10000).toInt().coerceAtLeast(1),
                        easing = LinearEasing,
                    ),
                )
            }
            autoHidden = true
        }
    }

    val isVisible = shouldShow && (!autoHidden || controlsVisible || keepVisibleWhenHudHidden)
    val timerActive = shouldShow && !autoHidden && !controlsVisible && !keepVisibleWhenHudHidden && !dismissed
    // A button that stays for the whole interval has no timer of its own, so it follows the film.
    val intervalProgress = remember { mutableFloatStateOf(0f) }
    val followed = playback?.takeIf { isKineticTheme && keepVisibleWhenHudHidden && isVisible && !reduceMotionActive }?.invoke()
    val intervalLit = followed != null && interval != null &&
        skipIntervalProgress(interval, followed.positionMs, followed.durationMs) != null
    if (intervalLit) FollowInterval(interval!!, followed!!, intervalProgress)
    val fuseEnabled = isKineticTheme && !reduceMotionActive && (timerActive || intervalLit)

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (dragging) snap() else tween(160),
        label = "skip_intro_swipe",
    )
    val dismissThreshold = with(LocalDensity.current) { 60.dp.toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val swipeEnabled = isVisible && !controlsVisible
    val iconTint = if (isKineticTheme) palette.focusRing else Color.White

    LaunchedEffect(isVisible, controlsVisible) {
        if (isVisible) {
            dragging = false
            dragOffsetX = 0f
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = scaleIn(tween(300), initialScale = 0.8f),
        exit = scaleOut(tween(200), targetScale = 0.8f),
        modifier = modifier,
    ) {
        val contentAlphaState = transition.animateFloat(
            transitionSpec = { tween(if (targetState == EnterExitState.Visible) 300 else 200) },
            label = "skip_intro_alpha",
        ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
        val shape = RoundedCornerShape(SkipButtonCorner)
        CompositionLocalProvider(LocalNativeGlassAlphaState provides contentAlphaState) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                    .graphicsLayer {
                        alpha = contentAlphaState.value
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                .clip(shape)
                .then(
                    if (glassEnabled) {
                        Modifier
                            .ambientLiquidGlass(
                                shape = shape,
                                tint = if (clearGlass) PlayerGlassSurfaceTint else Color(0xFF19191C).copy(alpha = 0.56f),
                                fallback = Color(0xFF19191C).copy(alpha = 0.88f),
                                blurRadius = 20.dp,
                                refractionHeight = 10.dp,
                                refractionAmount = 14.dp,
                            )
                            .glassOutline(1.dp, Color.White.copy(alpha = 0.16f), shape)
                    } else {
                        Modifier
                            .background(Color(0xFF19191C).copy(alpha = 0.88f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                    },
                )
                .then(
                    if (fuseEnabled) {
                        Modifier.kineticFuse(palette, SkipButtonCorner) {
                            if (intervalLit) intervalProgress.floatValue else progress.value
                        }
                    } else {
                        Modifier
                    },
                )
                .pointerInput(swipeEnabled, dismissThreshold) {
                    if (!swipeEnabled) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragOffsetX = animatedOffsetX
                            dragging = true
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffsetX += amount
                        },
                        onDragEnd = {
                            dragging = false
                            if (kotlin.math.abs(dragOffsetX) >= dismissThreshold) {
                                currentOnDismiss()
                            } else {
                                dragOffsetX = 0f
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            dragOffsetX = 0f
                        },
                    )
                }
                .semantics {
                    if (swipeEnabled) dismiss { currentOnDismiss(); true }
                }
                .clickable(enabled = canSkip) { onSkip() },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
                PlayerGlassText(
                    text = skipLabel(lastType, lastSkipsToPostCredits),
                    style = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    shadowed = glassEnabled && clearGlass,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (timerActive && !fuseEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Color.White.copy(alpha = 0.15f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.value)
                                .height(2.dp)
                                .background(Color.White.copy(alpha = 0.85f)),
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun skipLabel(type: String?, skipsToPostCredits: Boolean): String =
    when (type?.lowercase()) {
        "intro", "op", "mixed-op" -> stringResource(Res.string.player_skip_intro)
        "outro", "ed", "mixed-ed", "credits" -> stringResource(
            if (skipsToPostCredits) Res.string.player_skip_to_post_credits else Res.string.player_skip_outro,
        )
        "recap" -> stringResource(Res.string.player_skip_recap)
        "movie-credits" -> stringResource(
            if (skipsToPostCredits) Res.string.player_skip_to_post_credits else Res.string.player_skip_movie_credits,
        )
        else -> stringResource(Res.string.player_skip)
    }
