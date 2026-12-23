package com.nuvio.app.features.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.player.skip.internalSkipAction
import com.nuvio.app.features.player.skip.skipLabel
import com.nuvio.app.features.ratings.rememberCanRate
import com.nuvio.app.features.ratings.rememberUserRating
import com.nuvio.app.isIos
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.compose_player_episode_code_full
import nuvio.composeapp.generated.resources.player_next_episode
import nuvio.composeapp.generated.resources.player_next_episode_finding_source
import nuvio.composeapp.generated.resources.player_still_watching_countdown
import nuvio.composeapp.generated.resources.player_still_watching_exit
import nuvio.composeapp.generated.resources.player_still_watching_title
import org.jetbrains.compose.resources.stringResource

/** Apart from the rest, so that only this follows the position while the film plays. */
@Composable
internal fun PlayerScreenRuntime.RenderSideStageInfo(
    layout: SideStageLayout?,
    isEpisode: Boolean,
    feedback: GestureFeedbackState?,
    metrics: PlayerLayoutMetrics,
) {
    if (layout == null) return
    val shownBadges = cinemaShownBadges
    // Apple's glass lies below the backdrop here, so nothing on the stage may ask for it.
    CompositionLocalProvider(LocalNativeGlassSurfaceHost provides null) {
        SideStageInfo(
            layout = layout,
            title = title,
            subtitle = if (isEpisode) {
                episodeLine()
            } else {
                null
            },
            isPlaying = playbackSnapshot.isPlaying,
            isLoading = playbackSnapshot.isLoading,
            positionMs = { playbackSnapshot.positionMs },
            durationMs = { playbackSnapshot.durationMs },
            onTogglePlayback = { togglePlayback() },
            badges = if (shownBadges.badges.isNotEmpty() || shownBadges.qualityPills.isNotEmpty()) {
                { CinemaBadgeLine(shownBadges) }
            } else {
                null
            },
            dock = { maxWidth -> RenderSideStageDock(layout, maxWidth, metrics) },
        )
        Box(Modifier.sideStageRect(layout.video).consumeWindowInsets(WindowInsets.safeContent)) {
            SideStageNoticePill(
                // A message such as the new speed takes its place for a moment.
                content = sideStageNoticeContent().takeIf { feedback == null },
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
            PlayerGestureOverlay(
                currentFeedback = feedback,
                renderedFeedback = renderedGestureFeedback,
                useLegacyLayout = false,
                horizontalSafePadding = 0.dp,
                horizontalPadding = 0.dp,
            )
        }
    }
}

@Composable
private fun PlayerScreenRuntime.sideStageNoticeContent(): SideStageNoticeContent? {
    val interval = activeSkipInterval
    val skip = interval?.internalSkipAction(skipIntervals, playbackSnapshot.durationMs)
    val countdown = nextEpisodeAutoPlayCountdown
    val stillWatching = stillWatchingCountdown
    val hasNext = isSeries && nextEpisodeInfo?.hasAired == true
    val notice = sideStageNotice(
        stillWatching = stillWatching != null,
        nextEpisodeCountingDown = hasNext && countdown != null,
        nextEpisodeOffered = hasNext && (showNextEpisodeCard || nextEpisodeAutoPlaySearching),
        canSkip = skip != null && !skipIntervalDismissed,
    )
    return when (notice) {
        SideStageNotice.STILL_WATCHING -> SideStageNoticeContent(
            title = stringResource(Res.string.player_still_watching_title),
            detail = stringResource(Res.string.player_still_watching_countdown, stillWatching ?: 0),
            dismissLabel = stringResource(Res.string.player_still_watching_exit),
            showDismissLabel = true,
            onClick = {
                if (!partyBlocksControl()) {
                    closeSideStagePanel()
                    onStillWatchingContinue()
                }
            },
            onDismiss = { exitFromStillWatching() },
        )
        SideStageNotice.NEXT_EPISODE -> SideStageNoticeContent(
            title = stringResource(Res.string.player_next_episode) + countdown?.let { " · ${it}s" }.orEmpty(),
            detail = if (nextEpisodeAutoPlaySearching && countdown == null) {
                stringResource(Res.string.player_next_episode_finding_source)
            } else {
                nextEpisodeInfo?.let { next ->
                    listOfNotNull(localizedSeasonEpisodeCode(next.season, next.episode), next.title.takeIf { it.isNotBlank() })
                        .joinToString(" · ")
                }
            },
            dismissLabel = stringResource(Res.string.action_close),
            onClick = {
                if (!partyBlocksControl()) {
                    closeSideStagePanel()
                    playNextEpisode()
                }
            },
            onDismiss = { dismissNextEpisode() },
        )
        SideStageNotice.SKIP -> SideStageNoticeContent(
            title = skipLabel(interval?.type, skip?.skipsToPostCredits == true),
            dismissLabel = stringResource(Res.string.action_close),
            onClick = { activeSkipInterval?.let(::skipInterval) },
            onDismiss = { dismissSkipInterval() },
        )
        null -> null
    }
}

/** The person's own buttons. One that opens something else puts the film back first. */
@Composable
private fun PlayerScreenRuntime.RenderSideStageDock(layout: SideStageLayout, maxWidth: Dp, metrics: PlayerLayoutMetrics) {
    DisposableEffect(Unit) {
        onDispose { cinemaMoreMenuOpen = false }
    }
    val ratingTarget = currentUserRatingTarget()
    val canRate = rememberCanRate(ratingTarget)
    val userRating = rememberUserRating(ratingTarget.takeIf { canRate })
    val partyState by PartyRepository.state.collectAsStateWithLifecycle()
    val partyAvailable by PartyRepository.available.collectAsStateWithLifecycle()
    val portraitPlayback by PlayerOrientationPreference.portrait.collectAsStateWithLifecycle()
    val orientationToggleSupported = rememberPlayerOrientationToggleSupported()

    val open = openSideStageButton()
    fun leaving(action: () -> Unit): () -> Unit = {
        closeSideStagePanel()
        action()
    }
    fun switching(button: PlayerToolbarButton, action: () -> Unit): () -> Unit =
        leaving { if (open != button) action() }

    PlayerControlActions(
        playbackSnapshot = playbackSnapshot,
        displayedPositionMs = playbackSnapshot.positionMs,
        showRemainingTime = showRemainingTime,
        onRuntimeClick = {},
        metrics = metrics,
        resizeMode = resizeMode,
        onSubtitleClick = switching(PlayerToolbarButton.SUBTITLES) {
            refreshTracks()
            showSubtitleModal = true
        },
        onSubtitleLongClick = {
            clearAutoSubtitleState()
            toggleSubtitlesFromControls()
        },
        onAudioClick = leaving {
            refreshTracks()
            showAudioModal = true
        },
        onSourcesClick = if (activeVideoId != null) {
            switching(PlayerToolbarButton.SOURCES) { openSourcesPanel() }
        } else null,
        onEpisodesClick = if (isSeries) {
            switching(PlayerToolbarButton.EPISODES) { openEpisodesPanel() }
        } else null,
        onChaptersClick = if (chapters.isNotEmpty()) leaving { openChaptersPanel() } else null,
        onNextEpisodeClick = nextEpisodeAction()?.let(::leaving),
        onSpeedClick = { showSpeedPanel = !showSpeedPanel },
        speedPickerVisible = showSpeedPanel,
        onSpeedSelected = { speed ->
            setPlaybackSpeedFromPicker(speed)
            showSpeedPanel = false
        },
        onSpeedPickerDismiss = { showSpeedPanel = false },
        // The small film always shows the whole picture, so the change is only seen at full size.
        onResizeModeClick = leaving { cycleResizeMode() },
        onResizeModeSelected = { selectResizeMode(it) },
        chapters = chapters,
        onVideoSettingsClick = if (isIos || isAnimePlayback) leaving { showVideoSettingsModal = true } else null,
        onOpenInExternalPlayer = externalPlayerAction()?.let(::leaving),
        onStreamInfoClick = leaving { openStreamInfo() },
        onSubmitIntroClick = submitIntroAction()?.let(::leaving),
        qualityLabel = playerQualityControlLabel(),
        onQualityClick = leaving { openQualityPanel() },
        onSwitchEngineClick = if (playerController?.playbackEngine != null) {
            leaving { showSwitchEngineConfirm = true }
        } else null,
        onInfoClick = leaving { openPlaybackInfo() },
        onRateClick = if (canRate) leaving { showUserRatingSheet = true } else null,
        userRating = userRating,
        onInteraction = { controlsActivityTick += 1 },
        cinemaLayout = true,
        cinemaPopoverDismissTick = cinemaPopoverDismissTick,
        onMoreMenuOpenChange = { cinemaMoreMenuOpen = it },
        onPictureInPictureClick = if (
            playerSettingsUiState.miniPlayerEnabled && playerController?.isPictureInPictureSupported() == true
        ) {
            leaving {
                InAppLogger.info("Player/PiP", "start requested")
                playerController?.startPictureInPicture()
                controlsVisible = false
            }
        } else null,
        onOrientationToggleClick = if (orientationToggleSupported) {
            { PlayerOrientationPreference.toggle() }
        } else null,
        isPortraitPlayback = portraitPlayback,
        onCastClick = if (playbackSnapshot.castAvailable || playbackSnapshot.castDeviceName != null) {
            { playerController?.showCastDialog() }
        } else null,
        isCasting = playbackSnapshot.castDeviceName != null,
        onPartyClick = if (partyAvailable) leaving { openPartyPanel() } else null,
        partyActive = partyState.party != null,
        onDiscTitlesClick = if (playbackSnapshot.discTitles.size > 1) leaving { openDiscTitlesPanel() } else null,
        onContentAdvisoryClick = if (parentalWarnings.isNotEmpty()) leaving { showParentalGuide = true } else null,
        cinemaPopoverMaxHeight = layout.info.y - 12.dp,
        dockFit = CinemaDockFit(maxWidth = maxWidth, openButton = open),
    )
}

/** The button whose panel is beside the film. */
private fun PlayerScreenRuntime.openSideStageButton(): PlayerToolbarButton? = when {
    showSubtitleModal -> PlayerToolbarButton.SUBTITLES
    showSourcesPanel -> PlayerToolbarButton.SOURCES
    showEpisodesPanel -> PlayerToolbarButton.EPISODES
    else -> null
}

/** Does what closing each panel does. The next one opens in the same step, so the film stays where it is. */
private fun PlayerScreenRuntime.closeSideStagePanel() {
    if (showSubtitleModal) {
        subtitleSyncPanel = null
        showSubtitleModal = false
    }
    if (showSourcesPanel) {
        showSourcesPanel = false
        PlayerStreamsRepository.stopSourcesLoading()
    }
    if (showEpisodesPanel) {
        showEpisodesPanel = false
        episodeStreamsPanelState = EpisodeStreamsPanelState()
        PlayerStreamsRepository.clearEpisodeStreams()
    }
    controlsVisible = true
    controlsActivityTick += 1
}

@Composable
internal fun PlayerScreenRuntime.episodeLine(): String =
    listOfNotNull(
        stringResource(
            Res.string.compose_player_episode_code_full,
            activeSeasonNumber ?: 0,
            activeEpisodeNumber ?: 0,
        ),
        activeEpisodeTitle?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
