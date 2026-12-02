package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.i18n.localizedEpisodeTitle
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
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
import nuvio.composeapp.generated.resources.compose_player_show_elapsed_time
import nuvio.composeapp.generated.resources.compose_player_show_remaining_time
import nuvio.composeapp.generated.resources.compose_player_tap_to_unlock
import nuvio.composeapp.generated.resources.compose_player_unlock_controls
import nuvio.composeapp.generated.resources.player_cast
import nuvio.composeapp.generated.resources.player_resume_playback
import nuvio.composeapp.generated.resources.player_show_controls
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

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
    castNames: List<String>,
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
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    skipBackwardSeconds: Int,
    skipForwardSeconds: Int,
    showSkipButtons: Boolean,
    resizeMode: PlayerResizeMode,
    onResizeModeClick: () -> Unit,
    onNextEpisodeClick: (() -> Unit)?,
    onSpeedClick: (() -> Unit)?,
    speedPickerVisible: Boolean,
    onSpeedSelected: (Float) -> Unit,
    onSpeedPickerDismiss: () -> Unit,
    nightModeEnabled: Boolean,
    onNightModeClick: (() -> Unit)?,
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (showPlaybackControls) {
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

            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(playerToolbarTopInsets(metrics))
                    .padding(horizontal = safeHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerHeaderIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(Res.string.compose_player_close),
                    buttonSize = 44.dp,
                    iconSize = 22.dp,
                    onClick = onBack,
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
            }

            CinemaEndTimePill(
                positionMs = displayedPositionMs,
                durationMs = playbackSnapshot.durationMs,
                playbackSpeed = playbackSnapshot.playbackSpeed,
                enabled = settings.showEndTime,
                glassEnabled = glassEnabled,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(playerToolbarTopInsets(metrics))
                    .padding(horizontal = safeHorizontal),
            )

            ParentalGuideOverlay(
                warnings = parentalWarnings,
                isVisible = showParentalGuide,
                onAnimationComplete = onParentalGuideAnimationComplete,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = safeHorizontal,
                    vertical = metrics.verticalPadding,
                ),
                modifier = Modifier.align(Alignment.TopStart),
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
                    detailsLine = detailsLine,
                    qualityPills = qualityPills,
                    badges = badges,
                    glassEnabled = glassEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = {
                            onInteraction()
                            onInfoOverlayOpen()
                        })
                        .padding(bottom = 8.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatPlaybackTime(displayedPositionMs),
                        style = MaterialTheme.nuvioTypeScale.labelSm,
                        color = Color.White.copy(alpha = 0.76f),
                    )
                    Text(
                        text = formatPlaybackRuntime(displayedPositionMs, playbackSnapshot.durationMs, showRemainingTime),
                        style = MaterialTheme.nuvioTypeScale.labelSm,
                        color = Color.White.copy(alpha = 0.76f),
                        modifier = Modifier.clickable(onClick = {
                            onInteraction()
                            onRuntimeClick()
                        }),
                    )
                }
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
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CinemaPlaybackButton(
                        isPlaying = playbackSnapshot.isPlaying,
                        onClick = {
                            onInteraction()
                            onTogglePlayback()
                        },
                    )
                    if (showSkipButtons) {
                        CinemaSkipButton(
                            label = "-${skipBackwardSeconds}s",
                            contentDescription = stringResource(Res.string.compose_player_seek_back_seconds, skipBackwardSeconds),
                            icon = Icons.Rounded.FastRewind,
                            glassEnabled = glassEnabled,
                            onClick = {
                                onInteraction()
                                onSeekBack()
                            },
                        )
                        CinemaSkipButton(
                            label = "+${skipForwardSeconds}s",
                            contentDescription = stringResource(Res.string.compose_player_seek_forward_seconds, skipForwardSeconds),
                            icon = Icons.Rounded.FastForward,
                            glassEnabled = glassEnabled,
                            onClick = {
                                onInteraction()
                                onSeekForward()
                            },
                        )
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
                        nightModeEnabled = nightModeEnabled,
                        onNightModeClick = onNightModeClick,
                        onResizeModeClick = onResizeModeClick,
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
                        onMoreMenuOpenChange = onMoreMenuOpenChange,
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
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = infoOverlayVisible,
            modifier = Modifier.fillMaxSize(),
        ) {
            CinemaSynopsisOverlay(
                title = title,
                titleLogo = titleLogo,
                showTitleLogo = showTitleLogo,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                detailsLine = detailsLine,
                synopsis = synopsis,
                castNames = castNames,
                positionMs = displayedPositionMs,
                durationMs = playbackSnapshot.durationMs,
                playbackSpeed = playbackSnapshot.playbackSpeed,
                showEndTime = settings.showEndTime,
                isPlaying = playbackSnapshot.isPlaying,
                onResume = {
                    onInfoOverlayDismiss()
                    if (!playbackSnapshot.isPlaying) onTogglePlayback()
                    onWake()
                },
                onShowControls = {
                    onInfoOverlayDismiss()
                    onWake()
                },
                onDismiss = onInfoOverlayDismiss,
                safeHorizontalPadding = safeHorizontal,
                metrics = metrics,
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
    detailsLine: String?,
    qualityPills: List<String>,
    badges: List<com.nuvio.app.features.streams.StreamBadge>,
    glassEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PlayerTitleArtwork(
            title = title,
            logoUrl = titleLogo,
            showLogo = showTitleLogo,
            textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            textColor = Color.White,
            maxLines = 1,
            maxLogoHeight = 42.dp,
            maxLogoWidth = 320.dp,
        )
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
        if (detailsLine != null) {
            Text(
                text = detailsLine,
                style = MaterialTheme.nuvioTypeScale.labelSm,
                color = Color.White.copy(alpha = 0.68f),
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
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = Color.Black,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (isPlaying) "Pause" else "Play",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.Black,
        )
    }
}

@Composable
private fun CinemaSkipButton(
    label: String,
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    glassEnabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .then(
                if (glassEnabled) Modifier.playerLiquidGlass(CircleShape, refractionHeight = 5.dp, refractionAmount = 7.dp)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(17.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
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
    castNames: List<String>,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    showEndTime: Boolean,
    isPlaying: Boolean,
    onResume: () -> Unit,
    onShowControls: () -> Unit,
    onDismiss: () -> Unit,
    safeHorizontalPadding: Dp,
    metrics: PlayerLayoutMetrics,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.88f), Color.Black.copy(alpha = 0.62f), Color.Black.copy(alpha = 0.9f)),
                ),
            )
            .clickable(onClick = onDismiss),
    ) {
        if (showEndTime) {
            CinemaEndTimePill(
                positionMs = positionMs,
                durationMs = durationMs,
                playbackSpeed = playbackSpeed,
                enabled = true,
                glassEnabled = LocalPlayerControlGlassEnabled.current,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(playerToolbarTopInsets(metrics))
                    .padding(horizontal = safeHorizontalPadding),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = safeHorizontalPadding, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
            if (castNames.isNotEmpty()) {
                Text(
                    text = stringResource(Res.string.player_cast),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    castNames.take(12).forEach { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.14f))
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
): List<String> {
    val metadata = (sourceMetadata + listOfNotNull(selectedAudioTrack?.label, selectedAudioTrack?.language))
        .filter { it.isNotBlank() }
        .joinToString(" ")
    val combined = "$metadata ${playbackMatchText(mediaInfo, listOfNotNull(selectedAudioTrack?.label, selectedAudioTrack?.language))}"
    val upper = combined.uppercase()
    val result = mutableListOf<String>()

    val width = videoWidth.takeIf { it > 0 } ?: mediaInfo.videoWidth
    val height = videoHeight.takeIf { it > 0 } ?: mediaInfo.videoHeight
    val resolution = when {
        width != null && height != null && (width >= 3800 || height >= 2100) -> "4K"
        width != null && height != null && (width >= 2500 || height >= 1400) -> "1440p"
        width != null && height != null && (width >= 1900 || height >= 1000) -> "1080p"
        width != null && height != null && (width >= 1260 || height >= 700) -> "720p"
        else -> Regex("(?i)(2160p|4k|1440p|2k|1080p|720p|480p)").find(combined)?.value
            ?.uppercase()?.let { if (it == "2160P" || it == "4K") "4K" else it.lowercase() }
    }
    resolution?.let(result::add)

    val hdr = mediaInfo.hdr.map(String::uppercase).toSet()
    when {
        "DV" in hdr || "DOLBY VISION" in upper || "DOVI" in upper -> result += "Dolby Vision"
        "HDR10+" in upper -> result += "HDR10+"
        "HDR10" in hdr || "HDR10" in upper -> result += "HDR10"
        "HLG" in hdr || Regex("\\bHLG\\b").containsMatchIn(upper) -> result += "HLG"
        Regex("\\bHDR\\b").containsMatchIn(upper) -> result += "HDR"
    }

    val videoCodec = mediaInfo.videoCodec?.uppercase()
    when {
        videoCodec?.contains("HEVC") == true || videoCodec?.contains("H.265") == true -> result += "HEVC"
        videoCodec?.contains("AVC") == true || videoCodec?.contains("H.264") == true -> result += "AVC"
    }

    when {
        "ATMOS" in upper || "JOC" in upper -> result += "Dolby Atmos"
        "DTS-HD MA" in upper || "DTS HD MA" in upper -> result += "DTS-HD MA"
        "DTS:X" in upper || "DTS X" in upper -> result += "DTS:X"
        "DTS-HD" in upper || "DTS HD" in upper -> result += "DTS-HD"
        "TRUEHD" in upper -> result += "TrueHD"
        "E-AC-3" in upper || "EAC3" in upper || "DD+" in upper || "DDP" in upper -> result += "DD+"
        Regex("\\bAC-3\\b|\\bAC3\\b|\\bDD\\b").containsMatchIn(upper) -> result += "DD"
    }
    when {
        mediaInfo.audioChannels == 8 || Regex("\\b7[.]1\\b").containsMatchIn(upper) -> result += "7.1"
        mediaInfo.audioChannels == 6 || Regex("\\b5[.]1\\b").containsMatchIn(upper) -> result += "5.1"
        mediaInfo.audioChannels == 2 || Regex("\\b2[.]0\\b").containsMatchIn(upper) -> result += "2.0"
    }

    Regex("(?i)\\b(WEB-DL|WEBRIP|BLURAY|REMUX)\\b").find(metadata)?.value?.uppercase()?.let(result::add)
    return result.distinct()
}
