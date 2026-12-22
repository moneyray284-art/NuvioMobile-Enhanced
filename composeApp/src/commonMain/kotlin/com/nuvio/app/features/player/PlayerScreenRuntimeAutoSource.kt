package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamProxyHeaders
import com.nuvio.app.isIos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_auto_stream_better
import nuvio.composeapp.generated.resources.player_auto_stream_lighter
import org.jetbrains.compose.resources.getString

/*
 * Automatic quality for live events whose addon gives every quality as a stream of its own. A
 * stream like that has nothing to switch to inside it (see PlayerScreenRuntimeAutoQuality), so the
 * player moves to a lighter stream of the same event and back.
 */

private const val SAMPLE_INTERVAL_MS = 250L

/** The stream list is read once the stream plays, or after this long when it has trouble opening. */
private const val LIST_STREAMS_AFTER_MS = 5_000L
private const val LIST_STREAMS_TIMEOUT_MS = 20_000L

/** Another stream can be another channel, so it is left for a better one less eagerly than a quality. */
private const val RAISE_HOLD_MS = 60_000L

/** How long a stream has to play before a later error no longer counts as a failed switch. */
private const val SWITCH_CONFIRMED_MS = 10_000L

/** A live stream is as long as what has been loaded of it; a replay is longer. */
private const val REPLAY_MIN_REMAINING_MS = 60_000L

private val LIVE_EVENT_TYPES = setOf("sport", "sports", "event", "events", "channel", "tv")

/** What automatic switching did to the event that plays. */
internal class AutoSourceState {
    /** The stream the user opened: the best one to go back up to. */
    var chosen: StreamItem? = null

    /** The URL that was opened automatically; any other URL is the user's choice. */
    var openedUrl: String? = null

    /** What to go back to when the stream just opened does not play. */
    var fallback: StreamItem? = null
    val failedUrls = mutableSetOf<String>()

    /** Streams that were left for a lighter one. Opening one of them again means: stay on it. */
    val leftUrls = mutableSetOf<String>()
}

internal val PlayerScreenRuntime.isLiveEventPlayback: Boolean
    get() = !isLiveTvPlayback && activeSeasonNumber == null &&
        (contentType ?: parentMetaType).trim().lowercase() in LIVE_EVENT_TYPES

@Composable
internal fun PlayerScreenRuntime.BindAutoSourceEffects() {
    if (!isIos || !isLiveEventPlayback) return
    LaunchedEffect(activeVideoId) {
        autoSource = AutoSourceState()
        while (true) adaptLiveSource()
    }
}

/**
 * Follows the connection with the streams of the live event that plays. Returns when another source
 * was opened by the user or after an error.
 */
internal suspend fun PlayerScreenRuntime.adaptLiveSource(
    timeSource: TimeSource = TimeSource.Monotonic,
    listStreams: suspend () -> List<StreamItem> = { listLiveEventStreams() },
    announce: suspend (isLighter: Boolean) -> Unit = ::announceAutoSource,
) {
    val state = autoSource
    var currentUrl = activeSourceUrl
    val playing = activeStreamItem()
    val isUserChoice = currentUrl != state.openedUrl
    if (isUserChoice) {
        state.chosen = playing
        state.fallback = null
    }
    val startedAt = timeSource.markNow()
    fun nowMs() = startedAt.elapsedNow().inWholeMilliseconds
    suspend fun awaitOtherSource() {
        while (activeSourceUrl == currentUrl) delay(SAMPLE_INTERVAL_MS)
    }
    if (isUserChoice && currentUrl in state.leftUrls) return awaitOtherSource()

    while (!initialLoadCompleted && nowMs() < LIST_STREAMS_AFTER_MS) {
        delay(SAMPLE_INTERVAL_MS)
        if (activeSourceUrl != currentUrl) return
    }
    val chosen = (state.chosen ?: playing).let { stream ->
        stream.toLiveStreamOption() ?: playerQualityState.variants.singleOrNull()?.bandwidth
            ?.takeIf { it > 0L && stream.url == currentUrl }
            ?.let { LiveStreamOption(stream, currentUrl, it) }
    }
    val ladder = chosen?.let { liveStreamLadder(it, listStreams(), state.failedUrls) }.orEmpty()
    if (activeSourceUrl != currentUrl) return
    InAppLogger.info(
        "Player/Source",
        "auto stream needs=${chosen?.bandwidth ?: 0L} lighter=${(ladder.size - 1).coerceAtLeast(0)} " +
            "steps=${ladder.joinToString(",") { it.bandwidth.toString() }}",
    )
    if (ladder.size < 2) return awaitOtherSource()

    val policy = AutoQualityPolicy(
        bandwidths = ladder.map { it.bandwidth },
        startIndex = ladder.indexOfFirst { it.url == currentUrl }.takeIf { it >= 0 }
            ?: ladder.indexOfLast { it.bandwidth <= (playing.toLiveStreamOption()?.bandwidth ?: 0L) }.coerceAtLeast(0),
        raiseHoldMs = RAISE_HOLD_MS,
    )
    var playsSinceMs: Long? = null
    while (true) {
        delay(SAMPLE_INTERVAL_MS)
        if (activeSourceUrl != currentUrl) return
        val now = nowMs()
        val snapshot = playbackSnapshot
        if (snapshot.isOpening || errorMessage != null) {
            playsSinceMs = null
        } else {
            val since = playsSinceMs ?: now.also { playsSinceMs = it }
            if (now - since >= SWITCH_CONFIRMED_MS) state.fallback = null
        }
        val isReplay = snapshot.durationMs - snapshot.bufferedPositionMs > REPLAY_MIN_REMAINING_MS
        if (errorMessage != null || isReplay || playerQualityState.hasSelectableQualities ||
            isPartySynced || snapshot.castDeviceName != null
        ) {
            continue
        }
        val from = policy.index
        val next = policy.onSample(
            AutoQualitySample(
                nowMs = now,
                isOpening = snapshot.isOpening,
                isStalled = snapshot.isLoading && !snapshot.isOpening,
                isPaused = !shouldPlay || (!snapshot.isPlaying && !snapshot.isLoading),
                positionMs = snapshot.positionMs,
                bufferedPositionMs = snapshot.bufferedPositionMs,
            ),
        ) ?: continue
        val option = ladder[next]
        InAppLogger.info("Player/Source", "auto stream ${ladder[from].bandwidth} -> ${option.bandwidth}")
        if (next < from) state.leftUrls += currentUrl
        playsSinceMs = null
        openAutoSource(option.stream, option.url, fallback = activeStreamItem())
        currentUrl = option.url
        announce(next < from)
    }
}

/** Plays [stream] in place of the current one, from where the broadcast is now. */
internal fun PlayerScreenRuntime.openAutoSource(stream: StreamItem, url: String, fallback: StreamItem?) {
    autoSource.openedUrl = url
    autoSource.fallback = fallback
    flushWatchProgress()
    setActiveSource(stream, url)
    activeInitialPositionMs = 0L
    activeInitialProgressFraction = null
}

/**
 * When the stream that was just opened automatically does not play, goes back to the one before it
 * and does not try it again. Returns true when the error must not be shown.
 */
internal fun PlayerScreenRuntime.tryUndoAutoSourceAfterError(message: String): Boolean {
    val state = autoSource
    val fallback = state.fallback ?: return false
    val fallbackUrl = fallback.playableDirectUrl ?: return false
    if (activeSourceUrl != state.openedUrl || fallbackUrl == activeSourceUrl) return false
    InAppLogger.warn("Player/Source", "auto stream failed, going back error=$message")
    state.failedUrls += activeSourceUrl
    openAutoSource(fallback, fallbackUrl, fallback = null)
    return true
}

/** The stream that plays. A player opened from a saved link only knows its label and headers. */
private fun PlayerScreenRuntime.activeStreamItem(): StreamItem =
    activeStream?.takeIf { it.playableDirectUrl == activeSourceUrl } ?: StreamItem(
        name = activeStreamTitle,
        description = activeStreamSubtitle,
        url = activeSourceUrl,
        addonName = activeProviderName,
        addonId = activeProviderAddonId.orEmpty(),
        streamType = activeStreamType,
        behaviorHints = StreamBehaviorHints(
            proxyHeaders = StreamProxyHeaders(request = activeSourceHeaders, response = activeSourceResponseHeaders),
        ),
    )

/** The event's streams. The search the stream screen already did is reused. */
private suspend fun PlayerScreenRuntime.listLiveEventStreams(): List<StreamItem> {
    val videoId = activeVideoId ?: return emptyList()
    PlayerStreamsRepository.loadSources(
        type = contentType ?: parentMetaType,
        parentMetaId = parentMetaId,
        videoId = videoId,
        season = activeSeasonNumber,
        episode = activeEpisodeNumber,
    )
    withTimeoutOrNull(LIST_STREAMS_TIMEOUT_MS) {
        PlayerStreamsRepository.sourceState.first { state ->
            state.emptyStateReason != null || (!state.isAnyLoading && state.groups.isNotEmpty())
        }
    }
    // The sources panel may be open and still be loading the rest.
    if (!showSourcesPanel) PlayerStreamsRepository.stopSourcesLoading()
    return PlayerStreamsRepository.sourceState.value.groups.flatMap { it.streams }
}

private suspend fun announceAutoSource(isLighter: Boolean) {
    NuvioToastController.show(
        getString(if (isLighter) Res.string.player_auto_stream_lighter else Res.string.player_auto_stream_better),
    )
}
