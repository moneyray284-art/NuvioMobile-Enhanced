package com.nuvio.app.features.player

import com.nuvio.app.features.player.skip.SkipButtonPlayback
import com.nuvio.app.core.ui.isKineticTheme
import com.nuvio.app.core.ui.appTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState
import com.nuvio.app.features.p2p.P2pLoadingStatus
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.player.skip.MovieRecommendationCard
import com.nuvio.app.features.player.skip.NextEpisodeCard
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import com.nuvio.app.features.player.skip.SkipIntroButton
import com.nuvio.app.features.player.skip.SkipInterval

@Composable
internal fun BoxScope.PlayerPlaybackOverlays(
    playerControlsLocked: Boolean,
    useLegacyLayout: Boolean,
    useCinemaLayout: Boolean = false,
    lockedOverlayVisible: Boolean,
    showRemainingTime: Boolean = false,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    horizontalSafePadding: Dp,
    onUnlock: () -> Unit,
    showOpeningOverlay: Boolean,
    backdropArtwork: String?,
    logo: String?,
    title: String,
    onBackWithProgress: () -> Unit,
    openingLoadingMessage: String?,
    openingNetworkSpeed: String? = null,
    p2pInitialLoadingProgress: Float?,
    showP2pRebufferStats: Boolean,
    p2pRebufferMessage: String?,
    p2pRebufferProgress: Float?,
    currentGestureFeedback: GestureFeedbackState?,
    renderedGestureFeedback: GestureFeedbackState?,
    initialLoadCompleted: Boolean,
    pausedOverlayVisible: Boolean,
    activeSkipInterval: SkipInterval?,
    skipsToPostCredits: Boolean,
    skipIntervalDismissed: Boolean,
    controlsVisible: Boolean,
    onSkipInterval: (SkipInterval) -> Unit,
    onDismissSkipInterval: () -> Unit,
    sliderEdgePadding: Dp,
    overlayBottomPadding: Dp,
    isSeries: Boolean,
    nextEpisodeInfo: NextEpisodeInfo?,
    showNextEpisodeCard: Boolean,
    nextEpisodeAutoPlaySearching: Boolean,
    nextEpisodeAutoPlaySourceName: String?,
    nextEpisodeAutoPlayCountdown: Int?,
    blurUnwatchedEpisodes: Boolean,
    onPlayNextEpisode: () -> Unit,
    onDismissNextEpisode: () -> Unit,
    movieRecommendations: List<MetaPreview> = emptyList(),
    showMovieRecommendationCard: Boolean = false,
    movieRecommendationStage: Int = 0,
    onOpenMovieRecommendation: (MetaPreview) -> Unit = {},
    onDismissMovieRecommendations: () -> Unit = {},
    stillWatchingCountdown: Int?,
    onContinueStillWatching: () -> Unit,
    onExitStillWatching: () -> Unit,
    errorMessage: String?,
    onDismissError: () -> Unit,
    hideCinemaSkipOverlays: Boolean = false,
    keepSkipIntroVisibleWhenHudHidden: Boolean = false,
    skipOverlayGlassEnabled: Boolean = true,
    solidCinemaNextEpisodeBackground: Boolean = false,
    suppressNextEpisodeCard: Boolean = false,
    suppressMovieRecommendationCard: Boolean = false,
    suppressSkipIntroButton: Boolean = false,
    /** The latest one, for what follows the film: [playbackSnapshot] only keeps up while the lock screen shows. */
    currentPlaybackSnapshot: () -> PlayerPlaybackSnapshot = { playbackSnapshot },
) {
    var skipHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val anchorBottom = with(density) { PlayerEndTimeAnchor.topFromBottomPx.toDp() }
    val anchorEnd = with(density) { PlayerEndTimeAnchor.endFromRightPx.toDp() }
    val stackEnd = if (anchorEnd > 0.dp) anchorEnd else sliderEdgePadding
    val cinemaHiddenBottom = playerTimelineBottomInsets(metrics).asPaddingValues().calculateBottomPadding() + 20.dp
    val targetStackBottom = if (keepSkipIntroVisibleWhenHudHidden && !controlsVisible) {
        cinemaHiddenBottom
    } else {
        (if (anchorBottom > 0.dp) anchorBottom else overlayBottomPadding) + PlayerSkipButtonGap
    }
    val stackBottom by animateDpAsState(
        targetValue = targetStackBottom,
        animationSpec = tween(durationMillis = 260),
        label = "player_overlay_stack_bottom",
    )
    val cardBottom = if (skipHeightPx > 0) {
        stackBottom + with(density) { skipHeightPx.toDp() } + PlayerSkipButtonGap
    } else {
        stackBottom
    }
    AnimatedVisibility(
        visible = playerControlsLocked && lockedOverlayVisible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
    ) {
        @OptIn(ExperimentalAnimationApi::class)
        val lockedOverlayGlassAlpha = transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) tween(180) else tween(150)
            },
            label = "locked_overlay_glass_alpha",
        ) { state ->
            if (state == EnterExitState.Visible) 1f else 0f
        }
        CompositionLocalProvider(LocalNativeGlassAlphaState provides lockedOverlayGlassAlpha) {
            if (useCinemaLayout) {
                CinemaLockedOverlay(
                    playbackSnapshot = playbackSnapshot,
                    displayedPositionMs = displayedPositionMs,
                    metrics = metrics,
                    horizontalSafePadding = horizontalSafePadding,
                    showRemainingTime = showRemainingTime,
                    onUnlock = onUnlock,
                )
            } else {
                LockedPlayerOverlay(
                    playbackSnapshot = playbackSnapshot,
                    displayedPositionMs = displayedPositionMs,
                    metrics = metrics,
                    horizontalSafePadding = horizontalSafePadding,
                    onUnlock = onUnlock,
                    useLegacyLayout = useLegacyLayout,
                    showRemainingTime = showRemainingTime,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    AnimatedVisibility(
        visible = showOpeningOverlay,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        OpeningOverlay(
            artwork = backdropArtwork,
            logo = logo,
            title = title,
            onBack = onBackWithProgress,
            horizontalSafePadding = horizontalSafePadding,
            modifier = Modifier.fillMaxSize(),
            message = openingLoadingMessage,
            networkSpeed = openingNetworkSpeed,
            progress = p2pInitialLoadingProgress,
        )
    }

    P2pLoadingStatus(
        visible = showP2pRebufferStats && errorMessage == null,
        message = p2pRebufferMessage,
        progress = p2pRebufferProgress,
        modifier = Modifier
            .align(Alignment.Center)
            .padding(top = 58.dp),
    )

    PlayerGestureOverlay(
        currentFeedback = currentGestureFeedback,
        renderedFeedback = renderedGestureFeedback,
        useLegacyLayout = useLegacyLayout,
        horizontalSafePadding = horizontalSafePadding,
        horizontalPadding = metrics.horizontalPadding,
        cinemaLayout = useCinemaLayout,
        metrics = metrics,
    )


    if (isSeries && !suppressNextEpisodeCard && (!playerControlsLocked || stillWatchingCountdown != null)) {
        NextEpisodeCard(
            nextEpisode = nextEpisodeInfo,
            visible = !hideCinemaSkipOverlays &&
                (showNextEpisodeCard || nextEpisodeAutoPlaySearching || nextEpisodeAutoPlayCountdown != null ||
                    stillWatchingCountdown != null),
            isAutoPlaySearching = nextEpisodeAutoPlaySearching,
            autoPlaySourceName = nextEpisodeAutoPlaySourceName,
            autoPlayCountdownSec = nextEpisodeAutoPlayCountdown,
            stillWatchingCountdownSec = stillWatchingCountdown,
            blurred = blurUnwatchedEpisodes && nextEpisodeInfo?.isWatched == false,
            onPlayNext = if (stillWatchingCountdown != null) onContinueStillWatching else onPlayNextEpisode,
            onDismiss = if (stillWatchingCountdown != null) onExitStillWatching else onDismissNextEpisode,
            glassEnabled = skipOverlayGlassEnabled,
            solidDarkBackground = solidCinemaNextEpisodeBackground,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = stackEnd, bottom = cardBottom),
        )
    }

    if (!isSeries && !suppressMovieRecommendationCard && !playerControlsLocked) {
        MovieRecommendationCard(
            recommendations = movieRecommendations,
            stage = movieRecommendationStage,
            dismissed = !showMovieRecommendationCard,
            controlsVisible = controlsVisible,
            onOpen = onOpenMovieRecommendation,
            onDismiss = onDismissMovieRecommendations,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = stackEnd, bottom = cardBottom),
        )
    }

    if (!playerControlsLocked && !suppressSkipIntroButton) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = stackEnd, bottom = stackBottom)
                .onSizeChanged { skipHeightPx = it.height },
        ) {
            SkipIntroButton(
                interval = if (!initialLoadCompleted || pausedOverlayVisible) null else activeSkipInterval,
                skipsToPostCredits = skipsToPostCredits,
                dismissed = skipIntervalDismissed,
                controlsVisible = controlsVisible,
                overlayEnabled = !hideCinemaSkipOverlays,
                keepVisibleWhenHudHidden = keepSkipIntroVisibleWhenHudHidden,
                playback = if (
                    keepSkipIntroVisibleWhenHudHidden && activeSkipInterval != null && MaterialTheme.appTheme.isKineticTheme
                ) {
                    {
                        val current = currentPlaybackSnapshot()
                        SkipButtonPlayback(
                            positionMs = current.positionMs,
                            durationMs = current.durationMs,
                            isPlaying = current.isPlaying && !current.isLoading,
                            speed = current.playbackSpeed,
                        )
                    }
                } else {
                    null
                },
                glassEnabled = skipOverlayGlassEnabled,
                clearGlass = useCinemaLayout,
                onSkip = {
                    activeSkipInterval?.let(onSkipInterval)
                },
                onDismiss = onDismissSkipInterval,
            )
        }
    }

    if (errorMessage != null) {
        ErrorModal(
            message = errorMessage,
            onDismiss = onDismissError,
        )
    }
}

private val PlayerSkipButtonGap = 8.dp
