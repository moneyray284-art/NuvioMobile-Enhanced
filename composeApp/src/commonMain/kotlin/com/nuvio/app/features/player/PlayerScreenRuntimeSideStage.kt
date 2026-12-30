package com.nuvio.app.features.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.i18n.localizedSeasonEpisodeCode
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.player.seekpreview.SeekPreviewCover
import com.nuvio.app.features.player.seekpreview.SeekPreviewRequests
import com.nuvio.app.features.player.skip.internalSkipAction
import com.nuvio.app.features.player.skip.skipLabel
import com.nuvio.app.features.ratings.toUserRatingTarget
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

@Composable
internal fun PlayerScreenRuntime.rememberVideoAspectRatio(): State<Float> = remember(this) {
    derivedStateOf {
        val snapshot = playbackSnapshot
        if (snapshot.videoWidth > 0 && snapshot.videoHeight > 0) {
            snapshot.videoWidth / snapshot.videoHeight.toFloat()
        } else {
            0f
        }
    }
}

/** Apart from the rest, so that only this follows the keyboard. */
@Composable
internal fun PlayerScreenRuntime.RenderPartyBesideOrOver(
    stage: SideStageLayout?,
    screenHeight: Dp,
    panelWidth: Dp,
    modal: Boolean,
    panelVisible: Boolean,
) {
    CompositionLocalProvider(LocalPlayerSideStage provides stage?.aboveKeyboard(screenHeight)) {
        Box(Modifier.fillMaxSize()) {
            RenderParty(
                runtime = this@RenderPartyBesideOrOver,
                panelWidth = panelWidth,
                modal = modal,
                panelVisible = panelVisible,
            )
        }
    }
}

/** Apart from the rest, so that only this follows the position while the film plays. */
@Composable
internal fun PlayerScreenRuntime.RenderSideStageInfo(
    layout: SideStageLayout?,
    isEpisode: Boolean,
    feedback: GestureFeedbackState?,
    metrics: PlayerLayoutMetrics,
    screenHeight: Dp,
    creditsShown: Boolean,
) {
    BesideFilm(layout) { shown, leaves ->
        RenderAroundSmallFilm(shown, leaves, isEpisode, feedback, metrics, screenHeight, creditsShown)
    }
}

@Composable
private fun PlayerScreenRuntime.RenderAroundSmallFilm(
    layout: SideStageLayout,
    leaves: Boolean,
    isEpisode: Boolean,
    feedback: GestureFeedbackState?,
    metrics: PlayerLayoutMetrics,
    screenHeight: Dp,
    creditsShown: Boolean,
) {
    val showsInfo = layout.aboveKeyboard(screenHeight).showsInfo
    val shownBadges = cinemaShownBadges
    // Apple's glass lies below the backdrop here, so nothing on the stage may ask for it.
    CompositionLocalProvider(LocalNativeGlassSurfaceHost provides null) {
        if (showsInfo) SideStageInfo(
            layout = layout,
            title = title,
            subtitle = if (isEpisode) {
                episodeLine()
            } else {
                null
            },
            isPlaying = steadySnapshot.isPlaying,
            isLoading = steadySnapshot.isLoading,
            snapshot = { playbackSnapshot },
            positionMs = { scrubbingPositionMs ?: playbackSnapshot.positionMs },
            onTogglePlayback = { togglePlayback() },
            onScrubChange = { positionMs ->
                isScrubbingTimeline = true
                scrubbingPositionMs = positionMs
            },
            onScrubFinished = { positionMs -> finishTimelineDrag(positionMs) },
            onTimelineTouchChange = { touching -> isTouchingTimeline = touching },
            chapters = chapters,
            badges = if (shownBadges.badges.isNotEmpty() || shownBadges.qualityPills.isNotEmpty()) {
                { CinemaBadgeLine(shownBadges) }
            } else {
                null
            },
            dock = { maxWidth -> RenderSideStageDock(maxWidth, leaves, metrics) },
            modifier = Modifier.belowFilm(layout),
        )
        Box(Modifier.sideStageRect(layout.video).consumeWindowInsets(WindowInsets.safeContent)) {
            RenderSideStageSeekPicture()
            // A message such as the new speed takes its place for a moment.
            // The panel for the credits already offers what comes next.
            val notice = sideStageNoticeContent().takeIf { feedback == null && !isScrubbingTimeline && !creditsShown }
            SideStageNoticePill(
                content = notice,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
            RenderPartyStatus(
                allowed = notice == null && feedback == null && !isScrubbingTimeline,
                onlyNews = true,
                onClick = {
                    closeSideStagePanel()
                    openPartyPanel()
                },
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            )
            val cinemaLayout = playerSettingsUiState.playerLayoutMode == PlayerLayoutMode.CINEMA
            if (cinemaLayout) CinemaSkipGlow(feedback, Modifier.clip(SideStageVideoShape))
            PlayerGestureOverlay(
                currentFeedback = feedback,
                renderedFeedback = renderedGestureFeedback,
                useLegacyLayout = false,
                horizontalSafePadding = 0.dp,
                horizontalPadding = 0.dp,
                cinemaLayout = cinemaLayout,
            )
        }
    }
}

/** While the time line is dragged the small film itself shows the place, until the video has got there. */
@Composable
private fun PlayerScreenRuntime.RenderSideStageSeekPicture() {
    DisposableEffect(Unit) {
        onDispose {
            // The panel went away under the finger, so nobody will let go of the line.
            if (isScrubbingTimeline) {
                isScrubbingTimeline = false
                scrubbingPositionMs = null
                activeSeekPreview?.endScrub()
            }
        }
    }
    val density = LocalDensity.current
    val keepsScreenShape = with(density) {
        smallFilmKeepsScreenShape(layoutSize.width.toDp(), layoutSize.height.toDp(), resizeMode, videoZoom)
    }
    val preview = activeSeekPreview
    val durationMs = playbackSnapshot.durationMs
    if (preview != null && durationMs > 0L) {
        SeekPreviewRequests(
            controller = preview,
            active = isTouchingTimeline,
            positionMs = (scrubbingPositionMs ?: playbackSnapshot.positionMs).coerceIn(0L, durationMs),
            durationMs = durationMs,
        )
    }
    SeekPreviewCover(
        picture = if (isScrubbingTimeline) preview?.frame?.bitmap else seekLanding?.bitmap,
        resizeMode = if (keepsScreenShape) resizeMode else PlayerResizeMode.Fit,
        zoom = if (keepsScreenShape) videoZoom else 1f,
        shade = 0f,
        modifier = Modifier.fillMaxSize().clip(SideStageVideoShape),
    )
}

@Composable
private fun PlayerScreenRuntime.sideStageNoticeContent(): SideStageNoticeContent? {
    val interval = activeSkipInterval
    val skip = interval?.internalSkipAction(skipIntervals, steadySnapshot.durationMs)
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
private fun PlayerScreenRuntime.RenderSideStageDock(maxWidth: Dp, leaves: Boolean, metrics: PlayerLayoutMetrics) {
    DisposableEffect(Unit) {
        onDispose { onStageMenuOpenChange(false) }
    }
    val ratingTarget = currentUserRatingTarget()
    val canRate = rememberCanRate(ratingTarget)
    val userRating = rememberUserRating(ratingTarget.takeIf { canRate })
    val partyState by PartyRepository.state.collectAsStateWithLifecycle()
    val partyAvailable by PartyRepository.available.collectAsStateWithLifecycle()
    val portraitPlayback by PlayerOrientationPreference.portrait.collectAsStateWithLifecycle()
    val orientationToggleSupported = rememberPlayerOrientationToggleSupported()

    val open = openSideStageButton()
    // The strip keeps the open panel's button until it is gone. Without it the others would move up while they fade.
    var lastOpen by remember { mutableStateOf(open) }
    SideEffect { if (!leaves) lastOpen = open }
    val partyOpen = isPartyBesideFilm()
    val discTitlesOpen = isDiscTitlesPanelOpen
    fun leaving(action: () -> Unit): () -> Unit = {
        closeSideStagePanel()
        action()
    }
    fun switching(button: PlayerToolbarButton, action: () -> Unit): () -> Unit =
        leaving { if (open != button) action() }

    val chapterPositionMs by remember(this) {
        derivedStateOf {
            val currentChapters = chapters
            val index = PlayerChapters.indexAt(currentChapters, playbackSnapshot.positionMs)
            if (index >= 0) currentChapters[index].startMs else -1L
        }
    }

    PlayerControlActions(
        playbackSnapshot = steadySnapshot,
        displayedPositionMs = chapterPositionMs,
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
        onAudioClick = switching(PlayerToolbarButton.AUDIO) {
            refreshTracks()
            showAudioModal = true
        },
        onSourcesClick = if ((!isLiveTvPlayback || sportsSession?.hasSources == true) && sourcesVideoId != null) {
            switching(PlayerToolbarButton.SOURCES) { openSourcesPanel() }
        } else null,
        onEpisodesClick = if (isSeries) {
            switching(PlayerToolbarButton.EPISODES) { openEpisodesPanel() }
        } else null,
        onChaptersClick = if (chapters.isNotEmpty()) {
            switching(PlayerToolbarButton.CHAPTERS) { openChaptersPanel() }
        } else null,
        onNextEpisodeClick = nextEpisodeAction()?.let(::leaving),
        onLiveChannelsClick = if (isLiveTvPlayback) {
            leaving { showLiveChannelsPanel = true }
        } else null,
        onMatchDetailsClick = if (sportsSession?.hasMatchDetails == true) {
            switching(PlayerToolbarButton.MATCH_DETAILS) { openMatchPanel() }
        } else null,
        onSpeedClick = { showSpeedPanel = !showSpeedPanel },
        speedPickerVisible = showSpeedPanel && !leaves,
        onSpeedSelected = { speed ->
            setPlaybackSpeedFromPicker(speed)
            showSpeedPanel = false
        },
        onSpeedPickerDismiss = { showSpeedPanel = false },
        // The small film always shows the whole picture, so the change is only seen at full size.
        onResizeModeClick = leaving { cycleResizeMode() },
        onResizeModeSelected = { selectResizeMode(it) },
        chapters = chapters,
        onVideoSettingsClick = if (isIos || isAnimePlayback) {
            switching(PlayerToolbarButton.VIDEO_SETTINGS) { showVideoSettingsModal = true }
        } else null,
        onOpenInExternalPlayer = externalPlayerAction()?.let(::leaving),
        onStreamInfoClick = leaving { openStreamInfo() },
        onSubmitIntroClick = submitIntroAction()?.let { switching(PlayerToolbarButton.SUBMIT_INTRO, it) },
        qualityLabel = playerQualityControlLabel(),
        onQualityClick = switching(PlayerToolbarButton.QUALITY) { openQualityPanel() },
        onSwitchEngineClick = if (playerController?.playbackEngine != null) {
            leaving { showSwitchEngineConfirm = true }
        } else null,
        onInfoClick = switching(PlayerToolbarButton.PLAYBACK_INFO) { openPlaybackInfo() },
        onRateClick = if (canRate) switching(PlayerToolbarButton.RATE) { showUserRatingSheet = true } else null,
        onCastListClick = if (isCastListAvailable) switching(PlayerToolbarButton.CAST) { openCastPanel() } else null,
        userRating = userRating,
        // Chosen in the menu beside the film, its picker moves to the controls of the full film, but the credits stay.
        sleepTimer = sleepTimerControl().let { it.copy(pickerVisible = it.pickerVisible && !leaves) },
        onInteraction = { controlsActivityTick += 1 },
        cinemaLayout = true,
        cinemaPopoverDismissTick = cinemaPopoverDismissTick,
        onMoreMenuOpenChange = ::onStageMenuOpenChange,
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
        onCastClick = if (steadySnapshot.castAvailable || steadySnapshot.castDeviceName != null) {
            { playerController?.showCastDialog() }
        } else null,
        isCasting = steadySnapshot.castDeviceName != null,
        onPartyClick = if (partyAvailable) leaving { if (!partyOpen) openPartyPanel() } else null,
        partyActive = partyState.party != null,
        onDiscTitlesClick = if (steadySnapshot.discTitles.size > 1) leaving { if (!discTitlesOpen) openDiscTitlesPanel() } else null,
        onContentAdvisoryClick = if (parentalWarnings.isNotEmpty()) leaving { showParentalGuide = true } else null,
        dockFit = CinemaDockFit(maxWidth = maxWidth, openButton = if (leaves) lastOpen else open),
    )
}

/** The button whose panel goes beside the film. */
internal fun PlayerScreenRuntime.openSideStageButton(): PlayerToolbarButton? = when {
    showSubtitleModal -> PlayerToolbarButton.SUBTITLES
    showSourcesPanel -> PlayerToolbarButton.SOURCES
    showEpisodesPanel && isSeries -> PlayerToolbarButton.EPISODES
    showAudioModal -> PlayerToolbarButton.AUDIO
    showChaptersPanel && chapters.isNotEmpty() -> PlayerToolbarButton.CHAPTERS
    showCastPanel -> PlayerToolbarButton.CAST
    showMatchPanel && sportsSession?.hasMatchDetails == true -> PlayerToolbarButton.MATCH_DETAILS
    showQualityPanel -> PlayerToolbarButton.QUALITY
    showVideoSettingsModal -> PlayerToolbarButton.VIDEO_SETTINGS
    showStreamInfoModal -> PlayerToolbarButton.PLAYBACK_INFO
    showUserRatingSheet && !isLiveTvPlayback && currentTrackingMedia().toUserRatingTarget() != null ->
        PlayerToolbarButton.RATE
    showSubmitIntroModal && activeSeasonNumber != null && activeEpisodeNumber != null &&
        submitIntroImdbId(activeVideoId, parentMetaId, metaUiState.meta?.id) != null -> PlayerToolbarButton.SUBMIT_INTRO
    else -> null
}

private val PlayerScreenRuntime.isDiscTitlesPanelOpen: Boolean
    get() = showDiscTitlesPanel && steadySnapshot.discTitles.size > 1

/** Any panel that lies over the full film in Cinema. The controls stay away behind it. */
internal val PlayerScreenRuntime.isPickerOverFilm: Boolean
    get() = showSubtitleModal || showAudioModal || showVideoSettingsModal || showSourcesPanel ||
        showEpisodesPanel || showQualityPanel || showStreamInfoModal || showUserRatingSheet ||
        showLiveChannelsPanel || showSubmitIntroModal || isPartyPanelOverVideo ||
        showCastPanel || showMatchPanel || (showChaptersPanel && chapters.isNotEmpty()) || isDiscTitlesPanelOpen

/** Any panel the film moves aside for, except the party. */
internal fun PlayerScreenRuntime.isStagePanelOpen(): Boolean =
    openSideStageButton() != null || isDiscTitlesPanelOpen || isMoreMenuBesideFilm

/** The party can open by itself, for a new film. It then waits for the panel that is already there. */
internal fun PlayerScreenRuntime.isPartyBesideFilm(): Boolean = showPartyPanel && !isStagePanelOpen()

/** What does not change from one moment to the next. PiP, a fold and the size of the screen count as well. */
internal val PlayerScreenRuntime.canMoveFilmAside: Boolean
    get() = isIos &&
        playerSettingsUiState.playerLayoutMode == PlayerLayoutMode.CINEMA &&
        playerSettingsUiState.cinemaSideStageEnabled &&
        initialLoadCompleted &&
        errorMessage == null &&
        !isMiniPresentation

/** The menu is a panel like the others: it takes the place of the open one, and closing it brings back the full film. */
internal fun PlayerScreenRuntime.onStageMenuOpenChange(open: Boolean) {
    if (open) closeOpenPanels()
    cinemaMoreMenuOpen = open
    isMoreMenuBesideFilm = open
}

/** Does what closing each panel does. The next one opens in the same step, so the film stays where it is. */
private fun PlayerScreenRuntime.closeSideStagePanel() {
    closeOpenPanels()
    isMoreMenuBesideFilm = false
    cinemaPopoverDismissTick += 1
}

private fun PlayerScreenRuntime.closeOpenPanels() {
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
    showAudioModal = false
    showChaptersPanel = false
    showCastPanel = false
    showQualityPanel = false
    showVideoSettingsModal = false
    showStreamInfoModal = false
    showUserRatingSheet = false
    showSubmitIntroModal = false
    showDiscTitlesPanel = false
    showMatchPanel = false
    showPartyPanel = false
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
