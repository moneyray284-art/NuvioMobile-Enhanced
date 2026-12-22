package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.nuvio.app.features.player.skip.AutoSkipSegmentType
import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Changing the quality with the player's effects running, the way the player screen runs them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlayerQualitySwitchTest {
    @get:Rule
    val compose = createComposeRule()
    private val scope = CoroutineScope(StandardTestDispatcher())
    private val playerVisible = mutableStateOf(true)

    @After
    fun cleanup() {
        playerVisible.value = false
        compose.waitForIdle()
        scope.cancel()
        WatchProgressRepository.clearLocalState()
    }

    @Test
    fun anotherQualityGoesOnFromTheSamePlaceWithTheSameAudio() {
        val runtime = startRuntime()
        val first = RecordingController()
        attach(runtime, first)
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playingAt(900_000L)) }
        compose.runOnIdle { first.selectAudioTrack(1) }

        compose.runOnIdle { runtime.selectPlayerQuality("720") }
        val second = RecordingController()
        attach(runtime, second)
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playingAt(0L)) }
        compose.waitForIdle()

        compose.runOnIdle {
            assertEquals(listOf(900_000L), second.seeks)
            assertTrue(first.seeks.isEmpty())
            assertTrue(second.getAudioTracks()[1].isSelected)
        }
    }

    @Test
    fun anIntroAtTheStartDoesNotPullTheResumedVideoBack() {
        val runtime = startRuntime(PlayerSettingsUiState(
            skipIntroEnabled = true,
            autoSkipSegmentTypes = AutoSkipSegmentType.entries.toSet(),
        ))
        attach(runtime, RecordingController())
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playingAt(900_000L)) }
        compose.runOnIdle { runtime.selectPlayerQuality("720") }
        val controller = RecordingController()
        attach(runtime, controller)
        compose.runOnIdle {
            runtime.skipIntervals = listOf(SkipInterval(0.0, 60.0, "intro", "test"))
            runtime.updatePlaybackSnapshot(playingAt(0L))
        }
        compose.waitForIdle()
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playingAt(900_000L)) }
        compose.waitForIdle()

        compose.runOnIdle { assertEquals(listOf(900_000L), controller.seeks) }
    }

    private fun playingAt(positionMs: Long) = PlayerPlaybackSnapshot(
        isLoading = false, isPlaying = true, positionMs = positionMs, durationMs = 5_400_000L,
    )

    private fun attach(runtime: PlayerScreenRuntime, controller: PlayerEngineController) {
        compose.waitForIdle()
        compose.runOnIdle {
            runtime.playerController = controller
            runtime.playerControllerSourceUrl = runtime.activePlaybackSourceUrl
        }
        compose.waitForIdle()
    }

    private fun startRuntime(
        settings: PlayerSettingsUiState = PlayerSettingsUiState(skipIntroEnabled = false),
    ): PlayerScreenRuntime {
        WatchProgressStorage.initialize(RuntimeEnvironment.getApplication())
        WatchProgressRepository.clearLocalState()
        val runtime = runtime().apply { playerSettingsUiState = settings }
        compose.setContent {
            if (playerVisible.value) {
                runtime.resetIdentityStateIfNeeded()
                runtime.BindPlayerRuntimeEffects()
            }
        }
        compose.waitForIdle()
        return runtime
    }

    private fun runtime() = PlayerScreenRuntime(
        PlayerScreenArgs(
            profileId = 1,
            title = "Title",
            sourceUrl = "https://example.com/video.m3u8",
            sourceAudioUrl = null,
            sourceHeaders = emptyMap(),
            sourceResponseHeaders = emptyMap(),
            streamType = null,
            providerName = "Test",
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
            videoId = "quality-test",
            parentMetaId = "quality-test",
            parentMetaType = "movie",
            providerAddonId = "test",
            torrentInfoHash = null,
            torrentFileIdx = null,
            torrentFilename = null,
            torrentTrackers = emptyList(),
            initialPositionMs = 0L,
            initialProgressFraction = null,
        ),
    ).apply {
        scope = this@PlayerQualitySwitchTest.scope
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

    private class RecordingController : PlayerEngineController {
        val seeks = mutableListOf<Long>()
        private var selectedAudio = 0
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) { seeks += positionMs }
        override fun seekBy(offsetMs: Long) = Unit
        override fun retry() = Unit
        override fun setPlaybackSpeed(speed: Float) = Unit
        override fun getAudioTracks() = listOf("Alpha", "Beta").mapIndexed { index, label ->
            AudioTrack(index = index, id = "$index", label = label, language = null, isSelected = index == selectedAudio)
        }
        override fun getSubtitleTracks(): List<SubtitleTrack> = emptyList()
        override fun applyAudioLanguagePreferences(languages: List<String>) = Unit
        override fun selectAudioTrack(index: Int) { selectedAudio = index }
        override fun selectSubtitleTrack(index: Int) = Unit
        override fun setSubtitleUri(url: String) = Unit
        override fun clearExternalSubtitle() = Unit
        override fun clearExternalSubtitleAndSelect(trackIndex: Int) = Unit
    }
}
