package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Another source or another quality goes on from where the playback it replaces was. */
class PlayerReplacementPositionTest {
    private val otherSource = StreamItem(url = "https://example.com/other.mkv", addonName = "Addon", addonId = "addon")
    private val failed = PlayerPlaybackSnapshot()

    @AfterTest
    fun tearDown() {
        WatchProgressRepository.clearLocalState()
    }

    @Test
    fun sourceThatNeverOpenedHandsOnTheResumePosition() {
        val runtime = runtime(initialPositionMs = 1_200_000L)
        runtime.updatePlaybackSnapshot(failed)

        runtime.switchToSource(otherSource)

        assertEquals(otherSource.url, runtime.activeSourceUrl)
        assertEquals(1_200_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun sourceThatNeverOpenedHandsOnTheResumeFraction() {
        val runtime = runtime(initialProgressFraction = 0.5f)
        runtime.updatePlaybackSnapshot(failed)

        runtime.switchToSource(otherSource)

        assertEquals(0L, runtime.activeInitialPositionMs)
        assertEquals(0.5f, runtime.activeInitialProgressFraction)
    }

    @Test
    fun playingSourceIsReplacedWhereItIs() {
        val runtime = runtime(initialPositionMs = 1_200_000L)
        runtime.initialSeekApplied = true
        runtime.updatePlaybackSnapshot(playingAt(1_200_000L))
        runtime.updatePlaybackSnapshot(playingAt(300_000L))

        runtime.switchToSource(otherSource)

        assertEquals(300_000L, runtime.activeInitialPositionMs)
        assertNull(runtime.activeInitialProgressFraction)
    }

    @Test
    fun sourceThatBreaksOffIsReplacedWhereItGotTo() {
        val runtime = runtime()
        runtime.updatePlaybackSnapshot(playingAt(900_000L))
        runtime.updatePlaybackSnapshot(failed)

        runtime.switchToSource(otherSource)

        assertEquals(900_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun positionFromBeforeTheResumeSeekDoesNotCount() {
        val runtime = runtime(initialPositionMs = 1_200_000L)
        runtime.initialSeekApplied = true
        runtime.updatePlaybackSnapshot(playingAt(400L))

        runtime.switchToSource(otherSource)

        assertEquals(1_200_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun choosingAnotherPlaceReplacesTheResumePosition() = runTest {
        val runtime = runtime(initialPositionMs = 1_200_000L).apply { scope = backgroundScope }
        runtime.initialSeekApplied = true
        runtime.updatePlaybackSnapshot(playingAt(400L))
        runtime.scheduleProgressSyncAfterSeek(5_000L)
        runtime.updatePlaybackSnapshot(playingAt(5_000L))

        runtime.switchToSource(otherSource)

        assertEquals(5_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun linkThatDiesWhilePlayingIsReplacedWhereItGotTo() = runTest {
        val runtime = runtime().apply { scope = backgroundScope }
        runtime.updatePlaybackSnapshot(playingAt(900_000L))
        runtime.updatePlaybackSnapshot(endedAtTheEnd)

        assertTrue(runtime.playbackSnapshot.endedEarly)
        runtime.switchToSource(otherSource)

        assertEquals(900_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun placeChosenOnALinkThatDiesIsWhereTheNextSourceStarts() = runTest {
        val runtime = runtime().apply { scope = backgroundScope }
        runtime.updatePlaybackSnapshot(playingAt(900_000L))
        runtime.scheduleProgressSyncAfterSeek(4_000_000L)
        runtime.updatePlaybackSnapshot(playingAt(4_000_000L).copy(isLoading = true, isPlaying = false))
        // Without data there, mpv moves to the end of the file.
        runtime.updatePlaybackSnapshot(playingAt(DURATION_MS).copy(isLoading = true, isPlaying = false))
        runtime.updatePlaybackSnapshot(endedAtTheEnd)

        assertTrue(runtime.playbackSnapshot.endedEarly)
        // The chosen place never showed, so it is not saved as watched.
        assertEquals(900_000L, runtime.reachedSnapshot.positionMs)
        runtime.switchToSource(otherSource)

        assertEquals(4_000_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun shortPlaceholderClipDoesNotReplaceTheResumePosition() {
        val runtime = runtime(initialPositionMs = 20_000L)
        runtime.initialSeekApplied = true
        runtime.updatePlaybackSnapshot(playingAt(8_000L).copy(durationMs = 30_000L))

        runtime.switchToSource(otherSource)

        assertEquals(20_000L, runtime.activeInitialPositionMs)
    }

    @Test
    fun anotherQualityOpensAnewWherePlaybackIs() {
        val runtime = qualityRuntime()
        runtime.resetIdentityStateIfNeeded()
        val previousKey = runtime.activePlaybackKey
        runtime.updatePlaybackSnapshot(playingAt(900_000L))

        runtime.selectPlayerQuality("720")
        runtime.resetIdentityStateIfNeeded()

        assertEquals("https://example.com/720.m3u8", runtime.activePlaybackSourceUrl)
        assertEquals(900_000L, runtime.activeInitialPositionMs)
        assertNotEquals(previousKey, runtime.activePlaybackKey)
        assertFalse(runtime.initialSeekApplied)
        assertNull(runtime.reachedPositionMs)
        // What the previous surface still reports belongs to the quality that was left.
        assertFalse(runtime.updatePlaybackSnapshot(playingAt(1_000L), previousKey))
    }

    @Test
    fun choosingTheQualityThatPlaysKeepsItPlaying() {
        val runtime = qualityRuntime()
        runtime.resetIdentityStateIfNeeded()
        val previousKey = runtime.activePlaybackKey
        runtime.updatePlaybackSnapshot(playingAt(900_000L))
        runtime.showQualityPanel = true

        runtime.selectPlayerQuality("1080")

        assertEquals("1080", runtime.selectedPlayerQualityId)
        assertEquals(previousKey, runtime.activePlaybackKey)
        assertFalse(runtime.playbackSnapshot.isLoading)
        assertFalse(runtime.showQualityPanel)
    }

    @Test
    fun anotherQualityAfterTheEndStartsOver() = runTest {
        val runtime = qualityRuntime().apply { scope = backgroundScope }
        runtime.updatePlaybackSnapshot(playingAt(DURATION_MS - 1_000L))
        runtime.updatePlaybackSnapshot(playingAt(DURATION_MS).copy(isPlaying = false, isEnded = true))

        runtime.selectPlayerQuality("720")

        assertEquals(0L, runtime.activeInitialPositionMs)
    }

    @Test
    fun resumeStartsAPlayerThatWasPausedFromOutside() {
        val controller = RecordingController()
        val runtime = runtime().apply { playerController = controller }
        runtime.updatePlaybackSnapshot(playingAt(900_000L).copy(isPlaying = false))
        assertTrue(runtime.shouldPlay)

        runtime.setPlaybackPlaying(true)

        assertEquals(1, controller.plays)
        assertTrue(runtime.shouldPlay)
    }

    @Test
    fun resumeLeavesAPlayingPlayerAlone() {
        val controller = RecordingController()
        val runtime = runtime().apply { playerController = controller }
        runtime.updatePlaybackSnapshot(playingAt(900_000L))

        runtime.setPlaybackPlaying(true)

        assertEquals(0, controller.plays)
    }

    private val endedAtTheEnd = playingAt(DURATION_MS).copy(isPlaying = false, isEnded = true)

    private fun playingAt(positionMs: Long) = PlayerPlaybackSnapshot(
        isLoading = false, isPlaying = true, positionMs = positionMs, durationMs = DURATION_MS,
    )

    private fun qualityRuntime() = runtime().apply {
        activePlaybackSourceUrl = "https://example.com/1080.m3u8"
        playerQualityState = PlayerQualitySelectionState(
            sourceUrl = activeSourceUrl,
            variants = listOf("1080", "720").map {
                PlayerQualityVariant(
                    id = it, name = it, width = null, height = null, bandwidth = null, codecs = "",
                    audioGroupId = null, absoluteUri = "https://example.com/$it.m3u8",
                    playbackUrl = "https://example.com/$it.m3u8",
                )
            },
            recommendedVariantId = "1080",
        )
    }

    private fun runtime(
        initialPositionMs: Long = 0L,
        initialProgressFraction: Float? = null,
    ) = PlayerScreenRuntime(
        PlayerScreenArgs(
            profileId = 1,
            title = "Title",
            sourceUrl = "https://example.com/video.m3u8",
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
            contentType = "movie",
            videoId = "tt1234567",
            parentMetaId = "tt1234567",
            parentMetaType = "movie",
            providerAddonId = null,
            torrentInfoHash = null,
            torrentFileIdx = null,
            torrentFilename = null,
            torrentTrackers = emptyList(),
            initialPositionMs = initialPositionMs,
            initialProgressFraction = initialProgressFraction,
        ),
    )

    private class RecordingController : PlayerEngineController {
        var plays = 0
        override fun play() { plays += 1 }
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun seekBy(offsetMs: Long) = Unit
        override fun retry() = Unit
        override fun setPlaybackSpeed(speed: Float) = Unit
        override fun getAudioTracks(): List<AudioTrack> = emptyList()
        override fun getSubtitleTracks(): List<SubtitleTrack> = emptyList()
        override fun applyAudioLanguagePreferences(languages: List<String>) = Unit
        override fun selectAudioTrack(index: Int) = Unit
        override fun selectSubtitleTrack(index: Int) = Unit
        override fun setSubtitleUri(url: String) = Unit
        override fun clearExternalSubtitle() = Unit
        override fun clearExternalSubtitleAndSelect(trackIndex: Int) = Unit
    }

    private companion object {
        const val DURATION_MS = 5_400_000L
    }
}
