package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What an automatic quality change does to the playback it happens in. */
class AutoQualityRuntimeTest {
    @AfterTest
    fun tearDown() {
        PlaybackDrmRegistry.register(SOURCE_URL, null)
        WatchProgressRepository.clearLocalState()
    }

    @Test
    fun aChangeKeepsThePlaybackAndNamesTheNewQuality() {
        val runtime = qualityRuntime()
        val key = runtime.activePlaybackKey
        runtime.updatePlaybackSnapshot(playing())
        runtime.initialLoadCompleted = true

        runtime.openAutoQuality(runtime.variant("480"), fallbackUrl = runtime.activePlaybackSourceUrl)

        assertEquals("file:///480.m3u8", runtime.activePlaybackSourceUrl)
        assertEquals(key, runtime.activePlaybackKey)
        assertTrue(runtime.initialLoadCompleted)
        assertNull(runtime.selectedPlayerQualityId)
        assertEquals("480p", runtime.playerQualityState.labelFor(null))
        assertEquals(0L, runtime.activeInitialPositionMs)
    }

    @Test
    fun aQualityThatDoesNotPlayGoesBackOnce() {
        val runtime = qualityRuntime()
        runtime.openAutoQuality(runtime.variant("480"), fallbackUrl = runtime.activePlaybackSourceUrl)

        assertTrue(runtime.tryUndoAutoQualityAfterError("failed"))

        assertEquals("file:///1080.m3u8", runtime.activePlaybackSourceUrl)
        assertEquals("1080p", runtime.playerQualityState.labelFor(null))
        assertTrue(runtime.autoQualityStopped)
        assertFalse(runtime.tryUndoAutoQualityAfterError("failed again"))
    }

    @Test
    fun aChannelWhoseQualityDoesNotPlayGoesBackToItsOwnUrl() {
        val runtime = qualityRuntime(contentType = "live")
        runtime.openAutoQuality(runtime.variant("1080"), fallbackUrl = SOURCE_URL)

        assertTrue(runtime.tryUndoAutoQualityAfterError("failed"))

        assertEquals(SOURCE_URL, runtime.activePlaybackSourceUrl)
        assertNull(runtime.playerQualityState.recommendedVariantId)
    }

    @Test
    fun anErrorWithoutAChangeIsShown() {
        assertFalse(qualityRuntime().tryUndoAutoQualityAfterError("failed"))
    }

    @Test
    fun aQualityTheUserPicksEndsTheWayBack() {
        val runtime = qualityRuntime()
        runtime.openAutoQuality(runtime.variant("480"), fallbackUrl = runtime.activePlaybackSourceUrl)

        runtime.selectPlayerQuality("720")

        assertFalse(runtime.tryUndoAutoQualityAfterError("failed"))
        assertEquals("file:///720.m3u8", runtime.activePlaybackSourceUrl)
    }

    @Test
    fun choosingAutoAfterAChangeKeepsTheQualityItReached() {
        val runtime = qualityRuntime()
        runtime.openAutoQuality(runtime.variant("480"), fallbackUrl = null)
        val key = runtime.activePlaybackKey

        runtime.selectPlayerQuality(PlayerQualityAutoId)

        assertEquals("file:///480.m3u8", runtime.activePlaybackSourceUrl)
        assertEquals(key, runtime.activePlaybackKey)
    }

    @Test
    fun aChannelWithDrmKeysStaysOnItsOwnUrl() {
        val runtime = qualityRuntime(contentType = "live")
        assertTrue(runtime.canOpenSingleQuality(runtime.playerQualityState))

        PlaybackDrmRegistry.register(SOURCE_URL, PlaybackDrm(PlaybackDrmScheme.ClearKey, mapOf("aa" to "bb")))

        assertFalse(runtime.canOpenSingleQuality(runtime.playerQualityState))
    }

    private fun PlayerScreenRuntime.variant(id: String) = playerQualityState.variants.first { it.id == id }

    private fun playing() = PlayerPlaybackSnapshot(
        isLoading = false, isPlaying = true, positionMs = 900_000L, durationMs = 912_000L,
    )

    private fun qualityRuntime(contentType: String = "sport") = runtime(contentType).apply {
        activePlaybackSourceUrl = "file:///1080.m3u8"
        playerQualityState = PlayerQualitySelectionState(
            sourceUrl = activeSourceUrl,
            variants = listOf(1080, 720, 480).map {
                PlayerQualityVariant(
                    id = "$it", name = "", width = null, height = it, bandwidth = it * 4_000L, codecs = "",
                    audioGroupId = null, absoluteUri = "https://example.com/$it.m3u8", playbackUrl = "file:///$it.m3u8",
                )
            },
            recommendedVariantId = "1080",
        )
    }

    private fun runtime(contentType: String = "sport") = PlayerScreenRuntime(
        PlayerScreenArgs(
            profileId = 1,
            title = "Title",
            sourceUrl = SOURCE_URL,
            sourceAudioUrl = null,
            sourceHeaders = emptyMap(),
            sourceResponseHeaders = emptyMap(),
            streamType = null,
            providerName = "Provider",
            streamTitle = "Source",
            streamSubtitle = null,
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

    private companion object {
        const val SOURCE_URL = "https://example.com/video.m3u8"
    }
}
