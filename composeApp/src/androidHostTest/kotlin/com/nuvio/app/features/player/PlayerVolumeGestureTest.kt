package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlayerVolumeGestureTest {
    @get:Rule
    val compose = createComposeRule()

    private var system = 0.5f
    private var software = 1f
    private var brightness = 0.5f
    private val volumeTouches = mutableListOf<Boolean>()

    private val gestures = object : PlayerGestureController {
        override fun currentBrightness() = brightness
        override fun setBrightness(level: Float) = level.coerceIn(0f, 1f).also { brightness = it }
        override fun currentVolume() = PlayerAudioLevel(system, system <= 0.001f)
        override fun setVolume(level: Float): PlayerAudioLevel {
            system = level.coerceIn(0f, 1f)
            return currentVolume()
        }
        override fun setVolumeGestureActive(active: Boolean) {
            volumeTouches += active
        }
    }
    private val engine = object : PlayerEngineController {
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
        override fun currentPlayerVolume() = PlayerAudioLevel(software, false)
        override fun setPlayerVolume(level: Float): PlayerAudioLevel {
            software = level
            return currentPlayerVolume()
        }
    }
    private val runtime = PlayerScreenRuntime(testPlayerScreenArgs()).apply {
        gestureController = gestures
        playerController = engine
    }

    private fun setContent() = compose.setContent {
        runtime.scope = rememberCoroutineScope()
        val noop = rememberUpdatedState<() -> Unit>({})
        Box(
            Modifier.size(400.dp, 400.dp).testTag("surface").playerSurfaceDragGestures(
                gestureController = gestures,
                playerController = engine,
                layoutSize = IntSize(400, 400),
                playbackGesturesEnabled = true,
                sideGestureSystemEdgeExclusionPx = 0f,
                playerControlsLockedState = rememberUpdatedState(false),
                touchGesturesEnabledState = rememberUpdatedState(true),
                swipeToSeekEnabledState = rememberUpdatedState(true),
                isHoldToSpeedGestureActiveState = rememberUpdatedState(false),
                currentPositionMsState = rememberUpdatedState(0L),
                currentDurationMsState = rememberUpdatedState(60_000L),
                deactivateHoldToSpeedState = noop,
                showHorizontalSeekPreviewState = rememberUpdatedState { _: Long, _: Long -> },
                showBrightnessFeedbackState = rememberUpdatedState(runtime::showBrightnessFeedback),
                showVolumeFeedbackState = rememberUpdatedState(runtime::showVolumeFeedback),
                onLevelGestureActiveState = rememberUpdatedState(runtime::onLevelGestureActiveChanged),
                clearLiveGestureFeedbackState = noop,
                revealLockedOverlayState = noop,
                commitHorizontalSeekState = rememberUpdatedState { _: Long -> },
            ),
        )
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) = compose.onNodeWithTag("surface").performTouchInput(block)

    /** Moves the finger in small steps, as a real swipe does. Negative is up. */
    private fun TouchInjectionScope.drag(fraction: Float) = repeat(20) { moveBy(Offset(0f, height * fraction / 20f)) }

    @Test
    fun oneSwipeStopsAtFullVolumeAndTheNextOneBoosts() {
        setContent()
        touch { down(Offset(width * 0.9f, height * 0.95f)); drag(-0.9f); up() }
        compose.runOnIdle {
            assertEquals(1f, system)
            assertEquals(1f, software)
        }
        touch { down(Offset(width * 0.9f, height * 0.95f)); drag(-0.6f); up() }
        compose.runOnIdle {
            assertEquals(1f, system)
            assertTrue(software > 1.3f, "boost was $software")
        }
        assertEquals(listOf(true, false, true, false), volumeTouches)
    }

    @Test
    fun turningBackAtFullVolumeLowersItAtOnce() {
        setContent()
        touch { down(Offset(width * 0.9f, height * 0.95f)); drag(-0.9f); drag(0.1f); up() }
        compose.runOnIdle { assertTrue(system in 0.85f..0.92f, "volume was $system") }
    }

    @Test
    fun turningBackAtEitherEndOfTheBrightnessReactsAtOnce() {
        brightness = 0.9f
        setContent()
        touch { down(Offset(width * 0.1f, height * 0.95f)); drag(-0.6f); drag(0.1f); up() }
        compose.runOnIdle { assertTrue(brightness in 0.85f..0.92f, "brightness was $brightness") }
        brightness = 0.5f
        touch { down(Offset(width * 0.1f, height * 0.05f)); drag(0.9f) }
        compose.runOnIdle { assertEquals(0f, brightness) }
        touch { drag(-0.1f); up() }
        compose.runOnIdle { assertTrue(brightness in 0.08f..0.15f, "brightness was $brightness") }
    }

    @Test
    fun theVolumeButtonsEndTheBoost() {
        system = 1f
        setContent()
        touch { down(Offset(width * 0.9f, height * 0.95f)); drag(-0.6f); up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertTrue(software > 1.3f) }
        system = 0.9375f
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertEquals(1f, software) }
    }

    @Test
    fun theBarStaysWhileTheFingerDoes() {
        setContent()
        compose.mainClock.autoAdvance = false
        listOf(0.9f, 0.1f).forEach { side ->
            touch { down(Offset(width * side, height * 0.8f)); drag(-0.4f) }
            compose.mainClock.advanceTimeBy(5_000)
            assertNotNull(runtime.gestureFeedback)
            touch { up() }
            compose.mainClock.advanceTimeBy(500)
            assertNotNull(runtime.gestureFeedback)
            compose.mainClock.advanceTimeBy(1_000)
            assertNull(runtime.gestureFeedback)
        }
    }

    private fun testPlayerScreenArgs() = PlayerScreenArgs(
        profileId = 1,
        title = "Title",
        sourceUrl = "https://example.com/video.mp4",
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
        initialPositionMs = 0L,
        initialProgressFraction = null,
    )
}
