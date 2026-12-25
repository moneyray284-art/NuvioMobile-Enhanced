package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaDetailsUiState
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** The moment one film gives way to another, frame by frame, with the player's effects running. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w640dp-h360dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerLoadingCoverTest {
    @get:Rule
    val compose = createComposeRule()
    private val playerVisible = mutableStateOf(true)
    private val episodes = (1..4).map {
        MetaVideo(
            id = "cover-test:1:$it", title = "Episode $it", season = 1, episode = it,
            streams = listOf(StreamItem(url = "https://example.com/episode-$it.mp4", addonName = "Test", addonId = "embedded")),
        )
    }
    private val meta = MetaDetails(id = "cover-test", type = "series", name = "Series", videos = episodes)
    private val playing = PlayerPlaybackSnapshot(
        isLoading = false, isOpening = false, isPlaying = true, positionMs = 600_000L, durationMs = 1_200_000L,
    )
    private val nearEnd = playing.copy(positionMs = 1_190_000L)
    private val otherSource = StreamItem(url = "https://example.com/other.mp4", addonName = "Test", addonId = "test")

    @After
    fun cleanup() {
        compose.runOnUiThread { playerVisible.value = false }
        compose.mainClock.advanceTimeBy(500)
        loadedMeta().value = MetaDetailsUiState()
        PlayerStreamsRepository.clearEpisodeStreams()
        WatchProgressRepository.clearLocalState()
    }

    @Test
    fun theNextEpisodeStartsBehindTheLoadingScreen() {
        val runtime = startPlaying()
        play(runtime, nearEnd)
        advanceUntil("the countdown") { runtime.nextEpisodeAutoPlayCountdown != null }
        assertTrue(frame(runtime).showsFilmAndPanel)
        advanceUntil("the loading screen") { runtime.showsLoadingScreen }

        val frames = framesUntil(runtime) { runtime.activeEpisodeNumber == 2 }
        assertCovered(frames)
        assertTrue(frames.size * FrameMs >= 330, "${frames.size}")
        assertEquals("https://example.com/episode-2.mp4", runtime.activeSourceUrl)
        assertEquals(1, runtime.consecutiveAutoPlayCount)

        // Nothing comes through until the new film plays. The panel returns once the ones of the old film have closed.
        val loading = List(50) { nextFrame(runtime) }
        assertTrue(loading.all { it.loadingScreen && it.film == 0 && it.starting }, "$loading")
        assertTrue(loading.take(24).all { it.panel == 0 }, "$loading")
        assertEquals(255, loading.last().panel, "$loading")
        play(runtime, playing.copy(positionMs = 0L))
        advance(500)
        assertTrue(frame(runtime).showsFilmAndPanel)
    }

    @Test
    fun aMomentOfBufferingDoesNotStopTheNextEpisodeAnyMore() {
        val runtime = startPlaying()
        play(runtime, nearEnd)
        advanceUntil("the loading screen") { runtime.showsLoadingScreen }
        play(runtime, nearEnd.copy(isLoading = true))
        assertCovered(framesUntil(runtime) { runtime.activeEpisodeNumber == 2 })
    }

    @Test
    fun dismissingTheNextEpisodeInTheLastMomentBringsTheFilmBack() {
        val runtime = startPlaying()
        play(runtime, nearEnd)
        advanceUntil("the loading screen") { runtime.showsLoadingScreen }
        advance(100)
        compose.runOnUiThread { runtime.dismissNextEpisode() }
        advance(1_000)
        assertTrue(frame(runtime).showsFilmAndPanel)
        assertEquals(1, runtime.activeEpisodeNumber)
        assertFalse(runtime.loadingScreenCovers)
    }

    @Test
    fun aPickInThePanelStartsBehindTheLoadingScreen() {
        val runtime = startPlaying()
        compose.runOnUiThread { runtime.switchToSource(otherSource, picked = true) }
        advanceUntil("the loading screen") { runtime.showsLoadingScreen }
        assertCovered(framesUntil(runtime) { runtime.activeSourceUrl == otherSource.url })
        assertEquals(1, runtime.activeEpisodeNumber)

        play(runtime, playing)
        compose.runOnUiThread { runtime.switchToEpisodeStream(episodes[3].streams.single(), episodes[3], picked = true) }
        advanceUntil("the loading screen") { runtime.showsLoadingScreen }
        assertCovered(framesUntil(runtime) { runtime.activeEpisodeNumber == 4 })
    }

    @Test
    fun theLastPickWins() {
        val runtime = startPlaying()
        compose.runOnUiThread { runtime.switchToSource(otherSource, picked = true) }
        advance(200)
        compose.runOnUiThread { runtime.switchToEpisodeStream(episodes[2].streams.single(), episodes[2], picked = true) }
        assertCovered(framesUntil(runtime) { runtime.activeEpisodeNumber == 3 })
        advance(1_000)
        assertEquals("https://example.com/episode-3.mp4", runtime.activeSourceUrl)
        assertFalse(runtime.loadingScreenCovers)
    }

    @Test
    fun aPickGoesBeforeTheNextEpisode() {
        val runtime = startPlaying()
        play(runtime, nearEnd)
        advanceUntil("the loading screen") { runtime.showsLoadingScreen }
        advance(200)
        compose.runOnUiThread { runtime.switchToSource(otherSource, picked = true) }
        assertCovered(framesUntil(runtime) { runtime.activeSourceUrl == otherSource.url })
        advance(1_000)
        assertEquals(1, runtime.activeEpisodeNumber)
        assertFalse(runtime.loadingScreenCovers)
    }

    @Test
    fun theSameSourceAndTheSameEpisodeShowNoLoadingScreen() {
        val runtime = startPlaying()
        compose.runOnUiThread {
            runtime.switchToSource(episodes[0].streams.single(), picked = true)
            runtime.switchToEpisodeStream(episodes[0].streams.single(), episodes[0], picked = true)
        }
        repeat(40) { assertTrue(nextFrame(runtime).showsFilmAndPanel) }
    }

    @Test
    fun withoutTheLoadingScreenAndBeforeTheFilmPlaysNothingWaits() {
        val runtime = startPlaying(showLoadingOverlay = false)
        compose.runOnUiThread {
            runtime.switchToSource(otherSource, picked = true)
            assertEquals(otherSource.url, runtime.activeSourceUrl)
        }
        advance(500)
        compose.runOnUiThread { runtime.playerSettingsUiState = runtime.playerSettingsUiState.copy(showLoadingOverlay = true) }
        assertFalse(runtime.initialLoadCompleted)
        compose.runOnUiThread {
            runtime.switchToEpisodeStream(episodes[2].streams.single(), episodes[2], picked = true)
            assertEquals(3, runtime.activeEpisodeNumber)
        }
    }

    private data class Frame(val loadingScreen: Boolean, val film: Int, val panel: Int, val starting: Boolean) {
        val showsFilmAndPanel: Boolean get() = !loadingScreen && film == 255 && panel == 255 && !starting
    }

    /** Film and panel fade while the old film is still there, and are gone in the frame the new one takes its place. */
    private fun assertCovered(frames: List<Frame>) {
        assertTrue(frames.all { it.loadingScreen && it.starting }, "$frames")
        frames.zipWithNext { before, after -> assertTrue(after.film <= before.film && after.panel <= before.panel, "$frames") }
        assertEquals(0, frames.last().film, "$frames")
        assertEquals(0, frames.last().panel, "$frames")
    }

    private fun frame(runtime: PlayerScreenRuntime): Frame {
        val screen = compose.onRoot().captureToImage().toPixelMap()
        fun brightest(x: Int, y: Int) = screen[x, y].let { (maxOf(it.red, it.green, it.blue) * 255).toInt() }
        return Frame(
            loadingScreen = runtime.showsLoadingScreen,
            film = brightest(8, screen.height - 8),
            panel = brightest(screen.width - 8, screen.height - 8),
            starting = compose.onAllNodesWithText("Starting stream…").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private fun nextFrame(runtime: PlayerScreenRuntime): Frame {
        compose.mainClock.advanceTimeByFrame()
        return frame(runtime)
    }

    private fun framesUntil(runtime: PlayerScreenRuntime, done: () -> Boolean): List<Frame> = buildList {
        while (!done()) {
            check(size < 60) { "$this" }
            add(nextFrame(runtime))
        }
    }

    private fun advance(ms: Long) = compose.mainClock.advanceTimeBy(ms)

    /** Some of the work before the next episode runs in the background, which the test clock does not know about. */
    private fun advanceUntil(what: String, done: () -> Boolean) {
        val start = TimeSource.Monotonic.markNow()
        while (!done()) {
            check(start.elapsedNow() < 20.seconds) { "$what did not come" }
            compose.mainClock.advanceTimeByFrame()
        }
    }

    private fun play(runtime: PlayerScreenRuntime, snapshot: PlayerPlaybackSnapshot) {
        compose.runOnUiThread {
            runtime.updatePlaybackSnapshot(snapshot)
            if (!snapshot.isLoading) runtime.initialLoadCompleted = true
        }
        compose.mainClock.advanceTimeByFrame()
    }

    /** The film fills the screen, and a panel that belongs to no film lies above everything on the right. */
    private fun startPlaying(showLoadingOverlay: Boolean = true): PlayerScreenRuntime {
        val context = RuntimeEnvironment.getApplication()
        WatchProgressStorage.initialize(context)
        SubtitleDevicePreferencesStorage.initialize(context)
        PlayerSettingsStorage.initialize(context)
        WatchProgressRepository.clearLocalState()
        loadedMeta().value = MetaDetailsUiState(meta = meta)
        val runtime = runtime(showLoadingOverlay)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            runtime.scope = rememberCoroutineScope()
            if (playerVisible.value) {
                runtime.resetIdentityStateIfNeeded()
                runtime.BindPlayerRuntimeEffects()
                // Like the film's window, which hands over its engine as soon as it is there.
                key(runtime.activePlaybackKey) { LaunchedEffect(Unit) { runtime.playerController = SilentController() } }
                NuvioTheme {
                    Box(Modifier.fillMaxSize().background(if (runtime.activeSourceUrl == episodes[0].streams.single().url) Color.Red else Color.Green)) {
                        RenderPlaybackOverlays(
                            runtime = runtime,
                            currentGestureFeedback = null,
                            p2pInitialLoadingMessage = null,
                            p2pInitialLoadingProgress = null,
                            showP2pRebufferStats = false,
                            p2pRebufferMessage = null,
                            p2pRebufferProgress = null,
                            folded = false,
                        )
                        runtime.PanelsAboveLoadingScreen(Modifier.fillMaxSize()) {
                            Box(Modifier.align(Alignment.CenterEnd).width(40.dp).fillMaxHeight().background(Color.Blue))
                        }
                    }
                }
            }
        }
        advance(500)
        play(runtime, playing)
        advance(500)
        assertTrue(frame(runtime).showsFilmAndPanel, "${frame(runtime)}")
        return runtime
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadedMeta() = MetaDetailsRepository::class.java.getDeclaredField("_uiState")
        .apply { isAccessible = true }
        .get(MetaDetailsRepository) as MutableStateFlow<MetaDetailsUiState>

    private fun runtime(showLoadingOverlay: Boolean) = PlayerScreenRuntime(
        PlayerScreenArgs(
            profileId = ProfileRepository.activeProfileId,
            title = "Series",
            sourceUrl = episodes[0].streams.single().url!!,
            sourceAudioUrl = null,
            sourceHeaders = emptyMap(),
            sourceResponseHeaders = emptyMap(),
            streamType = null,
            providerName = "Test",
            streamTitle = "Episode 1",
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
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Episode 1",
            episodeThumbnail = null,
            contentType = "series",
            videoId = episodes[0].id,
            parentMetaId = meta.id,
            parentMetaType = "series",
            providerAddonId = "test",
            torrentInfoHash = null,
            torrentFileIdx = null,
            torrentFilename = null,
            torrentTrackers = emptyList(),
            initialPositionMs = 0L,
            initialProgressFraction = null,
        ),
    ).apply {
        playerSettingsUiState = PlayerSettingsUiState(
            showLoadingOverlay = showLoadingOverlay,
            showPlayerLoadingStatus = true,
            skipIntroEnabled = false,
            streamAutoPlayNextEpisodeEnabled = true,
            streamReuseLastLinkEnabled = false,
        )
        metaUiState = MetaDetailsUiState(meta = this@PlayerLoadingCoverTest.meta)
    }

    private class SilentController : PlayerEngineController {
        override fun play() = Unit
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
        const val FrameMs = 16
    }
}
