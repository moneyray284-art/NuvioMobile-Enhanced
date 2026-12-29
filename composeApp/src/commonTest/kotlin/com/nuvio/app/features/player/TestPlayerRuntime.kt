package com.nuvio.app.features.player

import androidx.compose.ui.Modifier

/** A player on [sourceUrl] without a screen. */
internal fun testPlayerRuntime(
    contentType: String,
    sourceUrl: String,
    streamSubtitle: String? = null,
    title: String = "Title",
) = PlayerScreenRuntime(
    PlayerScreenArgs(
        profileId = 1,
        title = title,
        sourceUrl = sourceUrl,
        sourceAudioUrl = null,
        sourceHeaders = emptyMap(),
        sourceResponseHeaders = emptyMap(),
        streamType = null,
        providerName = "Provider",
        streamTitle = "Source",
        streamSubtitle = streamSubtitle,
        initialBingeGroup = null,
        pauseDescription = null,
        onBack = {},
        onOpenInExternalPlayer = null,
        onOpenExternalUrl = null,
        modifier = Modifier,
        logo = null,
        poster = null,
        background = null,
        seasonNumber = null,
        episodeNumber = null,
        episodeTitle = null,
        episodeThumbnail = null,
        contentType = contentType,
        videoId = "tt1234567",
        parentMetaId = "tt1234567",
        parentMetaType = "sport",
        providerAddonId = null,
        torrentInfoHash = null,
        torrentFileIdx = null,
        torrentFilename = null,
        torrentTrackers = emptyList(),
        initialPositionMs = 0L,
        initialProgressFraction = null,
    ),
)
