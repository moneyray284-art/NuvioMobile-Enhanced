package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.isIos
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

/*
 * Automatic quality for live streams on iOS. ExoPlayer changes the quality of an HLS stream by
 * itself; mpv, the only iOS engine, keeps the variant it opened. Switching mpv's tracks inside a
 * live stream freezes it for several seconds, so a change opens the playlist of the other variant.
 */

private const val SAMPLE_INTERVAL_MS = 250L

/** How long a quality has to play before a later error no longer counts as a failed change. */
private const val CHANGE_CONFIRMED_MS = 10_000L

@Composable
internal fun PlayerScreenRuntime.BindAutoQualityEffects() {
    if (!isIos) return
    LaunchedEffect(activeSourceUrl, playerQualityState.variants, selectedPlayerQualityId, autoQualityStopped) {
        adaptLiveQuality()
    }
}

/** Follows the connection while quality is on Auto. Returns at once when the stream cannot change. */
internal suspend fun PlayerScreenRuntime.adaptLiveQuality(timeSource: TimeSource = TimeSource.Monotonic) {
    if (selectedPlayerQualityId != null || autoQualityStopped) return
    if (!canOpenSingleQuality(playerQualityState)) return
    val ladder = autoQualityLadder(playerQualityState.variants)
    if (ladder.size < 2) return
    val isLive = PlayerQualityResolver.isLive(ladder.last(), activeSourceHeaders) ?: isLiveTvPlayback
    if (!isLive) return

    val playing = playerQualityState.selectedVariantFor(null)
    val policy = AutoQualityPolicy(
        bandwidths = ladder.map { it.bandwidth ?: 0L },
        startIndex = ladder.indexOfFirst { it.id == playing?.id }.takeIf { it >= 0 } ?: ladder.lastIndex,
    )
    InAppLogger.info(
        "Player/Quality",
        "auto quality follows the connection qualities=${ladder.joinToString(",") { it.qualityName }}",
    )
    val startedAt = timeSource.markNow()
    var playsSinceMs: Long? = null
    while (true) {
        delay(SAMPLE_INTERVAL_MS)
        val nowMs = startedAt.elapsedNow().inWholeMilliseconds
        val snapshot = playbackSnapshot
        if (snapshot.isOpening || errorMessage != null) {
            playsSinceMs = null
        } else {
            val since = playsSinceMs ?: nowMs.also { playsSinceMs = it }
            if (nowMs - since >= CHANGE_CONFIRMED_MS) autoQualityFallbackUrl = null
        }
        if (errorMessage != null) continue
        val next = policy.onSample(
            AutoQualitySample(
                nowMs = nowMs,
                isOpening = snapshot.isOpening,
                isStalled = snapshot.isLoading && !snapshot.isOpening,
                isPaused = !shouldPlay || (!snapshot.isPlaying && !snapshot.isLoading),
                positionMs = snapshot.positionMs,
                bufferedPositionMs = snapshot.bufferedPositionMs,
            ),
        ) ?: continue
        playsSinceMs = null
        changeAutoQuality(ladder[next])
    }
}

/** Whether [state] offers qualities that can each be opened alone. DRM keys belong to the channel's own URL. */
internal fun PlayerScreenRuntime.canOpenSingleQuality(state: PlayerQualitySelectionState): Boolean =
    state.hasSelectableQualities &&
        state.sourceUrl == activeSourceUrl.trim() &&
        PlaybackDrmRegistry.forUrl(activeSourceUrl) == null

private fun PlayerScreenRuntime.changeAutoQuality(variant: PlayerQualityVariant) {
    val previous = playerQualityState.selectedVariantFor(null)
    InAppLogger.info(
        "Player/Quality",
        "auto quality ${previous?.qualityName ?: "source"} -> ${variant.qualityName} " +
            "bandwidth=${variant.bandwidth ?: 0L}",
    )
    openAutoQuality(variant, fallbackUrl = activePlaybackSourceUrl)
}

/**
 * Makes Auto stand for [variant] and plays it. The playback key stays the same, so the player goes
 * on as after a short wait: no opening screen, and no seek back to where a live stream was.
 */
internal fun PlayerScreenRuntime.openAutoQuality(variant: PlayerQualityVariant, fallbackUrl: String?) {
    autoQualityFallbackUrl = fallbackUrl
    playerQualityState = playerQualityState.copy(recommendedVariantId = variant.id)
    activePlaybackSourceUrl = variant.playbackUrl
}

/**
 * When the quality Auto just opened does not play, goes back to what played before and leaves the
 * quality alone from then on. Returns true when the error must not be shown.
 */
internal fun PlayerScreenRuntime.tryUndoAutoQualityAfterError(message: String): Boolean {
    val fallbackUrl = autoQualityFallbackUrl ?: return false
    autoQualityFallbackUrl = null
    if (selectedPlayerQualityId != null || fallbackUrl == activePlaybackSourceUrl) return false
    InAppLogger.warn("Player/Quality", "auto quality failed, going back error=$message")
    autoQualityStopped = true
    val previous = playerQualityState.variants.firstOrNull { it.playbackUrl == fallbackUrl }
    playerQualityState = playerQualityState.copy(recommendedVariantId = previous?.id)
    activePlaybackSourceUrl = fallbackUrl
    return true
}

/**
 * The variants Auto moves between, from the lowest to the highest bitrate. It leaves out what Auto
 * never picks (qualities without hardware decoding, audio only) and a variant that costs more than
 * a sharper one.
 */
internal fun autoQualityLadder(variants: List<PlayerQualityVariant>): List<PlayerQualityVariant> {
    val decodable = variants.filter { it.isLikelyHardwareDecodable }.ifEmpty { variants }
    val withVideo = decodable.filter { it.sortHeight > 0 }.ifEmpty { decodable }
    val byBandwidth = withVideo
        .filter { (it.bandwidth ?: 0L) > 0L }
        .sortedBy { it.bandwidth }
        .distinctBy { it.bandwidth }
    var sharpest = 0
    return byBandwidth.filter { variant ->
        (variant.sortHeight >= sharpest).also { keeps -> if (keeps) sharpest = variant.sortHeight }
    }
}

/** Whether [text] is a media playlist of a running broadcast, whose old segments go away. */
internal fun isLiveHlsMediaPlaylist(text: String): Boolean =
    text.contains("#EXTINF", ignoreCase = true) &&
        !text.contains("#EXT-X-ENDLIST", ignoreCase = true) &&
        !text.contains("#EXT-X-PLAYLIST-TYPE", ignoreCase = true)
