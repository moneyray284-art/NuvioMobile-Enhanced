package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.features.livetv.formatLiveTvEpgTime
import com.nuvio.app.features.details.MetaPerson
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.compose_player_chapter_remaining
import nuvio.composeapp.generated.resources.compose_player_close
import nuvio.composeapp.generated.resources.compose_player_ends_at
import nuvio.composeapp.generated.resources.compose_player_episode_code_full
import nuvio.composeapp.generated.resources.compose_player_lock_controls
import nuvio.composeapp.generated.resources.compose_player_paused
import nuvio.composeapp.generated.resources.compose_player_seek_back_seconds
import nuvio.composeapp.generated.resources.compose_player_seek_forward_seconds
import nuvio.composeapp.generated.resources.compose_player_show_elapsed_time
import nuvio.composeapp.generated.resources.compose_player_show_remaining_time
import nuvio.composeapp.generated.resources.compose_player_tap_to_resume
import nuvio.composeapp.generated.resources.compose_player_tap_to_unlock
import nuvio.composeapp.generated.resources.compose_player_unlock_controls
import nuvio.composeapp.generated.resources.home_continue_watching_hours_minutes_left
import nuvio.composeapp.generated.resources.home_continue_watching_minutes_left
import nuvio.composeapp.generated.resources.mini_player_pause
import nuvio.composeapp.generated.resources.mini_player_play
import nuvio.composeapp.generated.resources.player_cast
import nuvio.composeapp.generated.resources.player_resume_playback
import nuvio.composeapp.generated.resources.player_show_controls
import org.jetbrains.compose.resources.stringResource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Clock

@Composable
internal fun CinemaBufferingIndicator() {
    val rotation by rememberInfiniteTransition(label = "cinemaBuffering").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
        ),
        label = "cinemaBufferingRotation",
    )
    val cometBrush = remember {
        Brush.sweepGradient(
            0.0f to Color.Transparent,
            0.22f to Color.Transparent,
            0.62f to Color.White.copy(alpha = 0.45f),
            0.91f to Color.White,
            0.96f to Color.White,
            1.0f to Color.Transparent,
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .playerLiquidGlass(
                    shape = CircleShape,
                    blurRadius = 14.dp,
                    refractionHeight = 5.dp,
                    refractionAmount = 7.dp,
                    tint = Color(0xFF0E0F13).copy(alpha = 0.34f),
                    fallback = Color(0xFF0E0F13).copy(alpha = 0.46f),
                    backdropOpacity = 1f,
                    rim = false,
                    isControl = false,
                )
                .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(36.dp)
                    .rotate(rotation),
            ) {
                val strokeWidth = 3.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset(
                    x = (size.width - diameter) / 2f,
                    y = (size.height - diameter) / 2f,
                )
                val arcSize = Size(diameter, diameter)
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawArc(
                    brush = cometBrush,
                    startAngle = 80f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
internal fun CinemaPauseIdleOverlay(
    title: String,
    titleLogo: String?,
    showTitleLogo: Boolean,
    isEpisode: Boolean,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    detailsLine: String?,
    synopsis: String?,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var logoLoadError by remember(titleLogo) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val accentColor = MaterialTheme.nuvio.colors.accent
    val accentBrush = MaterialTheme.themePalette.accentBrush()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        // Subtle base scrim so bright frames stay legible without darkening the whole scene.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f)),
        )
        // Editorial horizontal gradient anchoring content on the start side.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.86f),
                            Color.Black.copy(alpha = 0.44f),
                            Color.Black.copy(alpha = 0.06f),
                        ),
                    ),
                ),
        )
        // Soft bottom vignette for progress bar and subtitle separation.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.65f),
                        ),
                    ),
                ),
        )

        val compactHeight = maxHeight < 420.dp
        val safeInsets = WindowInsets.safeContent.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val safeLeft = safeInsets.calculateLeftPadding(layoutDirection)
        val safeRight = safeInsets.calculateRightPadding(layoutDirection)
        val safeBottom = safeInsets.calculateBottomPadding()
        val contentWidth = minOf(500.dp, (maxWidth - safeLeft - safeRight - 56.dp).coerceAtLeast(0.dp) * 0.56f)
        val metadataLine = buildList {
            if (isEpisode && seasonNumber != null && episodeNumber != null) {
                add("S$seasonNumber E$episodeNumber")
            }
            localizedEpisodeTitle(episodeTitle, episodeNumber)
                ?.takeIf { isEpisode }
                ?.let(::add)
                ?: episodeTitle?.takeIf { isEpisode && it.isNotBlank() }?.let(::add)
            detailsLine?.takeIf(String::isNotBlank)?.let(::add)
        }.joinToString(" · ")

        val validDurationMs = durationMs.coerceAtLeast(0L)
        val clampedPositionMs = positionMs.coerceIn(0L, validDurationMs)
        val progressFraction = if (validDurationMs > 0L) {
            (clampedPositionMs.toFloat() / validDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val remainingMs = (validDurationMs - clampedPositionMs).coerceAtLeast(0L)

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = safeLeft + 28.dp,
                    end = safeRight + 28.dp,
                    bottom = safeBottom + if (compactHeight) 56.dp else 72.dp,
                )
                .widthIn(max = contentWidth),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 8.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                    Text(
                        text = stringResource(Res.string.compose_player_paused).uppercase(),
                        style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = 1,
                    )
                }
                if (metadataLine.isNotBlank()) {
                    Text(
                        text = metadataLine,
                        style = MaterialTheme.nuvioTypeScale.bodySm.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val logoUrl = titleLogo?.takeIf { showTitleLogo && it.isNotBlank() }
            if (logoUrl != null && !logoLoadError) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .height(if (compactHeight) 42.dp else 52.dp)
                        .widthIn(max = contentWidth),
                    onError = { logoLoadError = true },
                )
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.nuvioTypeScale.titleLg.copy(
                        fontSize = if (compactHeight) 25.sp else 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            synopsis?.takeIf(String::isNotBlank)?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.nuvioTypeScale.bodyMd.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 18.sp,
                    ),
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (validDurationMs > 0L) {
                val remainingLabel = formatPauseIdleRemainingLabel(remainingMs)
                val resumeHint = stringResource(Res.string.compose_player_tap_to_resume)
                val progressWidth = minOf(320.dp, contentWidth)
                Column(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .width(progressWidth),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f)),
                    ) {
                        if (progressFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progressFraction)
                                    .clip(CircleShape)
                                    .background(accentBrush),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatPlaybackTime(clampedPositionMs),
                            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                                fontSize = 12.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = "$remainingLabel · $resumeHint",
                            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                                fontSize = 12.sp,
                            ),
                            color = Color.White.copy(alpha = 0.60f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun formatPauseIdleRemainingLabel(remainingMs: Long): String {
    val totalMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(0L)
    val hours = (totalMinutes / 60L).toInt()
    val minutes = (totalMinutes % 60L).toInt()
    return when {
        remainingMs in 1L..59_999L -> stringResource(
            Res.string.compose_player_chapter_remaining,
            formatPlaybackTime(remainingMs),
        )
        hours > 0 -> stringResource(
            Res.string.home_continue_watching_hours_minutes_left,
            hours,
            minutes,
        )
        else -> stringResource(
            Res.string.home_continue_watching_minutes_left,
            minutes,
        )
    }
}

@Composable
internal fun CinemaPlayerControls(
    title: String,
    titleLogo: String?,
    showTitleLogo: Boolean,
    streamTitle: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    synopsis: String?,
    detailsLine: String?,
    castPeople: List<MetaPerson>,
    metadataKey: String,
    qualityPills: List<String>,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    isLocked: Boolean,
    showPlaybackControls: Boolean,
    showRemainingTime: Boolean,
    onRuntimeClick: () -> Unit,
    parentalWarnings: List<ParentalWarning>,
    showParentalGuide: Boolean,
    onParentalGuideAnimationComplete: () -> Unit,
    onInteraction: () -> Unit,
    onLockToggle: () -> Unit,
    onBack: () -> Unit,
    onPartyClick: (() -> Unit)?,
    partyActive: Boolean,
    onTogglePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    skipBackwardSeconds: Int,
    skipForwardSeconds: Int,
    showSkipButtons: Boolean,
    resizeMode: PlayerResizeMode,
    onResizeModeClick: () -> Unit,
    onResizeModeSelected: (PlayerResizeMode) -> Unit = { onResizeModeClick() },
    onNextEpisodeClick: (() -> Unit)?,
    onSpeedClick: (() -> Unit)?,
    speedPickerVisible: Boolean,
    onSpeedSelected: (Float) -> Unit,
    onSpeedPickerDismiss: () -> Unit,
    onSubtitleClick: (() -> Unit)?,
    onAudioClick: (() -> Unit)?,
    onVideoSettingsClick: (() -> Unit)?,
    onCastClick: (() -> Unit)?,
    isCasting: Boolean,
    onPictureInPictureClick: (() -> Unit)?,
    onOrientationToggleClick: (() -> Unit)?,
    isPortraitPlayback: Boolean,
    onInfoClick: (() -> Unit)?,
    onRateClick: (() -> Unit)?,
    userRating: Int?,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    chapters: List<PlayerChapter>,
    onChaptersClick: (() -> Unit)?,
    onLiveChannelsClick: (() -> Unit)?,
    onDiscTitlesClick: (() -> Unit)?,
    qualityLabel: String?,
    onQualityClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onSubmitIntroClick: (() -> Unit)?,
    onSwitchEngineClick: (() -> Unit)?,
    onCustomizeToolbarClick: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onContentAdvisoryClick: (() -> Unit)?,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    horizontalSafePadding: Dp,
    seekPreview: com.nuvio.app.features.player.seekpreview.SeekPreviewController?,
    onTimelineTouchChange: (Boolean) -> Unit,
    onWake: () -> Unit,
    cinemaPopoverDismissTick: Int,
    onMoreMenuOpenChange: (Boolean) -> Unit,
    badges: List<com.nuvio.app.features.streams.StreamBadge>,
    infoOverlayVisible: Boolean,
    onInfoOverlayOpen: () -> Unit,
    onInfoOverlayDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by PlayerSettingsRepository.uiState.collectAsState()
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    val safeHorizontal = horizontalSafePadding + metrics.horizontalPadding
    var moreMenuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showPlaybackControls, infoOverlayVisible) {
        if (!showPlaybackControls || infoOverlayVisible) {
            moreMenuOpen = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val safeInsets = WindowInsets.safeContent.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val safeTop = safeInsets.calculateTopPadding()
        val safeBottom = safeInsets.calculateBottomPadding()
        val safeLeft = safeInsets.calculateLeftPadding(layoutDirection)
        val safeRight = safeInsets.calculateRightPadding(layoutDirection)
        val skipOverlayAnchorCompensationPx = with(LocalDensity.current) {
            (50.dp + 48.dp - 28.dp - 9.dp).toPx()
        }
        val toolbarTopInset = playerToolbarTopInsets(metrics).asPaddingValues().calculateTopPadding()
        val timelineBottomInset = playerTimelineBottomInsets(metrics).asPaddingValues().calculateBottomPadding()
        val cinemaPopoverMaxWidth = minOf(380.dp, (maxWidth - safeLeft - safeRight - 32.dp).coerceAtLeast(0.dp))
        // Allow the overflow card to grow upward into the top time zone while staying clear of the seekbar.
        val cinemaPopoverTopClearance = maxOf(safeTop, toolbarTopInset) + 8.dp
        val cinemaPopoverMaxHeight = (
            maxHeight - cinemaPopoverTopClearance - maxOf(safeBottom, timelineBottomInset) - 100.dp
        ).coerceAtLeast(0.dp)
        val remainingPlaybackMs = (
            playbackSnapshot.durationMs.coerceAtLeast(0L) - displayedPositionMs.coerceAtLeast(0L)
        ).coerceAtLeast(0L)
        val rightTimestamp = if (showRemainingTime) {
            "-${formatPlaybackTime(remainingPlaybackMs)}"
        } else {
            formatPlaybackTime(playbackSnapshot.durationMs)
        }
        val hasHours = playbackSnapshot.durationMs >= 3_600_000L

        if (showPlaybackControls && !infoOverlayVisible) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.52f), Color.Transparent))),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(playerTimelineBottomInsets(metrics))
                    .padding(horizontal = safeHorizontal)
                    .padding(bottom = 8.dp),
            ) {
                CinemaTitleAndMetadata(
                    title = title,
                    titleLogo = titleLogo,
                    showTitleLogo = showTitleLogo,
                    streamTitle = streamTitle,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    qualityPills = qualityPills,
                    badges = badges,
                    glassEnabled = glassEnabled,
                    titleTapEnabled = showPlaybackControls && !infoOverlayVisible,
                    onTitleClick = {
                        onInteraction()
                        onInfoOverlayOpen()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .padding(horizontal = 2.dp)
                        // Keep skip overlays at their prior position after moving timestamps inline.
                        .cinemaPlayerEndTimeAnchor(skipOverlayAnchorCompensationPx),
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.height(28.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = if (hasHours) "0:00:00" else "00:00",
                            style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.alpha(0f),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = formatPlaybackTime(displayedPositionMs),
                            style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontFeatureSettings = "tnum"),
                            color = Color.White.copy(alpha = 0.76f),
                            modifier = Modifier.align(Alignment.CenterStart),
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Box(modifier = Modifier.weight(1f).height(28.dp)) {
                        PlayerTimeline(
                            snapshot = playbackSnapshot,
                            displayedPositionMs = displayedPositionMs,
                            onScrubChange = onScrubChange,
                            onScrubFinished = {
                                onInteraction()
                                onScrubFinished(it)
                            },
                            seekPreview = seekPreview,
                            onTouchChange = onTimelineTouchChange,
                            chapters = chapters,
                            cinemaStyle = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .widthIn(min = 56.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onInteraction()
                                onRuntimeClick()
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Text(
                            text = if (hasHours) "-0:00:00" else "-00:00",
                            style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontFeatureSettings = "tnum"),
                            modifier = Modifier.alpha(0f),
                            maxLines = 1,
                            softWrap = false,
                        )
                        Text(
                            text = rightTimestamp,
                            style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontFeatureSettings = "tnum"),
                            color = Color.White.copy(alpha = 0.76f),
                            modifier = Modifier.align(Alignment.CenterEnd),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .playerLiquidGlass(
                                shape = PlayerGlassCapsule,
                                refractionHeight = 6.dp,
                                refractionAmount = 8.dp,
                            )
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showSkipButtons) {
                            CinemaTransportIconButton(
                                contentDescription = stringResource(
                                    Res.string.compose_player_seek_back_seconds,
                                    skipBackwardSeconds,
                                ),
                                icon = Icons.Rounded.FastRewind,
                                onClick = {
                                    onInteraction()
                                    onSeekBack()
                                },
                            )
                        }
                        CinemaPlaybackButton(
                            isPlaying = playbackSnapshot.isPlaying,
                            onClick = {
                                onInteraction()
                                onTogglePlayback()
                            },
                        )
                        if (showSkipButtons) {
                            CinemaTransportIconButton(
                                contentDescription = stringResource(
                                    Res.string.compose_player_seek_forward_seconds,
                                    skipForwardSeconds,
                                ),
                                icon = Icons.Rounded.FastForward,
                                onClick = {
                                    onInteraction()
                                    onSeekForward()
                                },
                            )
                        }
                    }
                    PlayerControlActions(
                        playbackSnapshot = playbackSnapshot,
                        displayedPositionMs = displayedPositionMs,
                        showRemainingTime = showRemainingTime,
                        onRuntimeClick = onRuntimeClick,
                        metrics = metrics,
                        resizeMode = resizeMode,
                        onSubtitleClick = { onSubtitleClick?.invoke() },
                        onAudioClick = { onAudioClick?.invoke() },
                        onSourcesClick = onSourcesClick,
                        onEpisodesClick = onEpisodesClick,
                        onChaptersClick = onChaptersClick,
                        onNextEpisodeClick = onNextEpisodeClick,
                        onSpeedClick = { onSpeedClick?.invoke() },
                        speedPickerVisible = speedPickerVisible,
                        onSpeedSelected = onSpeedSelected,
                        onSpeedPickerDismiss = onSpeedPickerDismiss,
                        onResizeModeClick = onResizeModeClick,
                        onResizeModeSelected = onResizeModeSelected,
                        speedAvailable = onSpeedClick != null,
                        chapters = chapters,
                        onVideoSettingsClick = onVideoSettingsClick,
                        onOpenInExternalPlayer = onOpenInExternalPlayer,
                        onStreamInfoClick = onStreamInfoClick,
                        onSubmitIntroClick = onSubmitIntroClick,
                        qualityLabel = qualityLabel,
                        onQualityClick = onQualityClick,
                        onSwitchEngineClick = onSwitchEngineClick,
                        onInfoClick = onInfoClick,
                        onRateClick = onRateClick,
                        userRating = userRating,
                        onInteraction = onInteraction,
                        modifier = Modifier.weight(1f),
                        cinemaLayout = true,
                        cinemaPopoverDismissTick = cinemaPopoverDismissTick,
                        onMoreMenuOpenChange = { open ->
                            moreMenuOpen = open
                            onMoreMenuOpenChange(open)
                        },
                        onPictureInPictureClick = onPictureInPictureClick,
                        onOrientationToggleClick = onOrientationToggleClick,
                        isPortraitPlayback = isPortraitPlayback,
                        onCastClick = onCastClick,
                        isCasting = isCasting,
                        onPartyClick = onPartyClick,
                        partyActive = partyActive,
                        onDiscTitlesClick = onDiscTitlesClick,
                        onContentAdvisoryClick = onContentAdvisoryClick,
                        onCinemaInfoClick = onInfoOverlayOpen,
                        cinemaPopoverMaxWidth = cinemaPopoverMaxWidth,
                        cinemaPopoverMaxHeight = cinemaPopoverMaxHeight,
                    )
                }
            }
        }

        if (infoOverlayVisible) {
            CinemaSynopsisOverlay(
                title = title,
                titleLogo = titleLogo,
                showTitleLogo = showTitleLogo,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                detailsLine = detailsLine,
                synopsis = synopsis,
                castPeople = castPeople,
                metadataKey = metadataKey,
                onResume = {
                    onInfoOverlayDismiss()
                    onResumePlayback()
                    onWake()
                },
                onShowControls = {
                    onInfoOverlayDismiss()
                    onWake()
                },
                onDismiss = onInfoOverlayDismiss,
                safeHorizontalPadding = safeHorizontal,
            )
        }

        AnimatedVisibility(
            visible = showPlaybackControls && !moreMenuOpen,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(playerToolbarTopInsets(metrics))
                .padding(horizontal = safeHorizontal),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinemaEndTimePill(
                    positionMs = displayedPositionMs,
                    durationMs = playbackSnapshot.durationMs,
                    playbackSpeed = playbackSnapshot.playbackSpeed,
                    enabled = settings.showEndTime,
                    glassEnabled = glassEnabled,
                )
                PlayerHeaderIconButton(
                    icon = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = stringResource(
                        if (isLocked) Res.string.compose_player_unlock_controls else Res.string.compose_player_lock_controls,
                    ),
                    buttonSize = 44.dp,
                    iconSize = 21.dp,
                    onClick = onLockToggle,
                )
                PlayerHeaderIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(Res.string.compose_player_close),
                    buttonSize = 44.dp,
                    iconSize = 22.dp,
                    onClick = onBack,
                )
            }
        }

        // Kept mounted while HUD visibility changes so the one-shot advisory animation does not restart.
        ParentalGuideOverlay(
            warnings = parentalWarnings,
            isVisible = showParentalGuide,
            onAnimationComplete = onParentalGuideAnimationComplete,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                top = 16.dp,
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Horizontal)),
        )
    }
}

@Composable
private fun CinemaTitleAndMetadata(
    title: String,
    titleLogo: String?,
    showTitleLogo: Boolean,
    streamTitle: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    qualityPills: List<String>,
    badges: List<com.nuvio.app.features.streams.StreamBadge>,
    glassEnabled: Boolean,
    titleTapEnabled: Boolean,
    onTitleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.Start)
                .then(if (titleTapEnabled) Modifier.clickable(onClick = onTitleClick) else Modifier),
        ) {
            PlayerTitleArtwork(
                title = title,
                logoUrl = titleLogo,
                showLogo = showTitleLogo,
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textColor = Color.White,
                maxLines = 1,
                maxLogoHeight = 42.dp,
                maxLogoWidth = 320.dp,
                expandToMaxWidth = false,
            )
        }
        val episodeLine = if (seasonNumber != null && episodeNumber != null) {
            val code = stringResource(Res.string.compose_player_episode_code_full, seasonNumber, episodeNumber)
            val localizedTitle = localizedEpisodeTitle(episodeTitle, episodeNumber)
            if (localizedTitle.isNullOrBlank()) code else "$code · $localizedTitle"
        } else {
            streamTitle.takeIf { it.isNotBlank() } ?: episodeTitle.orEmpty()
        }
        if (episodeLine.isNotBlank()) {
            Text(
                text = episodeLine,
                style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (qualityPills.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                qualityPills.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .then(if (glassEnabled) Modifier.background(Color.White.copy(alpha = 0.15f)) else Modifier)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1,
                    )
                }
            }
        }
        if (badges.isNotEmpty()) {
            PlayerBadges(badges = badges, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun CinemaPlaybackButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = Color.Black,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(if (isPlaying) Res.string.mini_player_pause else Res.string.mini_player_play),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.Black,
        )
    }
}

@Composable
private fun CinemaTransportIconButton(
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun CinemaEndTimePill(
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    enabled: Boolean,
    glassEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!enabled || durationMs <= 0L) return
    val clockText by produceState(initialValue = formatLiveTvEpgTime(Clock.System.now().toEpochMilliseconds())) {
        while (true) {
            delay(30_000L)
            value = formatLiveTvEpgTime(Clock.System.now().toEpochMilliseconds())
        }
    }
    val speed = playbackSpeed.takeIf { it > 0f } ?: 1f
    val remainingMs = (durationMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    val endAt = formatLiveTvEpgTime(Clock.System.now().toEpochMilliseconds() + (remainingMs / speed).toLong())
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .then(
                if (glassEnabled) Modifier.playerLiquidGlass(RoundedCornerShape(24.dp), refractionHeight = 6.dp, refractionAmount = 8.dp)
                else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = clockText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
        Text(text = "|", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall)
        Text(
            text = stringResource(Res.string.compose_player_ends_at, endAt),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
        )
    }
}

private fun Modifier.cinemaPlayerEndTimeAnchor(previousRowOffsetPx: Float): Modifier = onGloballyPositioned { coordinates ->
    val root = coordinates.findRootCoordinates()
    val position = coordinates.positionInRoot()
    PlayerEndTimeAnchor.topFromBottomPx = root.size.height - position.y + previousRowOffsetPx
    PlayerEndTimeAnchor.endFromRightPx = root.size.width - (position.x + coordinates.size.width)
}

@Composable
private fun CinemaSynopsisOverlay(
    title: String,
    titleLogo: String?,
    showTitleLogo: Boolean,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    detailsLine: String?,
    synopsis: String?,
    castPeople: List<MetaPerson>,
    metadataKey: String,
    onResume: () -> Unit,
    onShowControls: () -> Unit,
    onDismiss: () -> Unit,
    safeHorizontalPadding: Dp,
) {
    var selectedCastPerson by remember(metadataKey) { mutableStateOf<MetaPerson?>(null) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.62f), Color.Black.copy(alpha = 0.9f)),
                ),
            )
            .clickable(onClick = onDismiss),
    ) {
        val safeTop = WindowInsets.safeContent.asPaddingValues().calculateTopPadding()
        val selectedCastScrollState = rememberScrollState()
        val selectedCastMaxHeight = (maxHeight - safeTop - 56.dp).coerceAtLeast(0.dp)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .then(
                    if (selectedCastPerson != null) {
                        Modifier.heightIn(max = selectedCastMaxHeight).verticalScroll(selectedCastScrollState)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = safeHorizontalPadding, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(if (selectedCastPerson != null) 8.dp else 12.dp),
        ) {
            PlayerTitleArtwork(
                title = title,
                logoUrl = titleLogo,
                showLogo = showTitleLogo,
                textStyle = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textColor = Color.White,
                maxLines = 1,
                maxLogoHeight = 68.dp,
                maxLogoWidth = 440.dp,
            )
            val episodeLine = if (seasonNumber != null && episodeNumber != null) {
                val code = stringResource(Res.string.compose_player_episode_code_full, seasonNumber, episodeNumber)
                val localizedTitle = localizedEpisodeTitle(episodeTitle, episodeNumber)
                if (localizedTitle.isNullOrBlank()) code else "$code · $localizedTitle"
            } else {
                episodeTitle.orEmpty()
            }
            val metadata = listOfNotNull(episodeLine.takeIf { it.isNotBlank() }, detailsLine).joinToString(" · ")
            if (metadata.isNotBlank()) {
                Text(text = metadata, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.88f))
            }
            if (!synopsis.isNullOrBlank()) {
                Text(
                    text = synopsis,
                    style = MaterialTheme.nuvioTypeScale.bodyLg.copy(lineHeight = 24.sp),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (castPeople.isNotEmpty()) {
                selectedCastPerson?.let { person ->
                    CinemaCastPersonCard(
                        person = person,
                        onDismiss = { selectedCastPerson = null },
                    )
                }
                Text(
                    text = stringResource(Res.string.player_cast),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    castPeople.take(12).forEach { person ->
                        val selected = selectedCastPerson == person
                        val pillShape = RoundedCornerShape(18.dp)
                        Text(
                            text = person.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier
                                .clip(pillShape)
                                .background(Color.White.copy(alpha = if (selected) 0.3f else 0.14f))
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.8f) else Color.Transparent,
                                    shape = pillShape,
                                )
                                .clickable {
                                    selectedCastPerson = if (selected) null else person
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CinemaSynopsisAction(stringResource(Res.string.player_resume_playback), onResume, emphasized = true)
                CinemaSynopsisAction(stringResource(Res.string.player_show_controls), onShowControls, emphasized = false)
            }
        }
    }
}

@Composable
private fun CinemaCastPersonCard(
    person: MetaPerson,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    var portraitFailed by remember(person) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .wrapContentWidth()
            .widthIn(min = 220.dp, max = 360.dp)
            .clip(shape)
            .ambientLiquidGlass(
                shape = shape,
                tint = Color(0xD91A1B20),
                fallback = Color(0xF21A1B20),
                blurRadius = 18.dp,
                refractionHeight = 8.dp,
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(onClick = {})
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = person.name.cinemaCastInitials(),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            val photo = person.photo?.takeIf(String::isNotBlank)
            if (photo != null && !portraitFailed) {
                AsyncImage(
                    model = photo,
                    contentDescription = person.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = { portraitFailed = true },
                )
            }
        }
        Column(modifier = Modifier.widthIn(max = 204.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = person.role?.takeIf(String::isNotBlank)
                    ?: stringResource(Res.string.player_cast),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.76f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(Res.string.action_close),
                tint = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun String.cinemaCastInitials(): String = trim()
    .split(Regex("\\s+"))
    .mapNotNull { it.firstOrNull()?.uppercase() }
    .take(2)
    .joinToString("")
    .ifBlank { "?" }

@Composable
private fun CinemaSynopsisAction(
    label: String,
    onClick: () -> Unit,
    emphasized: Boolean,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = if (emphasized) Color.Black else Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (emphasized) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

internal fun cinemaPlaybackQualityPills(
    videoWidth: Int,
    videoHeight: Int,
    mediaInfo: PlayerMediaInfo,
    selectedAudioTrack: AudioTrack?,
    sourceMetadata: List<String>,
    playbackInfoJson: String = "{}",
): List<String> {
    val playbackInfo = runCatching { Json.parseToJsonElement(playbackInfoJson).jsonObject }.getOrNull()
    fun liveValue(key: String): String = playbackInfo?.get(key)?.jsonPrimitive?.contentOrNull.orEmpty()
    fun liveInt(key: String): Int? = liveValue(key).toIntOrNull()

    val selectedTrackMetadata = listOfNotNull(selectedAudioTrack?.label, selectedAudioTrack?.language)
    val metadata = (sourceMetadata + selectedTrackMetadata + listOfNotNull(
        mediaInfo.audioCodec,
        mediaInfo.audioProfiles.joinToString(" ").takeIf { it.isNotBlank() },
        liveValue("audioCodec").takeIf { it.isNotBlank() },
        liveValue("audioChannels").takeIf { it.isNotBlank() },
    )).filter(String::isNotBlank).joinToString(" ")
    val combined = listOf(
        metadata,
        playbackMatchText(mediaInfo, selectedTrackMetadata),
    ).filter(String::isNotBlank).joinToString(" ")
    val upper = combined.uppercase()
    val hdr = mediaInfo.hdr.map(String::uppercase).toSet()

    val width = videoWidth.takeIf { it > 0 } ?: mediaInfo.videoWidth ?: liveInt("videoWidth")
    val height = videoHeight.takeIf { it > 0 } ?: mediaInfo.videoHeight ?: liveInt("videoHeight")
    val resolution = when {
        width != null && height != null && (width >= 3800 || height >= 2100) -> "4K"
        width != null && height != null && (width >= 1900 || height >= 1000) -> "1080p"
        width != null && height != null && (width >= 1260 || height >= 700) -> "720p"
        width != null && height != null -> "SD"
        Regex("\\b(2160P|4K)\\b").containsMatchIn(upper) -> "4K"
        Regex("\\b(1440P|2K|1080P)\\b").containsMatchIn(upper) -> "1080p"
        Regex("\\b720P\\b").containsMatchIn(upper) -> "720p"
        Regex("\\b(480P|360P|SD)\\b").containsMatchIn(upper) -> "SD"
        else -> null
    }

    val hdrFormat = liveValue("hdrFormat")
    val dvProfile = liveValue("dvProfile")
    val hasDolbyVision = hdrFormat.equals("dolby_vision", ignoreCase = true) ||
        dvProfile.isMeaningfulDolbyVisionProfile() ||
        hdr.any { it == "DV" || it.contains("DOLBY VISION") || it == "DOVI" } ||
        Regex("DOLBY[\\s._-]*VISION|\\bDOVI\\b|\\bDV\\b").containsMatchIn(upper)
    val dynamicRange = when {
        hasDolbyVision -> "Dolby Vision"
        Regex("HDR10\\s*\\+").containsMatchIn(upper) -> "HDR10+"
        "HDR10" in hdr || Regex("\\bHDR10\\b").containsMatchIn(upper) -> "HDR10"
        "HLG" in hdr || Regex("\\bHLG\\b").containsMatchIn(upper) -> "HLG"
        Regex("\\bHDR\\b").containsMatchIn(upper) -> "HDR"
        else -> null
    }

    val audioCodec = when {
        Regex("\\bATMOS\\b|\\bJOC\\b").containsMatchIn(upper) -> "Dolby Atmos"
        Regex("\\bTRUEHD\\b").containsMatchIn(upper) -> "TrueHD"
        Regex("\\bDTS[ ._:-]?X\\b").containsMatchIn(upper) -> "DTS:X"
        Regex("DTS[ ._-]*HD[ ._-]*MA|DTS[ ._-]*HD[ ._-]*MASTER[ ._-]*AUDIO").containsMatchIn(upper) -> "DTS-HD MA"
        Regex("\\b(E-?AC-?3|DDP)\\b|\\bDD\\+").containsMatchIn(upper) -> "DD+"
        Regex("\\bDTS\\b").containsMatchIn(upper) -> "DTS"
        Regex("\\b(AC-?3|DD)\\b").containsMatchIn(upper) -> "DD"
        Regex("\\bAAC\\b").containsMatchIn(upper) -> "AAC"
        else -> null
    }

    val channels = liveInt("audioChannels") ?: mediaInfo.audioChannels
    val channelBadge = when {
        channels == 8 || Regex("\\b7[.]1\\b").containsMatchIn(upper) -> "7.1"
        channels == 6 || Regex("\\b5[.]1\\b").containsMatchIn(upper) -> "5.1"
        channels == 2 || Regex("\\b2[.]0\\b").containsMatchIn(upper) -> "2.0"
        else -> null
    }

    val source = when {
        Regex("\\bREMUX\\b").containsMatchIn(upper) -> "REMUX"
        Regex("\\bBLU[ ._-]?RAY\\b").containsMatchIn(upper) -> "BLURAY"
        Regex("\\bWEB[ ._-]?DL\\b").containsMatchIn(upper) -> "WEB-DL"
        Regex("\\bWEB[ ._-]?RIP\\b").containsMatchIn(upper) -> "WEBRip"
        Regex("\\bHDTV\\b").containsMatchIn(upper) -> "HDTV"
        else -> null
    }

    return listOfNotNull(resolution, dynamicRange, audioCodec, channelBadge, source).take(5)
}

private fun String.isMeaningfulDolbyVisionProfile(): Boolean =
    isNotBlank() && lowercase() !in setOf("none", "unknown", "0", "false")
