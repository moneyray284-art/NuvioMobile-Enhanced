package com.nuvio.app.features.player.skip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.LocalAppTheme
import com.nuvio.app.core.ui.LocalThemePalette
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.core.ui.isKineticTheme
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.player.NEXT_EPISODE_AUTOPLAY_COUNTDOWN_SECONDS
import com.nuvio.app.features.player.STILL_WATCHING_COUNTDOWN_SECONDS
import com.nuvio.app.features.player.glassOutline
import com.nuvio.app.features.player.sanitizeAutoPlaySourceName
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_episode_title_format
import nuvio.composeapp.generated.resources.details_more_like_this
import nuvio.composeapp.generated.resources.player_credits_pip_continue_watching
import nuvio.composeapp.generated.resources.player_credits_pip_expand_video
import nuvio.composeapp.generated.resources.player_credits_pip_play_now
import nuvio.composeapp.generated.resources.player_credits_pip_watch_credits
import nuvio.composeapp.generated.resources.player_next_episode
import nuvio.composeapp.generated.resources.player_next_episode_finding_source
import nuvio.composeapp.generated.resources.player_still_watching_countdown
import nuvio.composeapp.generated.resources.player_still_watching_exit
import nuvio.composeapp.generated.resources.player_still_watching_title
import org.jetbrains.compose.resources.stringResource

private val WhitespaceRegex = Regex("\\s+")

internal data class CreditsPipVideoBounds(
    val x: Dp,
    val y: Dp,
    val width: Dp,
    val height: Dp,
    val isLandscape: Boolean,
)

@Composable
internal fun rememberCreditsPipVideoBounds(
    layoutWidth: Dp,
    layoutHeight: Dp,
): CreditsPipVideoBounds {
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = safePadding.calculateLeftPadding(layoutDirection)
    val safeEnd = safePadding.calculateRightPadding(layoutDirection)
    val safeTop = safePadding.calculateTopPadding()
    val isLandscape = layoutWidth >= layoutHeight

    return remember(layoutWidth, layoutHeight, safeStart, safeEnd, safeTop, isLandscape) {
        if (isLandscape) {
            val pipWidth = (layoutWidth * 0.34f).coerceIn(176.dp, 280.dp)
            val pipHeight = pipWidth * (9f / 16f)
            CreditsPipVideoBounds(
                x = maxOf(safeStart, 16.dp) + 8.dp,
                y = maxOf(safeTop, 16.dp) + 8.dp,
                width = pipWidth,
                height = pipHeight,
                isLandscape = true,
            )
        } else {
            val horizontalMargin = 16.dp
            val availableWidth = (layoutWidth - safeStart - safeEnd - horizontalMargin * 2).coerceAtLeast(160.dp)
            val pipWidth = availableWidth.coerceAtMost(320.dp)
            val pipHeight = pipWidth * (9f / 16f)
            CreditsPipVideoBounds(
                x = (layoutWidth - pipWidth) / 2f,
                y = maxOf(safeTop, 20.dp) + 12.dp,
                width = pipWidth,
                height = pipHeight,
                isLandscape = false,
            )
        }
    }
}

/**
 * Ambient blurred backdrop rendered behind the shrunk video during Credits PiP.
 * Always heavily blurred so upcoming episode stills never spoil the viewer.
 */
@Composable
internal fun CreditsPipBackdrop(
    visible: Boolean,
    artworkUrl: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(320)),
        exit = fadeOut(animationSpec = tween(220)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090B10)),
        ) {
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(26.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF090B10).copy(alpha = 0.50f),
                                Color(0xFF090B10).copy(alpha = 0.72f),
                                Color(0xFF090B10).copy(alpha = 0.94f),
                            ),
                        ),
                    ),
            )
        }
    }
}

/**
 * Interactive overlay sitting directly over the shrunk PiP video bounds.
 * Tapping anywhere expands back to fullscreen; shows only a tiny expand icon in the corner.
 */
@Composable
internal fun CreditsPipVideoOverlay(
    visible: Boolean,
    bounds: CreditsPipVideoBounds,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(260)),
        exit = fadeOut(animationSpec = tween(160)),
        modifier = modifier
            .offset(x = bounds.x, y = bounds.y)
            .size(width = bounds.width, height = bounds.height),
    ) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
                .clickable(onClick = onExpand),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = stringResource(Res.string.player_credits_pip_expand_video),
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
internal fun BoxScope.SeriesCreditsPipOverlay(
    visible: Boolean,
    nextEpisode: NextEpisodeInfo?,
    isLandscape: Boolean,
    isAutoPlaySearching: Boolean,
    autoPlaySourceName: String?,
    autoPlayCountdownSec: Int?,
    stillWatchingCountdownSec: Int?,
    glassEnabled: Boolean,
    onPlayNext: () -> Unit,
    onWatchCredits: () -> Unit,
    blurUnwatchedEpisodes: Boolean = false,
    autoPlayCountdownTotalSec: Int = NEXT_EPISODE_AUTOPLAY_COUNTDOWN_SECONDS,
) {
    if (nextEpisode == null) return
    PlatformBackHandler(enabled = visible, onBack = onWatchCredits)

    val isStillWatching = stillWatchingCountdownSec != null
    val activeCountdownSec = stillWatchingCountdownSec ?: autoPlayCountdownSec
    val isKineticTheme = LocalAppTheme.current.isKineticTheme
    val palette = LocalThemePalette.current
    val sanitizedSourceName = remember(autoPlaySourceName) {
        sanitizeAutoPlaySourceName(autoPlaySourceName)
    }

    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val safeEnd = maxOf(safePadding.calculateRightPadding(layoutDirection), 16.dp)
    val safeStart = maxOf(safePadding.calculateLeftPadding(layoutDirection), 16.dp)
    val safeBottom = maxOf(safePadding.calculateBottomPadding(), 16.dp)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(260)),
        exit = fadeOut(animationSpec = tween(180)),
        modifier = Modifier
            .align(if (isLandscape) Alignment.BottomEnd else Alignment.BottomCenter)
            .padding(
                start = if (isLandscape) 24.dp else safeStart,
                end = safeEnd + if (isLandscape) 8.dp else 0.dp,
                bottom = safeBottom + if (isLandscape) 8.dp else 6.dp,
            ),
    ) {
        val synopsis = remember(nextEpisode.overview, blurUnwatchedEpisodes, nextEpisode.isWatched) {
            if (blurUnwatchedEpisodes && !nextEpisode.isWatched) {
                null
            } else {
                nextEpisode.overview
                    ?.trim()
                    ?.replace(WhitespaceRegex, " ")
                    ?.takeIf { it.isNotEmpty() }
            }
        }
        val alignStart = !isLandscape || synopsis != null
        val horizontalAlignment = if (alignStart) Alignment.Start else Alignment.End
        val textAlign = if (alignStart) TextAlign.Start else TextAlign.End

        Column(
            modifier = if (isLandscape) {
                Modifier.widthIn(max = 360.dp)
            } else {
                Modifier.fillMaxWidth()
            },
            horizontalAlignment = horizontalAlignment,
        ) {
            // Header row: eyebrow + countdown chip + source
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isStillWatching) {
                        stringResource(Res.string.player_still_watching_title)
                    } else {
                        stringResource(Res.string.player_next_episode).uppercase()
                    },
                    color = when {
                        isKineticTheme -> palette.focusRing
                        isStillWatching -> Color(0xFFFBBF24)
                        else -> Color(0xFF7DD3FC)
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                )
                if (activeCountdownSec != null) {
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (isStillWatching) {
                                stringResource(Res.string.player_still_watching_countdown, activeCountdownSec)
                            } else {
                                "${activeCountdownSec}s"
                            },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                    }
                }
                if (isLandscape && !isStillWatching) {
                    val sourceLabel = when {
                        isAutoPlaySearching -> stringResource(Res.string.player_next_episode_finding_source)
                        !sanitizedSourceName.isNullOrBlank() -> "via $sanitizedSourceName"
                        else -> null
                    }
                    if (sourceLabel != null) {
                        Text(
                            text = sourceLabel,
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Episode title and optional 2-line synopsis (suppressed for unwatched episodes when spoiler blur is enabled)
            val episodeTitle = if (nextEpisode.title.isNotBlank()) {
                stringResource(
                    Res.string.compose_player_episode_title_format,
                    nextEpisode.season,
                    nextEpisode.episode,
                    nextEpisode.title,
                )
            } else {
                "S${nextEpisode.season} E${nextEpisode.episode}"
            }
            Text(
                text = episodeTitle,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
            )

            if (synopsis != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = synopsis,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign,
                )
            }

            Spacer(modifier = Modifier.height(if (synopsis != null) 12.dp else 14.dp))

            SeriesCreditsActions(
                episodeKey = nextEpisode.videoId,
                visible = visible,
                autoPlayCountdownSec = autoPlayCountdownSec,
                stillWatchingCountdownSec = stillWatchingCountdownSec,
                autoPlayCountdownTotalSec = autoPlayCountdownTotalSec,
                glassEnabled = glassEnabled,
                onPlayNext = onPlayNext,
                onWatchCredits = onWatchCredits,
                modifier = if (isLandscape) Modifier.align(Alignment.End) else Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Watch credits and Play now, which fills up until the next episode starts by itself. */
@Composable
internal fun SeriesCreditsActions(
    episodeKey: String,
    visible: Boolean,
    autoPlayCountdownSec: Int?,
    stillWatchingCountdownSec: Int?,
    glassEnabled: Boolean,
    onPlayNext: () -> Unit,
    onWatchCredits: () -> Unit,
    modifier: Modifier = Modifier,
    autoPlayCountdownTotalSec: Int = NEXT_EPISODE_AUTOPLAY_COUNTDOWN_SECONDS,
    sameWidth: Boolean = false,
) {
    fun RowScope.share(): Modifier = if (sameWidth) Modifier.weight(1f).heightIn(min = 44.dp) else Modifier

    val isStillWatching = stillWatchingCountdownSec != null
    val activeCountdownSec = stillWatchingCountdownSec ?: autoPlayCountdownSec
    val isKineticTheme = LocalAppTheme.current.isKineticTheme
    val palette = LocalThemePalette.current

    val countdownProgress = remember(episodeKey) { Animatable(0f) }
    var reduceMotionActive by remember { mutableStateOf(false) }
    val totalCountdownSec = if (isStillWatching) {
        STILL_WATCHING_COUNTDOWN_SECONDS
    } else {
        autoPlayCountdownTotalSec.coerceAtLeast(1)
    }

    LaunchedEffect(
        episodeKey,
        visible,
        activeCountdownSec != null,
        isStillWatching,
        totalCountdownSec,
    ) {
        reduceMotionActive = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        val remainingSec = activeCountdownSec
        if (!visible || remainingSec == null || isStillWatching) {
            countdownProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val initialFraction = ((totalCountdownSec - remainingSec).toFloat() / totalCountdownSec.toFloat())
            .coerceIn(0f, 1f)
        val remainingMillis = (remainingSec.coerceAtLeast(1) * 1_000)
        countdownProgress.snapTo(initialFraction)
        countdownProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = remainingMillis,
                easing = LinearEasing,
            ),
        )
    }

    val showCountdownFill = !isStillWatching && autoPlayCountdownSec != null && !reduceMotionActive
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val secondaryShape = RoundedCornerShape(12.dp)
        Box(
            modifier = share()
                .clip(secondaryShape)
                .then(
                    if (glassEnabled) {
                        Modifier
                            .ambientLiquidGlass(
                                shape = secondaryShape,
                                tint = Color(0xFF19191C).copy(alpha = 0.56f),
                                fallback = Color.White.copy(alpha = 0.14f),
                                blurRadius = 16.dp,
                                refractionHeight = 8.dp,
                                refractionAmount = 10.dp,
                            )
                            .glassOutline(1.dp, Color.White.copy(alpha = 0.22f), secondaryShape)
                    } else {
                        Modifier
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), secondaryShape)
                    },
                )
                .clickable(onClick = onWatchCredits)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isStillWatching) {
                    stringResource(Res.string.player_still_watching_exit)
                } else {
                    stringResource(Res.string.player_credits_pip_watch_credits)
                },
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val primaryShape = RoundedCornerShape(12.dp)
        val primaryFillBase = when {
            !showCountdownFill -> Color.White
            isKineticTheme -> Color(0xFF14161D).copy(alpha = 0.78f)
            else -> Color.White.copy(alpha = 0.22f)
        }
        val primaryTextColor = if (showCountdownFill) {
            Color.White
        } else {
            Color.Black
        }
        Row(
            modifier = share()
                .clip(primaryShape)
                .background(primaryFillBase)
                .border(1.dp, Color.White.copy(alpha = 0.28f), primaryShape)
                .drawBehind {
                    if (!showCountdownFill) return@drawBehind
                    if (isKineticTheme) {
                        drawRect(Brush.horizontalGradient(palette.accentGradient, startX = 0f, endX = size.width), alpha = 0.20f)
                    }
                    val p = countdownProgress.value.coerceIn(0f, 1f)
                    if (p <= 0f || size.width <= 0f || size.height <= 0f) return@drawBehind
                    val fillW = size.width * p
                    if (isKineticTheme) {
                        drawRect(
                            brush = Brush.horizontalGradient(palette.accentGradient, startX = 0f, endX = size.width),
                            size = Size(width = fillW, height = size.height),
                        )
                    } else {
                        drawRect(
                            color = Color.White.copy(alpha = 0.32f),
                            size = Size(width = fillW, height = size.height),
                        )
                    }
                }
                .clickable(onClick = onPlayNext)
                .then(
                    if (showCountdownFill && isKineticTheme && palette.onSecondary != primaryTextColor) {
                        // The words turn dark where the bright metal has reached them.
                        Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    color = palette.onSecondary,
                                    size = Size(size.width * countdownProgress.value.coerceIn(0f, 1f), size.height),
                                    blendMode = BlendMode.SrcIn,
                                )
                            }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = primaryTextColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (isStillWatching) {
                    stringResource(Res.string.player_credits_pip_continue_watching)
                } else {
                    stringResource(Res.string.player_credits_pip_play_now)
                },
                color = primaryTextColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun BoxScope.MovieCreditsPipOverlay(
    visible: Boolean,
    recommendations: List<MetaPreview>,
    isLandscape: Boolean,
    glassEnabled: Boolean,
    onOpenRecommendation: (MetaPreview) -> Unit,
    onWatchCredits: () -> Unit,
) {
    if (recommendations.isEmpty()) return
    PlatformBackHandler(enabled = visible, onBack = onWatchCredits)

    val isKineticTheme = LocalAppTheme.current.isKineticTheme
    val palette = LocalThemePalette.current
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val safeEnd = maxOf(safePadding.calculateRightPadding(layoutDirection), 16.dp)
    val safeStart = maxOf(safePadding.calculateLeftPadding(layoutDirection), 16.dp)
    val safeBottom = maxOf(safePadding.calculateBottomPadding(), 16.dp)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(260)),
        exit = fadeOut(animationSpec = tween(180)),
        modifier = Modifier
            .align(if (isLandscape) Alignment.BottomEnd else Alignment.BottomCenter)
            .padding(
                start = if (isLandscape) 24.dp else safeStart,
                end = safeEnd + if (isLandscape) 8.dp else 0.dp,
                bottom = safeBottom + if (isLandscape) 6.dp else 6.dp,
            ),
    ) {
        Column(
            modifier = if (isLandscape) {
                Modifier.widthIn(max = 360.dp)
            } else {
                Modifier.fillMaxWidth()
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(Res.string.details_more_like_this).uppercase(),
                    color = if (isKineticTheme) palette.focusRing else Color(0xFF7DD3FC),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                )
                val buttonShape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(buttonShape)
                        .then(
                            if (glassEnabled) {
                                Modifier
                                    .ambientLiquidGlass(
                                        shape = buttonShape,
                                        tint = Color(0xFF19191C).copy(alpha = 0.56f),
                                        fallback = Color.White.copy(alpha = 0.14f),
                                        blurRadius = 14.dp,
                                        refractionHeight = 6.dp,
                                        refractionAmount = 8.dp,
                                    )
                                    .glassOutline(1.dp, Color.White.copy(alpha = 0.22f), buttonShape)
                            } else {
                                Modifier
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.20f), buttonShape)
                            },
                        )
                        .clickable(onClick = onWatchCredits)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.player_credits_pip_watch_credits),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                contentPadding = PaddingValues(end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(recommendations, key = { "${it.type}:${it.id}" }) { preview ->
                    MovieCreditsPoster(preview, onClick = { onOpenRecommendation(preview) }, modifier = Modifier.width(76.dp))
                }
            }
        }
    }
}

@Composable
internal fun MovieCreditsPoster(preview: MetaPreview, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier = modifier.clip(shape).clickable(onClick = onClick)) {
        AsyncImage(
            model = preview.poster ?: preview.banner,
            contentDescription = preview.name,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(76f / 112f)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), shape),
            contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = preview.name,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Medium,
        )
    }
}
