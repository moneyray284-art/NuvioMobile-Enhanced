package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamProxyHeaders
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.test.advanceUntilIdle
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
        assertTrue(testPlayerRuntime("channels", "https://example.com/a").isLiveEventPlayback)
        assertFalse(testPlayerRuntime("tv", "https://example.com/a", seasonNumber = 1).isLiveEventPlayback)
        assertFalse(testPlayerRuntime("live", "https://example.com/a").isLiveEventPlayback)
        assertFalse(testPlayerRuntime("movie", "https://example.com/a").isLiveEventPlayback)
        assertFalse(testPlayerRuntime("series", "https://example.com/a").isLiveEventPlayback)
    }

    @Test
    fun liveEventsSkipWatchProgressAndSourceSwitchCarryOverWithoutAffectingMoviesOrReplays() {
        val liveEvent = testPlayerRuntime("tv", "https://example.com/live.m3u8").apply {
            playbackSnapshot = PlayerPlaybackSnapshot(durationMs = 49_000L, bufferedPositionMs = 49_000L)
            reachedPositionMs = 34_669L
        }
        assertTrue(liveEvent.isLiveStreamPlayback)
        assertFalse(liveEvent.shouldTrackWatchProgress)
        assertEquals(0L, liveEvent.sourceSwitchPositionMs(sampleMatchStreams().first()))

        val replayEvent = testPlayerRuntime("tv", "https://example.com/replay.m3u8").apply {
            playbackSnapshot = PlayerPlaybackSnapshot(durationMs = 7_200_000L, bufferedPositionMs = 120_000L)
            reachedPositionMs = 95_000L
        }
        assertFalse(replayEvent.isLiveStreamPlayback)
        assertTrue(replayEvent.shouldTrackWatchProgress)
        assertEquals(95_000L, replayEvent.sourceSwitchPositionMs(sampleMatchStreams().first()))

        val movie = testPlayerRuntime("movie", "https://example.com/movie.mkv").apply {
            playbackSnapshot = PlayerPlaybackSnapshot(durationMs = 7_200_000L, bufferedPositionMs = 120_000L)
            reachedPositionMs = 600_000L
        }
        assertFalse(movie.isLiveStreamPlayback)
        assertTrue(movie.shouldTrackWatchProgress)
        assertEquals(600_000L, movie.sourceSwitchPositionMs(sampleMatchStreams().first()))

        val series = testPlayerRuntime("series", "https://example.com/ep1.mkv", seasonNumber = 1).apply {
            playbackSnapshot = PlayerPlaybackSnapshot(durationMs = 2_700_000L, bufferedPositionMs = 120_000L)
            reachedPositionMs = 300_000L
        }
        assertFalse(series.isLiveStreamPlayback)
        assertTrue(series.shouldTrackWatchProgress)
        assertEquals(300_000L, series.sourceSwitchPositionMs(sampleMatchStreams().first()))
    }

    @Test
    fun playAfterEndRetriesLiveStreamsAndSeeksMoviesToStart() {
        val liveController = RecordingPlayerController()
        val liveRuntime = testPlayerRuntime("tv", "https://example.com/live.m3u8").apply {
            playerController = liveController
            playbackSnapshot = PlayerPlaybackSnapshot(
                isPlaying = false,
                isEnded = true,
                positionMs = 49_548L,
                durationMs = 49_493L,
                bufferedPositionMs = 49_493L,
            )
            shouldPlay = false
        }
        liveRuntime.togglePlayback()
        assertEquals(1, liveController.retryCount)
        assertEquals(1, liveController.playCount)
        assertTrue(liveController.seeks.isEmpty())
        assertTrue(liveRuntime.shouldPlay)

        val movieController = RecordingPlayerController()
        val movieRuntime = testPlayerRuntime("movie", "https://example.com/movie.mkv").apply {
            playerController = movieController
            playbackSnapshot = PlayerPlaybackSnapshot(
                isPlaying = false,
                isEnded = true,
                positionMs = 7_200_000L,
                durationMs = 7_200_000L,
                bufferedPositionMs = 7_200_000L,
            )
            shouldPlay = false
        }
        movieRuntime.togglePlayback()
        assertEquals(0, movieController.retryCount)
        assertEquals(listOf(0L), movieController.seeks)
        assertEquals(1, movieController.playCount)
    }

    @Test
    fun liveEndAutoReconnectsUpToLimitAndNeverTouchesMovies() = runTest {
        val liveController = RecordingPlayerController()
        val liveRuntime = testPlayerRuntime("tv", "https://example.com/live.m3u8").apply {
            scope = this@runTest
            playerController = liveController
            initialLoadCompleted = true
            playbackSnapshot = PlayerPlaybackSnapshot(
                isEnded = true,
                positionMs = 49_548L,
                durationMs = 49_493L,
                bufferedPositionMs = 49_493L,
            )
        }

        assertTrue(liveRuntime.tryReconnectLiveStreamAfterEnd(reconnectDelayMs = 1L))
        advanceUntilIdle()
        assertEquals(1, liveController.retryCount)

        liveRuntime.playbackSnapshot = liveRuntime.playbackSnapshot.copy(isEnded = true, isLoading = false)
        assertTrue(liveRuntime.tryReconnectLiveStreamAfterEnd(reconnectDelayMs = 1L))
        advanceUntilIdle()
        assertEquals(2, liveController.retryCount)

        // Third EOF within the window falls through instead of looping forever.
        liveRuntime.playbackSnapshot = liveRuntime.playbackSnapshot.copy(isEnded = true, isLoading = false)
        assertFalse(liveRuntime.tryReconnectLiveStreamAfterEnd(reconnectDelayMs = 1L))
        assertEquals(2, liveController.retryCount)

        val movieController = RecordingPlayerController()
        val movieRuntime = testPlayerRuntime("movie", "https://example.com/movie.mkv").apply {
            scope = this@runTest
            playerController = movieController
            initialLoadCompleted = true
            playbackSnapshot = PlayerPlaybackSnapshot(
                isEnded = true,
                positionMs = 7_200_000L,
                durationMs = 7_200_000L,
                bufferedPositionMs = 7_200_000L,
            )
        }
        assertFalse(movieRuntime.tryReconnectLiveStreamAfterEnd(reconnectDelayMs = 1L))
        assertEquals(0, movieController.retryCount)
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

    private class RecordingPlayerController : PlayerEngineController {
        var playCount = 0
        var pauseCount = 0
        var retryCount = 0
        val seeks = mutableListOf<Long>()

        override fun play() { playCount += 1 }
        override fun pause() { pauseCount += 1 }
        override fun seekTo(positionMs: Long) { seeks += positionMs }
        override fun seekBy(offsetMs: Long) {}
        override fun retry() { retryCount += 1 }
        override fun setPlaybackSpeed(speed: Float) {}
        override fun getAudioTracks(): List<AudioTrack> = emptyList()
        override fun getSubtitleTracks(): List<SubtitleTrack> = emptyList()
        override fun applyAudioLanguagePreferences(languages: List<String>) {}
        override fun selectAudioTrack(index: Int) {}
        override fun selectSubtitleTrack(index: Int) {}
        override fun setSubtitleUri(url: String) {}
        override fun clearExternalSubtitle() {}
        override fun clearExternalSubtitleAndSelect(trackIndex: Int) {}
    }
}
