package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamProxyHeaders
import com.nuvio.app.isIos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Manual quality tiers for live events whose addon gives every quality as a separate stream.
 * Automatic cross-feed switching is intentionally disabled so live sports playback never jumps to
 * another broadcast, commentary language, or live-clock offset behind the user's back.
 */

private const val LIST_STREAMS_AFTER_MS = 3_000L
private const val LIST_STREAMS_POLL_MS = 250L
private const val LIST_STREAMS_TIMEOUT_MS = 20_000L

/** A live stream is as long as what has been loaded of it; a replay is longer. */
private const val REPLAY_MIN_REMAINING_MS = 60_000L

private val LIVE_EVENT_TYPES = setOf("sport", "sports", "event", "events", "channel", "channels", "tv")

/** State for manual live-event quality tiers and in-place feed switches. */
internal class AutoSourceState {
    /** Deduplicated, match-filtered quality tiers (highest to lowest) for the active live event. */
    var tiers by mutableStateOf<List<LiveQualityTier>>(emptyList())

    /** True while fetching the event's streams to populate quality tiers. */
    var isLoadingTiers by mutableStateOf(false)

    /** Cached raw streams from the event's addon search so tiers can be recomputed after failures. */
    var loadedStreams: List<StreamItem> = emptyList()

    /** Active stream opened via the live Quality panel (null while on the user's original source). */
    var activeOverrideStream by mutableStateOf<StreamItem?>(null)
    var activeOverrideUrl by mutableStateOf<String?>(null)
    var activeOverrideHeaders by mutableStateOf<Map<String, String>?>(null)
    var activeOverrideResponseHeaders by mutableStateOf<Map<String, String>?>(null)
    var activeOverrideStreamType by mutableStateOf<String?>(null)

    /** Tier chosen manually in the Quality panel, plus rollback target if every candidate fails. */
    var selectedTierId by mutableStateOf<String?>(null)
    var fallbackStream: StreamItem? = null
    var fallbackUrl: String? = null
    val failedUrls = mutableSetOf<String>()

    fun resetForSourceChange() {
        tiers = emptyList()
        isLoadingTiers = false
        loadedStreams = emptyList()
        activeOverrideStream = null
        activeOverrideUrl = null
        activeOverrideHeaders = null
        activeOverrideResponseHeaders = null
        activeOverrideStreamType = null
        selectedTierId = null
        fallbackStream = null
        fallbackUrl = null
    }
}

internal fun isLiveEventType(
    contentType: String?,
    parentMetaType: String,
    seasonNumber: Int?,
): Boolean = contentType != "live" && seasonNumber == null &&
    (contentType ?: parentMetaType).trim().lowercase() in LIVE_EVENT_TYPES

internal val PlayerScreenRuntime.isLiveEventPlayback: Boolean
    get() = isLiveEventType(contentType, parentMetaType, activeSeasonNumber)

internal val PlayerScreenRuntime.isLiveEventReplay: Boolean
    get() = sportsSession?.isReplay == true ||
        (playbackSnapshot.durationMs - playbackSnapshot.bufferedPositionMs > REPLAY_MIN_REMAINING_MS)

/** True while playing a live TV channel or live sports/event broadcast (never movies, series, or replays). */
internal val PlayerScreenRuntime.isLiveStreamPlayback: Boolean
    get() = isLiveSource || (isLiveEventPlayback && !isLiveEventReplay)

internal fun PlayerScreenRuntime.currentLivePlaybackUrl(): String =
    autoSource.activeOverrideUrl ?: activeSourceUrl

internal fun PlayerScreenRuntime.currentLivePlaybackStream(): StreamItem =
    autoSource.activeOverrideStream ?: activeStreamItem()

internal fun PlayerScreenRuntime.currentLiveQualityTierId(): String? {
    val tiers = autoSource.tiers
    if (tiers.isEmpty()) return null
    val currentUrl = currentLivePlaybackUrl()
    tiers.firstOrNull { tier -> tier.candidates.any { it.url == currentUrl } }?.let { return it.id }
    val height = normalizeQualityHeight(
        streamLabelResolutionHeight(currentLivePlaybackStream().liveStreamLabel()) ?: playbackSnapshot.videoHeight,
    )
    if (height != null) {
        tiers.firstOrNull { it.height == height }?.let { return it.id }
    }
    return autoSource.selectedTierId?.takeIf { id -> tiers.any { it.id == id } }
}

internal fun PlayerScreenRuntime.effectiveLiveQualityState(): PlayerQualitySelectionState? {
    if (!isLiveEventPlayback || playerQualityState.hasSelectableQualities) return null
    if (isLiveEventReplay) return null
    val tiers = autoSource.tiers
    if (tiers.size < 2 && !autoSource.isLoadingTiers) return null
    return PlayerQualitySelectionState(
        isLoading = autoSource.isLoadingTiers && tiers.size < 2,
        sourceUrl = currentLivePlaybackUrl(),
        variants = tiers.map { tier ->
            val primary = tier.candidates.first()
            PlayerQualityVariant(
                id = tier.id,
                name = tier.label,
                width = null,
                height = tier.height,
                bandwidth = null,
                codecs = "",
                audioGroupId = null,
                absoluteUri = primary.url,
                playbackUrl = primary.url,
            )
        },
        recommendedVariantId = currentLiveQualityTierId(),
        supportsAuto = false,
        selectionFootnote = "Switches to another feed of this match at that quality.",
    )
}

@Composable
internal fun PlayerScreenRuntime.BindAutoSourceEffects() {
    if (!isLiveEventPlayback) return
    LaunchedEffect(activeVideoId, activeSourceUrl, playerQualityState.hasSelectableQualities) {
        if (playerQualityState.hasSelectableQualities) {
            autoSource.tiers = emptyList()
            autoSource.isLoadingTiers = false
            return@LaunchedEffect
        }
        val sourceUrl = activeSourceUrl
        var waitedMs = 0L
        while (!initialLoadCompleted && !showQualityPanel && waitedMs < LIST_STREAMS_AFTER_MS) {
            delay(LIST_STREAMS_POLL_MS)
            waitedMs += LIST_STREAMS_POLL_MS
            if (activeSourceUrl != sourceUrl) return@LaunchedEffect
        }
        loadLiveEventQualityTiers()
    }
    LaunchedEffect(playbackSnapshot.videoHeight, autoSource.activeOverrideUrl) {
        if (autoSource.loadedStreams.isNotEmpty() && !playerQualityState.hasSelectableQualities) {
            recomputeLiveQualityTiers()
        }
    }
    LaunchedEffect(autoSource.activeOverrideUrl, playbackSnapshot.isPlaying, playbackSnapshot.isLoading) {
        if (autoSource.fallbackUrl != null && playbackSnapshot.isPlaying && !playbackSnapshot.isLoading) {
            delay(10_000L)
            if (playbackSnapshot.isPlaying && !playbackSnapshot.isLoading) {
                autoSource.fallbackStream = null
                autoSource.fallbackUrl = null
            }
        }
    }
}

/** Loads the live event's addon streams and populates clean, filtered quality tiers. */
internal suspend fun PlayerScreenRuntime.loadLiveEventQualityTiers(
    listStreams: suspend () -> List<StreamItem> = { listLiveEventStreams() },
) {
    if (!isLiveEventPlayback || playerQualityState.hasSelectableQualities) return
    if (isLiveEventReplay) return
    val sourceUrl = activeSourceUrl
    autoSource.isLoadingTiers = true
    val streams = try {
        listStreams()
    } finally {
        if (activeSourceUrl == sourceUrl) autoSource.isLoadingTiers = false
    }
    if (activeSourceUrl != sourceUrl) return
    autoSource.loadedStreams = streams
    recomputeLiveQualityTiers()
}

internal fun PlayerScreenRuntime.recomputeLiveQualityTiers() {
    val anchor = activeStreamItem()
    val tiers = liveQualityTiers(
        eventTitle = title,
        currentStream = currentLivePlaybackStream(),
        currentUrl = currentLivePlaybackUrl(),
        currentVideoHeight = playbackSnapshot.videoHeight,
        streams = autoSource.loadedStreams,
        excludedUrls = autoSource.failedUrls,
        anchorStream = anchor,
        anchorUrl = activeSourceUrl,
    )
    autoSource.tiers = tiers
    InAppLogger.info(
        "Player/Quality",
        "live quality tiers count=${tiers.size} labels=${tiers.joinToString(",") { it.label }}",
    )
}

/**
 * Switches manually to a clean live-event quality tier (e.g. 1080p, 720p).
 * Returns true if [qualityId] matched a live quality tier.
 */
internal fun PlayerScreenRuntime.selectLiveQualityTier(qualityId: String?): Boolean {
    if (qualityId.isNullOrBlank()) return false
    val tier = autoSource.tiers.firstOrNull { it.id == qualityId } ?: return false
    val option = tier.candidates.firstOrNull { it.url !in autoSource.failedUrls } ?: return false
    showQualityPanel = false
    showSpeedPanel = false
    controlsVisible = true
    val currentUrl = currentLivePlaybackUrl()
    if (option.url == currentUrl && errorMessage == null) {
        autoSource.selectedTierId = tier.id
        return true
    }
    autoSource.fallbackStream = currentLivePlaybackStream()
    autoSource.fallbackUrl = currentUrl
    autoSource.selectedTierId = tier.id
    applyLiveQualityOption(option)
    InAppLogger.info(
        "Player/Quality",
        "live quality selected tier=${tier.label} url=${InAppLogger.redactUrl(option.url)}",
    )
    return true
}

private fun PlayerScreenRuntime.applyLiveQualityOption(option: LiveStreamOption) {
    flushWatchProgress()
    val stream = option.stream
    if (option.url == activeSourceUrl) {
        autoSource.activeOverrideStream = null
        autoSource.activeOverrideUrl = null
        autoSource.activeOverrideHeaders = null
        autoSource.activeOverrideResponseHeaders = null
        autoSource.activeOverrideStreamType = null
    } else {
        autoSource.activeOverrideStream = stream
        autoSource.activeOverrideUrl = option.url
        autoSource.activeOverrideHeaders = sanitizePlaybackHeaders(stream.behaviorHints.proxyHeaders?.request)
        autoSource.activeOverrideResponseHeaders = sanitizePlaybackResponseHeaders(stream.behaviorHints.proxyHeaders?.response)
        autoSource.activeOverrideStreamType = stream.streamType
    }
    activeStreamTitle = stream.streamLabel
    activeStreamSubtitle = stream.streamSubtitle
    activeProviderName = stream.addonName
    activeProviderAddonId = stream.addonId
    activeInitialPositionMs = 0L
    activeInitialProgressFraction = null
    errorMessage = null
    shouldPlay = true
    playbackSnapshot = playbackSnapshot.copy(
        isLoading = true,
        videoWidth = 0,
        videoHeight = 0,
        mediaInfoJson = "{}",
    )
    // On iOS, mpv swaps the stream in place via loadfile replace without recreating the surface or
    // flashing the opening loading screen. On Android, bumping playbackReloadCount rebuilds cleanly.
    activePlaybackSourceUrl = option.url
    if (!isIos) {
        playbackReloadCount += 1
        initialLoadCompleted = false
    }
    recomputeLiveQualityTiers()
}

/**
 * When a stream opened from the live Quality panel fails to play, tries the next verified backup
 * in the same tier; if none remain, reverts cleanly to the previous working stream.
 * Returns true when the error must not be shown.
 */
internal fun PlayerScreenRuntime.tryUndoAutoSourceAfterError(message: String): Boolean {
    val state = autoSource
    val failedUrl = state.activeOverrideUrl ?: return false
    if (failedUrl != activePlaybackSourceUrl) return false
    state.failedUrls += failedUrl

    val selectedTier = state.selectedTierId?.let { id -> state.tiers.firstOrNull { it.id == id } }
    val nextBackup = selectedTier?.candidates?.firstOrNull { it.url !in state.failedUrls }
    if (nextBackup != null) {
        InAppLogger.warn("Player/Quality", "live quality feed failed, trying tier backup error=$message")
        applyLiveQualityOption(nextBackup)
        return true
    }

    val fallbackStream = state.fallbackStream ?: return false
    val fallbackUrl = state.fallbackUrl ?: return false
    if (fallbackUrl == failedUrl) return false
    InAppLogger.warn("Player/Quality", "live quality tier failed, going back error=$message")
    state.fallbackStream = null
    state.fallbackUrl = null
    state.selectedTierId = null
    if (fallbackUrl == activeSourceUrl) {
        state.activeOverrideStream = null
        state.activeOverrideUrl = null
        state.activeOverrideHeaders = null
        state.activeOverrideResponseHeaders = null
        state.activeOverrideStreamType = null
        activeStreamTitle = fallbackStream.streamLabel
        activeStreamSubtitle = fallbackStream.streamSubtitle
        activeProviderName = fallbackStream.addonName
        activeProviderAddonId = fallbackStream.addonId
        errorMessage = null
        shouldPlay = true
        activePlaybackSourceUrl = activeSourceUrl
        if (!isIos) {
            playbackReloadCount += 1
            initialLoadCompleted = false
        }
        recomputeLiveQualityTiers()
    } else {
        applyLiveQualityOption(
            LiveStreamOption(
                stream = fallbackStream,
                url = fallbackUrl,
                bandwidth = streamLabelBandwidth(fallbackStream.liveStreamLabel()) ?: 0L,
                resolutionHeight = normalizeQualityHeight(streamLabelResolutionHeight(fallbackStream.liveStreamLabel())),
            ),
        )
    }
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
