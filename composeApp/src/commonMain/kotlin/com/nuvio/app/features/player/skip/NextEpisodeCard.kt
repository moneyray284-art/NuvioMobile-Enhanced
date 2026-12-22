package com.nuvio.app.features.player.skip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalAppTheme
import com.nuvio.app.core.ui.LocalThemePalette
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import kotlin.math.roundToInt
import com.nuvio.app.core.ui.isKineticTheme
import com.nuvio.app.features.player.NEXT_EPISODE_AUTOPLAY_COUNTDOWN_SECONDS
import com.nuvio.app.features.player.STILL_WATCHING_COUNTDOWN_SECONDS
import com.nuvio.app.features.player.glassOutline
import com.nuvio.app.features.player.sanitizeAutoPlaySourceName
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_episode_title_format
import nuvio.composeapp.generated.resources.detail_btn_play
import nuvio.composeapp.generated.resources.player_next_episode
import nuvio.composeapp.generated.resources.player_next_episode_finding_source
import nuvio.composeapp.generated.resources.player_next_episode_thumbnail
import nuvio.composeapp.generated.resources.player_next_episode_unaired
import nuvio.composeapp.generated.resources.player_still_watching_countdown
import nuvio.composeapp.generated.resources.player_still_watching_exit
import nuvio.composeapp.generated.resources.player_still_watching_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun NextEpisodeCard(
    nextEpisode: NextEpisodeInfo?,
    visible: Boolean,
    isAutoPlaySearching: Boolean,
    autoPlaySourceName: String?,
    autoPlayCountdownSec: Int?,
    stillWatchingCountdownSec: Int?,
    blurred: Boolean,
    onPlayNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    glassEnabled: Boolean = true,
    solidDarkBackground: Boolean = false,
    autoPlayCountdownTotalSec: Int = NEXT_EPISODE_AUTOPLAY_COUNTDOWN_SECONDS,
) {
    if (nextEpisode == null) return

    PlatformBackHandler(enabled = visible, onBack = onDismiss)
    val isPlayable = nextEpisode.hasAired
    val isStillWatching = stillWatchingCountdownSec != null
    val activeCountdownSec = stillWatchingCountdownSec ?: autoPlayCountdownSec
    val isKineticTheme = LocalAppTheme.current.isKineticTheme
    val palette = LocalThemePalette.current
    val sanitizedSourceName = remember(autoPlaySourceName) {
        sanitizeAutoPlaySourceName(autoPlaySourceName)
    }

    var dragOffsetX by remember(nextEpisode.videoId) { mutableFloatStateOf(0f) }
    var dragging by remember(nextEpisode.videoId) { mutableStateOf(false) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = if (dragging) snap() else tween(160),
        label = "next_episode_swipe",
    )
    val dismissThreshold = with(LocalDensity.current) { 60.dp.toPx() }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val countdownProgress = remember(nextEpisode.videoId) { Animatable(0f) }
    var reduceMotionActive by remember { mutableStateOf(false) }
    val totalCountdownSec = if (isStillWatching) {
        STILL_WATCHING_COUNTDOWN_SECONDS
    } else {
        autoPlayCountdownTotalSec.coerceAtLeast(1)
    }

    LaunchedEffect(nextEpisode.videoId, visible) {
        if (visible) {
            dragging = false
            dragOffsetX = 0f
        }
    }

    LaunchedEffect(
        nextEpisode.videoId,
        visible,
        activeCountdownSec != null,
        isStillWatching,
        totalCountdownSec,
    ) {
        reduceMotionActive = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        val remainingSec = activeCountdownSec
        if (!visible || remainingSec == null) {
            countdownProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val initialFraction = ((totalCountdownSec - remainingSec).toFloat() / totalCountdownSec.toFloat())
            .coerceIn(0f, 1f)
        val remainingMillis = remainingSec.coerceAtLeast(1) * 1_000
        countdownProgress.snapTo(initialFraction)
        countdownProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = remainingMillis,
                easing = LinearEasing,
            ),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(animationSpec = tween(260), initialOffsetX = { it / 2 }) +
            fadeIn(animationSpec = tween(220)),
        exit = slideOutHorizontally(animationSpec = tween(200), targetOffsetX = { it / 2 }) +
            fadeOut(animationSpec = tween(160)),
        modifier = modifier,
    ) {
        @OptIn(ExperimentalAnimationApi::class)
        val cardGlassAlpha = transition.animateFloat(
            transitionSpec = {
                tween(if (targetState == EnterExitState.Visible) 220 else 160)
            },
            label = "next_episode_card_glass_alpha",
        ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
        val shape = RoundedCornerShape(16.dp)
        val liquidMercuryEnabled = isKineticTheme && !isStillWatching && activeCountdownSec != null && !reduceMotionActive
        CompositionLocalProvider(LocalNativeGlassAlphaState provides cardGlassAlpha) {
            Row(
                modifier = Modifier
                    .widthIn(max = if (isStillWatching) 368.dp else 336.dp)
                    .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
                    .clip(shape)
                .then(
                    if (solidDarkBackground) {
                        Modifier
                            .background(Color(0xFF191919).copy(alpha = 0.94f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                    } else if (glassEnabled) {
                        Modifier
                            .ambientLiquidGlass(
                                shape = shape,
                                tint = Color(0xFF19191C).copy(alpha = 0.56f),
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
                .drawBehind {
                    if (!liquidMercuryEnabled) return@drawBehind
                    val p = countdownProgress.value.coerceIn(0f, 1f)
                    if (p <= 0f || size.width <= 0f || size.height <= 0f) return@drawBehind

                    val fillW = size.width * p
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                palette.secondary.copy(alpha = 0.08f),
                                palette.secondary.copy(alpha = 0.24f),
                                palette.focusRing.copy(alpha = 0.40f),
                            ),
                            startX = 0f,
                            endX = fillW.coerceAtLeast(1f),
                        ),
                        size = Size(width = fillW, height = size.height),
                    )

                    val edgeAlpha = when {
                        p < 0.05f -> p / 0.05f
                        p > 0.95f -> (1f - p) / 0.05f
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
                        val meniscusPx = 1.8.dp.toPx()
                        drawLine(
                            color = Color.White.copy(alpha = 0.88f * edgeAlpha),
                            start = Offset(fillW, 0f),
                            end = Offset(fillW, size.height),
                            strokeWidth = meniscusPx,
                        )
                    }
                }
                .pointerInput(nextEpisode.videoId, visible, dismissThreshold) {
                    if (!visible) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragOffsetX = animatedOffsetX
                            dragging = true
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragOffsetX = (dragOffsetX + amount).coerceAtLeast(0f)
                        },
                        onDragEnd = {
                            dragging = false
                            if (dragOffsetX >= dismissThreshold) {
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
                    if (visible) dismiss { currentOnDismiss(); true }
                }
                .clickable(enabled = visible) { if (isPlayable) onPlayNext() }
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Thumbnail with episode badge
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            ) {
                AsyncImage(
                    model = nextEpisode.thumbnail,
                    contentDescription = stringResource(Res.string.player_next_episode_thumbnail),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurred) Modifier.blur(18.dp) else Modifier),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.42f),
                                ),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "S${nextEpisode.season} E${nextEpisode.episode}",
                        color = Color.White.copy(alpha = 0.95f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 11.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Info column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (isStillWatching) {
                            stringResource(Res.string.player_still_watching_title)
                        } else {
                            stringResource(Res.string.player_next_episode)
                        },
                        color = if (!isStillWatching && isKineticTheme) {
                            palette.focusRing
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    if (!isStillWatching && autoPlayCountdownSec != null) {
                        Box(
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "${autoPlayCountdownSec}s",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                lineHeight = 12.sp,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = if (isStillWatching) {
                        stringResource(
                            Res.string.compose_player_episode_title_format,
                            nextEpisode.season,
                            nextEpisode.episode,
                            nextEpisode.title,
                        )
                    } else {
                        nextEpisode.title.takeIf { it.isNotBlank() }
                            ?: stringResource(
                                Res.string.compose_player_episode_title_format,
                                nextEpisode.season,
                                nextEpisode.episode,
                                "",
                            )
                    },
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                )

                val subtitle = when {
                    isStillWatching && stillWatchingCountdownSec != null ->
                        stringResource(Res.string.player_still_watching_countdown, stillWatchingCountdownSec)
                    !isPlayable && !nextEpisode.unairedMessage.isNullOrBlank() ->
                        nextEpisode.unairedMessage
                    isAutoPlaySearching ->
                        stringResource(Res.string.player_next_episode_finding_source)
                    !sanitizedSourceName.isNullOrBlank() ->
                        "via $sanitizedSourceName"
                    else -> null
                }
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Action cluster
            if (isStillWatching) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable(enabled = visible) { if (isPlayable) onPlayNext() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = if (isPlayable) Color.White else Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(Res.string.detail_btn_play),
                        color = if (isPlayable) Color.White else Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 3.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable(enabled = visible, onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(Res.string.player_still_watching_exit),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 3.dp),
                    )
                }
            } else {
                if (isPlayable) {
                    val ringColor = if (isKineticTheme) palette.focusRing else Color.White
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(enabled = visible, onClick = onPlayNext),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = 2.2.dp.toPx()
                            val inset = strokePx / 2f + 1.dp.toPx()
                            val arcSize = Size(
                                width = (size.width - inset * 2f).coerceAtLeast(0f),
                                height = (size.height - inset * 2f).coerceAtLeast(0f),
                            )
                            drawArc(
                                color = Color.White.copy(alpha = 0.16f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx),
                            )
                            if (autoPlayCountdownSec != null) {
                                val remainingFraction = (1f - countdownProgress.value).coerceIn(0f, 1f)
                                drawArc(
                                    color = ringColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * remainingFraction,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(Res.string.detail_btn_play),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.player_next_episode_unaired),
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(enabled = visible, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.player_still_watching_exit),
                        tint = Color.White.copy(alpha = 0.68f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        }
    }
}
