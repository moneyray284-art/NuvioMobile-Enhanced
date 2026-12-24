package com.nuvio.app.features.player

import com.nuvio.app.features.tmdb.TmdbSettingsRepository

/** There is a list to show: the title brought one, or TMDB can be asked for it. */
internal val PlayerScreenRuntime.isCastListAvailable: Boolean
    get() = !isLiveTvPlayback && !isLiveEventPlayback &&
        (currentPlaybackMeta?.cast.orEmpty().isNotEmpty() || TmdbSettingsRepository.snapshot().let { it.enabled && it.useCredits })

internal fun PlayerScreenRuntime.playerCastRequest(): PlayerCastRequest = PlayerCastRequest(
    id = parentMetaId,
    type = contentType ?: parentMetaType,
    imdbId = currentPlaybackMeta?.imdbId,
    season = activeSeasonNumber.takeIf { isSeries },
    episode = activeEpisodeNumber.takeIf { isSeries },
)

internal fun PlayerScreenRuntime.openCastPanel() {
    showCastPanel = true
    showSourcesPanel = false
    showEpisodesPanel = false
    showChaptersPanel = false
    showQualityPanel = false
    showSpeedPanel = false
    showLiveChannelsPanel = false
    controlsVisible = false
}
