package com.nuvio.app.features.player

import com.nuvio.app.features.player.skip.contentEndPercentAt
import com.nuvio.app.features.player.skip.contentEndWithTolerance
import com.nuvio.app.features.addons.AddonEventDispatcher
import com.nuvio.app.features.addons.AddonPlayerAction
import com.nuvio.app.features.addons.AddonPlayerEventTarget
import com.nuvio.app.features.settings.ProfilePlayedTimeRepository
import com.nuvio.app.features.settings.ProfileWatchRecordRepository
import com.nuvio.app.features.settings.profilePlayingEpisode
import com.nuvio.app.features.tracking.TRACKING_COMPLETION_BAR_PERCENT
import com.nuvio.app.features.tracking.TrackingScrobbleAction
import com.nuvio.app.features.tracking.TrackingScrobbleCoordinator
import com.nuvio.app.features.tracking.TrackingScrobbleEvent
import com.nuvio.app.features.tracking.buildTrackingMediaReference
import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import com.nuvio.app.features.watchprogress.WatchProgressClock
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.isLiveTvSession

internal fun PlayerLaunch.externalPlaybackSession(): WatchProgressPlaybackSession = WatchProgressPlaybackSession(
    profileId = profileId,
    contentType = contentType ?: parentMetaType,
    parentMetaId = parentMetaId,
    parentMetaType = parentMetaType,
    videoId = videoId ?: parentMetaId,
    title = title,
    logo = logo,
    poster = poster,
    background = background,
    seasonNumber = seasonNumber,
    episodeNumber = episodeNumber,
    episodeTitle = episodeTitle,
    episodeThumbnail = episodeThumbnail,
    providerName = providerName,
    providerAddonId = providerAddonId,
    lastStreamTitle = streamTitle,
    lastStreamSubtitle = streamSubtitle,
    pauseDescription = pauseDescription,
    lastSourceUrl = sourceUrl,
)

/** How much was really played: no more than the position moved, and no more than the time the player was open. */
internal fun ExternalPlaybackResult.playedMs(startPositionMs: Long, openedForMs: Long?): Long {
    // MX Player says it got to the end without saying where that is.
    val endMs = if (positionMs <= 0L && !endedByUser) durationMs?.takeIf { it > 0L } else positionMs
    val movedMs = endMs?.let { it - startPositionMs }
    return (listOfNotNull(movedMs, openedForMs).minOrNull() ?: 0L).coerceAtLeast(0L)
}

internal suspend fun recordExternalPlaybackProgress(
    result: ExternalPlaybackResult,
    fallbackSession: WatchProgressPlaybackSession?,
    startPositionMs: Long = 0L,
    contentEndSeconds: Double? = null,
    startedAtMs: Long = 0L,
) {
    if (PlayerSettingsRepository.uiState.value.privateViewingEnabled) return
    // Sent on from the player in the app, but not what that one played.
    val session = (result.playbackSession ?: fallbackSession ?: return).copy(playerId = null)
    // A completed playback may carry no position at all (MX Player), so only drop position-less
    // results that were not reported as played to the end.
    if (result.positionMs <= 0L && result.endedByUser) return
    val durationMs = result.durationMs
    if (durationMs != null && isShortPlaceholderDuration(durationMs)) return
    // The credits start the launch resolved says where the content really ends, read the same
    // seconds early as the internal player reads it, so the tracker and the local row agree on it.
    val contentEndPercent = contentEndPercentAt(contentEndSeconds, durationMs ?: 0L)
        .contentEndWithTolerance(durationMs ?: 0L)
    if (!session.isLiveTvSession()) {
        val nowEpochMs = WatchProgressClock.nowEpochMs()
        val playedMs = result.playedMs(
            startPositionMs = startPositionMs,
            openedForMs = startedAtMs.takeIf { it > 0L }?.let { nowEpochMs - it },
        )
        ProfilePlayedTimeRepository.onPlayed(session.profileId, session.videoId, playerId = null, ranMs = playedMs)
        ProfileWatchRecordRepository.recordWatched(
            profileId = session.profileId,
            playedMs = playedMs,
            nowEpochMs = nowEpochMs,
            episode = session.profilePlayingEpisode(durationMs ?: 0L),
        )
    }
    WatchProgressRepository.upsertPlaybackProgress(
        session = session,
        snapshot = PlayerPlaybackSnapshot(
            isLoading = false,
            isPlaying = false,
            isEnded = !result.endedByUser,
            durationMs = durationMs ?: 0L,
            positionMs = result.positionMs,
        ),
        contentEndPercent = contentEndPercent,
    )
    if (durationMs != null && durationMs > 0L) {
        AddonEventDispatcher.player(
            target = AddonPlayerEventTarget(type = session.contentType, videoId = session.videoId),
            action = AddonPlayerAction.STOP,
            currentTimeMs = if (result.endedByUser) result.positionMs else durationMs,
            durationMs = durationMs,
        )
    }
    val media = buildTrackingMediaReference(
        contentType = session.parentMetaType,
        parentMetaId = session.parentMetaId,
        videoId = session.videoId,
        title = session.title,
        seasonNumber = session.seasonNumber,
        episodeNumber = session.episodeNumber,
        episodeTitle = session.episodeTitle,
    )
    if (media.hasResolvableIdentity) {
        val completed = !result.endedByUser
        val knownDurationMs = durationMs ?: 0L
        // A result the user ended without a duration has no percentage to report, and a completion
        // without one is the end by definition. A start is not sent: this result arrives after the
        // external player closed, so a watching-now report would be stale by the time it lands.
        val startedAboveCompletionBar = knownDurationMs > 0L &&
            startPositionMs > 0L &&
            startPositionMs.toDouble() / knownDurationMs.toDouble() * 100.0 >= TRACKING_COMPLETION_BAR_PERCENT
        val startProgressPercent = if (knownDurationMs > 0L && startPositionMs > 0L) {
            startPositionMs.toDouble() / knownDurationMs.toDouble() * 100.0
        } else {
            null
        }
        if (knownDurationMs > 0L || completed) {
            val progressPercent = if (completed || knownDurationMs <= 0L) {
                100.0
            } else {
                (result.positionMs.toDouble() / knownDurationMs.toDouble() * 100).coerceIn(0.0, 100.0)
            }
            runCatching {
                TrackingScrobbleCoordinator.scrobble(
                    profileId = session.profileId,
                    action = TrackingScrobbleAction.STOP,
                    event = TrackingScrobbleEvent(
                        media = media,
                        progressPercent = progressPercent,
                        contentEndPercent = contentEndPercent,
                        sessionless = startedAboveCompletionBar,
                        hasPlaybackSession = !startedAboveCompletionBar,
                        startProgressPercent = startProgressPercent,
                        playbackId = nextScrobblePlaybackId(),
                    ),
                )
            }
        }
    }
}
