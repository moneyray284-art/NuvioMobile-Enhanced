package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState
import com.nuvio.app.core.ui.glass.isLiquidGlassSupported
import com.nuvio.app.core.ui.glass.shadeBehindGlass
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.features.livetv.formatLiveTvEpgTime
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_close
import nuvio.composeapp.generated.resources.compose_player_ends_at
import nuvio.composeapp.generated.resources.compose_player_episode_code_full
import nuvio.composeapp.generated.resources.compose_player_lock_controls
import nuvio.composeapp.generated.resources.compose_player_seek_back_seconds
import nuvio.composeapp.generated.resources.compose_player_seek_forward_seconds
import nuvio.composeapp.generated.resources.compose_player_unlock_controls
import nuvio.composeapp.generated.resources.mini_player_pause
import nuvio.composeapp.generated.resources.mini_player_play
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
                .glassOutline(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape),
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

/** The end time and two buttons, for as long as they have not been on screen to be measured. */
private val CinemaTopRightMinWidth = 248.dp

@Composable
internal fun CinemaPlayerControls(
    title: String,
    titleLogo: String?,
    showTitleLogo: Boolean,
    streamTitle: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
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
    advisoryInterrupted: Boolean,
    onInteraction: () -> Unit,
    onLockToggle: () -> Unit,
    onBack: () -> Unit,
    onPartyClick: (() -> Unit)?,
    partyActive: Boolean,
    onTogglePlayback: () -> Unit,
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
    onSubtitleLongClick: (() -> Unit)?,
    onAudioClick: (() -> Unit)?,
    onVideoSettingsClick: (() -> Unit)?,
    onCastClick: (() -> Unit)?,
    isCasting: Boolean,
    onPictureInPictureClick: (() -> Unit)?,
    onOrientationToggleClick: (() -> Unit)?,
    isPortraitPlayback: Boolean,
    onInfoClick: (() -> Unit)?,
    onRateClick: (() -> Unit)?,
    onCastListClick: (() -> Unit)? = null,
    userRating: Int?,
    sleepTimer: PlayerSleepTimerControl? = null,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    chapters: List<PlayerChapter>,
    onChaptersClick: (() -> Unit)?,
    onLiveChannelsClick: (() -> Unit)?,
    onMatchDetailsClick: (() -> Unit)? = null,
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
    cinemaPopoverDismissTick: Int,
    onMoreMenuOpenChange: (Boolean) -> Unit,
    badges: List<com.nuvio.app.features.streams.StreamBadge>,
    modifier: Modifier = Modifier,
) {
    val settings by PlayerSettingsRepository.uiState.collectAsState()
    val glassEnabled = LocalPlayerControlGlassEnabled.current
    val safeHorizontal = horizontalSafePadding + metrics.horizontalPadding
    var moreMenuOpen by remember { mutableStateOf(false) }
    var barTouched by remember { mutableStateOf(false) }
    var topRightWidthPx by remember { mutableIntStateOf(0) }
    val scrubFade = animateFloatAsState(
        targetValue = if (barTouched && seekPreview != null) 0f else 1f,
        animationSpec = tween(150),
        label = "cinemaScrubFadeAlpha",
    )
    LaunchedEffect(showPlaybackControls) {
        if (!showPlaybackControls) {
            if (moreMenuOpen) {
                moreMenuOpen = false
                onMoreMenuOpenChange(false)
            }
            if (barTouched) {
                barTouched = false
                onTimelineTouchChange(false)
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (moreMenuOpen) onMoreMenuOpenChange(false)
            if (barTouched) onTimelineTouchChange(false)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val safeInsets = WindowInsets.safeContent.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val safeTop = safeInsets.calculateTopPadding()
        val safeBottom = safeInsets.calculateBottomPadding()
        val safeLeft = safeInsets.calculateLeftPadding(layoutDirection)
        val safeRight = safeInsets.calculateRightPadding(layoutDirection)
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

        val advisory = rememberCinemaAdvisory(
            count = parentalWarnings.size,
            visible = showParentalGuide,
            interrupted = advisoryInterrupted,
            onComplete = onParentalGuideAnimationComplete,
        )
        // Beside the lock and back buttons and the end time, or under them where there is no room:
        // on an upright phone, and in a watch party, whose members are shown in the middle.
        val advisoryUnderButtons = partyActive || isNarrowCinema(maxWidth, maxHeight)
        if (advisory.isShown) {
            CinemaAdvisoryShade(
                state = advisory,
                besideControls = showPlaybackControls,
                low = advisoryUnderButtons,
                height = if (advisoryUnderButtons) toolbarTopInset + CinemaTopButtonSize + 178.dp else CinemaTopShadeHeight,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (showPlaybackControls) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CinemaTopShadeHeight)
                    .align(Alignment.TopCenter)
                    .shadeBehindGlass(topAlpha = CinemaTopShadeAlpha, bottomAlpha = 0f),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .align(Alignment.BottomCenter)
                    .shadeBehindGlass(topAlpha = 0f, bottomAlpha = 0.72f),
            )

            val anchorOverTitleBlock = maxWidth < 560.dp || maxWidth < maxHeight
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(playerTimelineBottomInsets(metrics))
                    .padding(horizontal = safeHorizontal)
                    .padding(bottom = 8.dp)
                    .then(if (anchorOverTitleBlock) Modifier.cinemaPlayerEndTimeAnchor() else Modifier),
            ) {
                PlayerScrubFade(scrubFade) { CinemaTitleAndMetadata(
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .cinemaTitleAnchor()
                        .playerScrubFade(scrubFade),
                ) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .padding(horizontal = 2.dp)
                        .then(if (!anchorOverTitleBlock) Modifier.cinemaPlayerEndTimeAnchor() else Modifier),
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
                            onTouchChange = { touched ->
                                barTouched = touched
                                onTimelineTouchChange(touched)
                            },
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
                        modifier = if (showSkipButtons) {
                            Modifier
                                .playerLiquidGlass(
                                    shape = PlayerGlassCapsule,
                                    refractionHeight = 6.dp,
                                    refractionAmount = 8.dp,
                                )
                                .padding(4.dp)
                        } else {
                            Modifier
                        },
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
                            insideGlassCapsule = showSkipButtons,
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
                        onSubtitleLongClick = onSubtitleLongClick,
                        onAudioClick = { onAudioClick?.invoke() },
                        onSourcesClick = onSourcesClick,
                        onEpisodesClick = onEpisodesClick,
                        onChaptersClick = onChaptersClick,
                        onNextEpisodeClick = onNextEpisodeClick,
                        onLiveChannelsClick = onLiveChannelsClick,
                        onMatchDetailsClick = onMatchDetailsClick,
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
                        onCastListClick = onCastListClick,
                        userRating = userRating,
                        sleepTimer = sleepTimer,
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
                        cinemaPopoverMaxWidth = cinemaPopoverMaxWidth,
                        cinemaPopoverMaxHeight = cinemaPopoverMaxHeight,
                    )
                }
            }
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
            @OptIn(ExperimentalAnimationApi::class)
            val topRightFadeAlpha = transition.animateFloat(
                transitionSpec = {
                    if (targetState == EnterExitState.Visible) tween(150) else tween(120)
                },
                label = "cinema_top_right_glass_alpha",
            ) { state ->
                if (state == EnterExitState.Visible) 1f else 0f
            }
            val parentGlassAlpha = LocalNativeGlassAlphaState.current
            val combinedTopRightAlpha = remember(topRightFadeAlpha, parentGlassAlpha) {
                derivedStateOf { topRightFadeAlpha.value * (parentGlassAlpha?.value ?: 1f) }
            }
            CompositionLocalProvider(LocalNativeGlassAlphaState provides combinedTopRightAlpha) {
                Row(
                    modifier = Modifier.onSizeChanged { topRightWidthPx = it.width },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CinemaEndTime(
                        positionMs = displayedPositionMs,
                        durationMs = playbackSnapshot.durationMs,
                        playbackSpeed = playbackSnapshot.playbackSpeed,
                        enabled = settings.showEndTime,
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
        }

        if (advisory.isShown) {
            val besideWidth = with(LocalDensity.current) { topRightWidthPx.toDp() }
                .coerceAtLeast(CinemaTopRightMinWidth) + 14.dp
            val freeWidth = maxWidth - safeHorizontal * 2 - if (advisoryUnderButtons) 0.dp else besideWidth
            CinemaAdvisoryRow(
                warnings = parentalWarnings,
                state = advisory,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = safeHorizontal,
                        top = toolbarTopInset + if (advisoryUnderButtons) CinemaTopButtonSize + 8.dp else 0.dp,
                    )
                    .widthIn(max = freeWidth.coerceAtLeast(0.dp)),
            )
        }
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
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.Start),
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
        if (qualityPills.isNotEmpty()) CinemaQualityPills(qualityPills, glassEnabled)
        if (badges.isNotEmpty()) {
            PlayerBadges(badges = badges, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun CinemaQualityPills(qualityPills: List<String>, glassEnabled: Boolean) {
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

/** The same badges as over the video, for the line below the small film. */
@Composable
internal fun CinemaBadgeLine(resolved: CinemaResolvedBadges) {
    if (resolved.qualityPills.isNotEmpty()) {
        CinemaQualityPills(resolved.qualityPills, LocalPlayerControlGlassEnabled.current)
    } else {
        PlayerBadges(badges = resolved.badges)
    }
}

@Composable
private fun CinemaPlaybackButton(
    isPlaying: Boolean,
    insideGlassCapsule: Boolean,
    onClick: () -> Unit,
) {
    val useGlass = LocalPlayerControlGlassEnabled.current && isLiquidGlassSupported()
    val buttonHeight = if (insideGlassCapsule) 36.dp else 44.dp
    val horizontalPadding = if (insideGlassCapsule) 13.dp else 16.dp
    val contentColor = if (useGlass) Color.White else Color.Black
    val surfaceModifier = when {
        !useGlass -> Modifier
            .clip(CircleShape)
            .background(Color.White)
        // The capsule is the glass, as it is for the row of buttons beside it.
        insideGlassCapsule -> Modifier.clip(CircleShape)
        else -> Modifier.playerLiquidGlass(
            shape = CircleShape,
            refractionHeight = 6.dp,
            refractionAmount = 8.dp,
        )
    }

    Row(
        modifier = Modifier
            .height(buttonHeight)
            .then(surfaceModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
        // Both labels are laid out, so the button keeps its width and its neighbours don't move.
        Box(contentAlignment = Alignment.Center) {
            listOf(true, false).forEach { pauseLabel ->
                Text(
                    text = stringResource(if (pauseLabel) Res.string.mini_player_pause else Res.string.mini_player_play),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1,
                    modifier = if (pauseLabel == isPlaying) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
                )
            }
        }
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

/** Plain text: it can't be tapped, so it has no glass like the buttons next to it. */
@Composable
internal fun CinemaEndTime(
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    enabled: Boolean,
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
    val shadow = Shadow(Color.Black.copy(alpha = 0.7f), offset = Offset(0f, 1f), blurRadius = 8f)
    Row(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = clockText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, shadow = shadow),
            color = Color.White,
            maxLines = 1,
        )
        Text(text = "|", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall.copy(shadow = shadow))
        Text(
            text = stringResource(Res.string.compose_player_ends_at, endAt),
            style = MaterialTheme.typography.labelMedium.copy(shadow = shadow),
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
        )
    }
}

private fun Modifier.cinemaPlayerEndTimeAnchor(): Modifier = onGloballyPositioned { coordinates ->
    val root = coordinates.findRootCoordinates()
    val position = coordinates.positionInRoot()
    PlayerEndTimeAnchor.topFromBottomPx = root.size.height - position.y
    PlayerEndTimeAnchor.endFromRightPx = root.size.width - (position.x + coordinates.size.width)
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

    val source = when {
        Regex("\\bREMUX\\b").containsMatchIn(upper) -> "REMUX"
        Regex("\\bBLU[ ._-]?RAY\\b").containsMatchIn(upper) -> "BLURAY"
        Regex("\\bWEB[ ._-]?DL\\b").containsMatchIn(upper) -> "WEB-DL"
        Regex("\\bWEB[ ._-]?RIP\\b").containsMatchIn(upper) -> "WEBRip"
        Regex("\\bHDTV\\b").containsMatchIn(upper) -> "HDTV"
        else -> null
    }

    val videoCodecText = listOfNotNull(
        mediaInfo.videoCodec?.takeIf { it.isNotBlank() },
        liveValue("videoCodec").takeIf { it.isNotBlank() },
        upper,
    ).joinToString(" ").uppercase()
    val videoCodec = when {
        Regex("\\bAV1\\b").containsMatchIn(videoCodecText) -> "AV1"
        Regex("\\b(HEVC|H\\.?265|X265)\\b").containsMatchIn(videoCodecText) -> "HEVC"
        Regex("\\bVP9\\b").containsMatchIn(videoCodecText) -> "VP9"
        Regex("\\b(AVC|H\\.?264|X264)\\b").containsMatchIn(videoCodecText) -> "AVC"
        else -> null
    }

    return listOfNotNull(resolution, dynamicRange, audioCodec, source, videoCodec).take(5)
}

private fun String.isMeaningfulDolbyVisionProfile(): Boolean =
    isNotBlank() && lowercase() !in setOf("none", "unknown", "0", "false")
