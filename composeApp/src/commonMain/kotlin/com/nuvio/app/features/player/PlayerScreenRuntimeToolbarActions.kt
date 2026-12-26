package com.nuvio.app.features.player

import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.features.player.seekpreview.landingFor
import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.player.skip.creditsStartSeconds
import com.nuvio.app.features.player.skip.internalSkipAction
import com.nuvio.app.features.servers.ServerStreams
import kotlin.time.TimeSource

// What the player buttons do, for the controls over the video and the ones around the small film.
// An action is null when the button has nothing to do for what is playing.

internal fun PlayerScreenRuntime.nextEpisodeAction(): (() -> Unit)? =
    if (nextEpisodeInfo?.hasAired == true && !nextEpisodeAutoPlaySearching && nextEpisodeAutoPlayCountdown == null) {
        {
            if (!partyBlocksControl()) playNextEpisode()
        }
    } else null

internal fun PlayerScreenRuntime.openPlaybackInfo() {
    val selectedQuality = playerQualityState.selectedVariantFor(selectedPlayerQualityId)
    InAppLogger.info(
        "Player/Info",
        "open playback info selectedQuality=${selectedQuality?.qualityName ?: "source"} " +
            "actual=${playbackSnapshot.videoWidth ?: 0}x${playbackSnapshot.videoHeight ?: 0} " +
            "mediaInfoChars=${playbackSnapshot.mediaInfoJson.length} " +
            "source=${InAppLogger.redactUrl(activePlaybackSourceUrl ?: activeSourceUrl)}",
    )
    showStreamInfoModal = true
}

internal fun PlayerScreenRuntime.externalPlayerAction(): (() -> Unit)? =
    args.onOpenInExternalPlayer
        // External players cannot be handed ClearKey keys.
        ?.takeUnless { ServerStreams.isServerSourceId(activeProviderAddonId) || activeStream?.behaviorHints?.clearKeys != null }
        ?.let { openExternal ->
            {
                val loadedSubtitles = addonSubtitles
                    .takeIf { it.isNotEmpty() }
                    ?.map { sub ->
                        SubtitleInput(
                            url = sub.url,
                            name = buildString {
                                if (!sub.addonName.isNullOrBlank()) append("[${sub.addonName}] ")
                                append(sub.display)
                            },
                            lang = sub.language,
                        )
                    }
                PlayerStreamsRepository.pauseSearchForPlayback()
                openExternal(
                    ExternalPlayerPlaybackRequest(
                        sourceUrl = activeSourceUrl,
                        title = title,
                        streamTitle = activeStreamTitle,
                        sourceHeaders = activeSourceHeaders,
                        resumePositionMs = playbackSnapshot.positionMs,
                        durationMs = playbackSnapshot.durationMs.takeIf { it > 0L },
                        playbackSession = playbackSession,
                        subtitles = loadedSubtitles,
                        season = activeSeasonNumber,
                        episode = activeEpisodeNumber,
                        episodeTitle = activeEpisodeTitle,
                        contentEndSeconds = contentEndMarkerIntervals().creditsStartSeconds(),
                    ),
                )
            }
        }

internal fun PlayerScreenRuntime.submitIntroAction(): (() -> Unit)? =
    if (
        isSeries &&
        playerSettingsUiState.introSubmitEnabled &&
        playerSettingsUiState.introDbApiKey.isNotBlank()
    ) {
        {
            InAppLogger.info(
                "Player/SkipIntro",
                "open submit dialog videoId=${activeVideoId.orEmpty()} s=${activeSeasonNumber ?: 0} " +
                    "e=${activeEpisodeNumber ?: 0} positionMs=${scrubbingPositionMs ?: playbackSnapshot.positionMs}",
            )
            showSubmitIntroModal = true
        }
    } else {
        null
    }

internal fun PlayerScreenRuntime.skipInterval(interval: SkipInterval) {
    interval.internalSkipAction(skipIntervals, playbackSnapshot.durationMs)?.let { action ->
        val durationMs = playbackSnapshot.durationMs
        val requestedMs = if (durationMs > 0L) action.targetMs.coerceAtMost(durationMs - 1) else action.targetMs
        val seekMs = if (isPartyControlLocked) ownSeekTarget(requestedMs) else requestedMs
        if (seekMs != null) {
            InAppLogger.info(
                "Player/SkipIntro",
                "skip type=${interval.type} provider=${interval.provider} " +
                    "fromMs=${playbackSnapshot.positionMs} targetMs=$seekMs rawMs=${action.targetMs} " +
                    "postCredits=${action.skipsToPostCredits} " +
                    "startSec=${interval.startTime} endSec=${interval.endTime}",
            )
            playerController?.seekTo(seekMs)
            scheduleProgressSyncAfterSeek(seekMs)
            publishPartyPlayback(positionMs = seekMs)
            skipIntervalDismissed = true
        }
    }
}

internal fun PlayerScreenRuntime.dismissSkipInterval() {
    activeSkipInterval?.let { interval ->
        InAppLogger.debug(
            "Player/SkipIntro",
            "dismiss type=${interval.type} provider=${interval.provider} " +
                "positionMs=${playbackSnapshot.positionMs}",
        )
    }
    skipIntervalDismissed = true
}

internal fun PlayerScreenRuntime.dismissNextEpisode() {
    cancelNextEpisodeAutoPlay()
    nextEpisodeCardDismissed = true
    showNextEpisodeCard = false
}

internal fun PlayerScreenRuntime.startFromBeginning() {
    if (partyBlocksControl()) return
    playerController?.seekTo(0L)
    pendingSeekTarget = 0L to TimeSource.Monotonic.markNow()
    scheduleProgressSyncAfterSeek(0L)
    setPlaybackPlaying(true)
    publishPartyPlayback(positionMs = 0L)
}

/** What letting go of the time line does. */
internal fun PlayerScreenRuntime.finishTimelineDrag(positionMs: Long) {
    val targetMs = if (isPartyControlLocked) ownSeekTarget(positionMs) else positionMs
    if (targetMs == null) {
        isScrubbingTimeline = false
        scrubbingPositionMs = null
        return
    }
    seekLanding = activeSeekPreview?.landingFor(targetMs).also { landing ->
        InAppLogger.info(
            "Player/SeekPreview",
            "let go at ${targetMs / 1000}s: " + if (landing != null) {
                "showing the chosen picture until the video gets there"
            } else {
                "no picture close enough to show while it loads"
            },
        )
    }
    finishTimelineScrub(targetMs)
    playerController?.seekTo(targetMs)
    scheduleProgressSyncAfterSeek(targetMs)
    publishPartyPlayback(positionMs = targetMs)
}
