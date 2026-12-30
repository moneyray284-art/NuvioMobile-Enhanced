package com.nuvio.app.features.player

import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.tmdb.TmdbSettingsRepository

/** There is a list to show: the title brought one, or TMDB can be asked for it. Files in the cloud and films from a TV provider have neither. */
internal val PlayerScreenRuntime.isCastListAvailable: Boolean
    get() = !isLiveTvPlayback && !isLiveEventPlayback &&
        !parentMetaType.equals(CloudLibraryContentType, ignoreCase = true) &&
        !parentMetaType.equals("live", ignoreCase = true) &&
        (currentPlaybackMeta?.cast.orEmpty().isNotEmpty() || TmdbSettingsRepository.snapshot().let { it.enabled && it.useCredits })

internal fun PlayerScreenRuntime.playerCastRequest(): PlayerCastRequest = PlayerCastRequest(
    id = parentMetaId,
    type = contentType ?: parentMetaType,
    imdbId = currentPlaybackMeta?.imdbId,
    season = activeSeasonNumber,
    episode = activeEpisodeNumber,
)

internal fun PlayerScreenRuntime.openCastPanel() {
    showCastPanel = true
    showSourcesPanel = false
    showEpisodesPanel = false
    showChaptersPanel = false
    showMatchPanel = false
    showQualityPanel = false
    showSpeedPanel = false
    showLiveChannelsPanel = false
    controlsVisible = false
}
