package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamProxyHeaders
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Manual quality tiers for single-quality live event streams (no automatic cross-feed switching). */
class AutoSourceRuntimeTest {
    @AfterTest
    fun tearDown() = WatchProgressRepository.clearLocalState()

    @Test
    fun loadingLiveEventTiersExposesCleanDeduplicatedManualOptions() = runTest {
        val runtime = eventRuntime()

        runtime.loadLiveEventQualityTiers(listStreams = { sampleMatchStreams() })

        val state = runtime.effectiveLiveQualityState()
        assertTrue(state != null)
        assertFalse(state.supportsAuto)
        assertEquals(listOf("1080p", "720p"), state.variants.map { it.qualityName })
        assertEquals("live-tier-1080", runtime.currentLiveQualityTierId())
        // No automatic switch happened during loading.
        assertEquals("https://example.com/sky-1080", runtime.currentLivePlaybackUrl())
    }

    @Test
    fun selectingALowerQualitySwitchesWithItsOwnHeadersAndReturningRestoresOriginal() = runTest {
        val runtime = eventRuntime()
        runtime.loadLiveEventQualityTiers(listStreams = { sampleMatchStreams() })

        assertTrue(runtime.selectLiveQualityTier("live-tier-720"))
        assertEquals("https://example.com/bein-720-a", runtime.activePlaybackSourceUrl)
        assertEquals("https://example.com/bein-720-a", runtime.currentLivePlaybackUrl())
        assertEquals(mapOf("Referer" to "https://bein-a.example.com/"), runtime.autoSource.activeOverrideHeaders)
        assertEquals("live-tier-720", runtime.currentLiveQualityTierId())
        assertEquals(0L, runtime.activeInitialPositionMs)

        // Switching back to 1080p returns to the exact stream originally opened and clears the override.
        assertTrue(runtime.selectLiveQualityTier("live-tier-1080"))
        assertEquals("https://example.com/sky-1080", runtime.activePlaybackSourceUrl)
        assertNull(runtime.autoSource.activeOverrideUrl)
        assertNull(runtime.autoSource.activeOverrideHeaders)
        assertEquals("live-tier-1080", runtime.currentLiveQualityTierId())
    }

    @Test
    fun aFailedTierFeedTriesItsBackupThenRevertsToPreviousWorkingStream() = runTest {
        val runtime = eventRuntime()
        runtime.loadLiveEventQualityTiers(listStreams = { sampleMatchStreams() })

        assertTrue(runtime.selectLiveQualityTier("live-tier-720"))
        assertEquals("https://example.com/bein-720-a", runtime.activePlaybackSourceUrl)

        // First 720p feed fails -> tries second 720p backup in the same tier.
        assertTrue(runtime.tryUndoAutoSourceAfterError("http 503"))
        assertEquals("https://example.com/bein-720-b", runtime.activePlaybackSourceUrl)
        assertNull(runtime.errorMessage)

        // Second 720p feed also fails -> reverts to original 1080p stream and removes failed tier.
        assertTrue(runtime.tryUndoAutoSourceAfterError("timeout"))
        assertEquals("https://example.com/sky-1080", runtime.activePlaybackSourceUrl)
        assertNull(runtime.autoSource.activeOverrideUrl)
        assertNull(runtime.effectiveLiveQualityState())
    }

    @Test
    fun replaysDoNotExposeLiveFeedQualitySwitching() = runTest {
        val runtime = eventRuntime().apply {
            playbackSnapshot = PlayerPlaybackSnapshot(
                durationMs = 7_200_000L,
                bufferedPositionMs = 120_000L,
            )
        }

        runtime.loadLiveEventQualityTiers(listStreams = { sampleMatchStreams() })

        assertNull(runtime.effectiveLiveQualityState())
    }

    @Test
    fun onlyLiveEventsOfAddonsAreFollowed() {
        assertTrue(testPlayerRuntime("sport", "https://example.com/a").isLiveEventPlayback)
        assertTrue(testPlayerRuntime("tv", "https://example.com/a").isLiveEventPlayback)
        assertFalse(testPlayerRuntime("live", "https://example.com/a").isLiveEventPlayback)
        assertFalse(testPlayerRuntime("movie", "https://example.com/a").isLiveEventPlayback)
        assertFalse(testPlayerRuntime("series", "https://example.com/a").isLiveEventPlayback)
    }

    @Test
    fun runtimeInitializesCleanlyForMoviesAndLiveHlsStreams() {
        val movieHls = testPlayerRuntime("movie", "https://example.com/movie/master.m3u8")
        assertNull(movieHls.activePlaybackSourceUrl)
        assertTrue(movieHls.playerQualityState.isLoading)

        val liveEventHls = testPlayerRuntime("sport", "https://example.com/live/index.m3u8")
        assertEquals("https://example.com/live/index.m3u8", liveEventHls.activePlaybackSourceUrl)
        assertFalse(liveEventHls.playerQualityState.isLoading)

        val liveTvHls = testPlayerRuntime("live", "https://example.com/channel/index.m3u8")
        assertEquals("https://example.com/channel/index.m3u8", liveTvHls.activePlaybackSourceUrl)
        assertFalse(liveTvHls.playerQualityState.isLoading)
    }

    @Test
    fun anErrorOfTheUsersOwnStreamIsShown() {
        assertFalse(testPlayerRuntime("sport", "https://example.com/a").tryUndoAutoSourceAfterError("failed"))
    }

    private fun eventRuntime(): PlayerScreenRuntime = testPlayerRuntime(
        contentType = "tv",
        sourceUrl = "https://example.com/sky-1080",
        streamSubtitle = "⚽ Kaizu | 📺 UK┃ SKY SPORTS PREMIER LEAGUE · Feed 1 [UK • English]\n📺 Quality: 1080p H264 50fps",
        title = "Everton vs. Manchester City",
    ).apply {
        activeStream = sampleMatchStreams().first()
    }

    private fun sampleMatchStreams(): List<StreamItem> = listOf(
        liveStream(
            id = "sky-1080",
            label = "⚽ Kaizu | 📺 UK┃ SKY SPORTS PREMIER LEAGUE · Feed 1 [UK • English]\n📺 Quality: 1080p H264 50fps",
            referer = "https://sky.example.com/",
        ),
        liveStream(
            id = "bein-720-a",
            label = "⚽ Kaizu | 📺 AU┃ BEIN SPORTS 1 [AU • English]\n📺 Quality: 720p H264 50fps · ~926 kbps TS",
            referer = "https://bein-a.example.com/",
        ),
        liveStream(
            id = "bein-720-b",
            label = "⚽ Kaizu | 📺 beIN Sports 1 · AU · Feed 1 [AU • English]\n📺 Quality: 720p H264 50fps · ~330 kbps TS",
            referer = "https://bein-b.example.com/",
        ),
        liveStream(
            id = "wrong-match",
            label = "⚽ Kaizu | 📺 AU (STAN 37) | Brentford v Crystal Palace [AU • English]\n📺 Quality: 480p",
            referer = "https://wrong.example.com/",
        ),
    )

    private fun liveStream(id: String, label: String, referer: String) = StreamItem(
        name = "Direct Stream",
        description = label,
        url = "https://example.com/$id",
        addonName = "Nuvio Live Sports",
        addonId = "nuvio-sports",
        behaviorHints = StreamBehaviorHints(
            proxyHeaders = StreamProxyHeaders(request = mapOf("Referer" to referer)),
        ),
    )
}
