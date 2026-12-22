package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamProxyHeaders
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Moving between the streams of a live event, with a simulated player and connection. */
@OptIn(ExperimentalCoroutinesApi::class)
class AutoSourceRuntimeTest {
    @AfterTest
    fun tearDown() = WatchProgressRepository.clearLocalState()

    @Test
    fun aSlowConnectionMovesToALighterStreamAndBack() = runTest {
        val event = LiveEvent(this) { seconds -> if (seconds in 40..<120) 1_500_000L else 20_000_000L }

        event.watch(seconds = 400)

        assertEquals("light", event.opened.first())
        assertEquals("best", event.opened.last())
        assertTrue(event.opened.size <= 3, "${event.opened}")
        assertEquals(event.opened.map { it == "light" }, event.announced)
    }

    @Test
    fun aGoodConnectionStaysOnTheStreamTheUserOpened() = runTest {
        val event = LiveEvent(this) { 20_000_000L }

        event.watch(seconds = 300)

        assertEquals(emptyList(), event.opened)
    }

    @Test
    fun aStreamOpenedInItsPlaceStartsLiveWithItsOwnHeaders() = runTest {
        val event = LiveEvent(this) { 1_500_000L }
        event.runtime.activeInitialPositionMs = 900_000L

        event.watch(seconds = 60)

        assertEquals("https://example.com/light", event.runtime.activeSourceUrl)
        assertEquals("light", event.runtime.activeStreamTitle)
        assertEquals(mapOf("Referer" to "https://light.example.com/"), event.runtime.activeSourceHeaders)
        assertEquals(0L, event.runtime.activeInitialPositionMs)
    }

    @Test
    fun aLighterStreamThatDoesNotPlayIsLeftAndNotTriedAgain() = runTest {
        val event = LiveEvent(this, broken = setOf("light")) { seconds -> if (seconds < 40) 20_000_000L else 1_500_000L }

        event.watch(seconds = 200)

        assertEquals(1, event.opened.count { it == "light" })
        assertEquals("medium", event.opened.last())
        assertEquals(null, event.runtime.errorMessage)
    }

    @Test
    fun openingTheLeftStreamAgainStaysOnIt() = runTest {
        val event = LiveEvent(this) { seconds -> if (seconds < 40) 20_000_000L else 1_500_000L }
        event.watch(seconds = 90)
        assertEquals("light", event.opened.last())

        event.runtime.setActiveSource(event.stream("best"), "https://example.com/best")
        event.watch(seconds = 200)

        assertEquals("best", event.opened.last())
    }

    @Test
    fun aReplayIsLeftAlone() = runTest {
        val event = LiveEvent(this, replayMs = 7_200_000L) { 1_500_000L }

        event.watch(seconds = 200)

        assertEquals(emptyList(), event.opened)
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
    fun anErrorOfTheUsersOwnStreamIsShown() {
        assertFalse(testPlayerRuntime("sport", "https://example.com/a").tryUndoAutoSourceAfterError("failed"))
    }

    /** An event with three streams, and a player that loads the one that is open over [connection]. */
    private class LiveEvent(
        private val test: TestScope,
        private val broken: Set<String> = emptySet(),
        private val replayMs: Long? = null,
        private val connection: (seconds: Int) -> Long,
    ) {
        private val speeds = mapOf("best" to 5_400_000L, "medium" to 2_600_000L, "light" to 1_000_000L)
        val runtime = testPlayerRuntime("sport", "https://example.com/best", streamSubtitle = label("best"))
        val opened = mutableListOf<String>()
        val announced = mutableListOf<Boolean>()
        private var url = ""
        private var openUntilMs = 0L
        private var startMs = 0L
        private var bufferedMs = 0.0
        private var positionMs = 0.0
        private var isStalled = false

        fun stream(name: String) = StreamItem(
            name = name,
            description = label(name),
            url = "https://example.com/$name",
            addonName = "Addon",
            addonId = "addon",
            behaviorHints = StreamBehaviorHints(
                proxyHeaders = StreamProxyHeaders(request = mapOf("Referer" to "https://$name.example.com/")),
            ),
        )

        private fun label(name: String) = "Channel · ~${speeds.getValue(name) / 100_000L / 10.0} Mbps"

        suspend fun watch(seconds: Int) {
            val switching = test.launch {
                while (true) {
                    runtime.adaptLiveSource(
                        timeSource = test.testTimeSource,
                        listStreams = { speeds.keys.map(::stream) },
                        announce = { announced += it },
                    )
                }
            }
            repeat(seconds * 4) {
                play()
                delay(250L)
            }
            switching.cancel()
        }

        private fun play() {
            val nowMs = test.testScheduler.currentTime
            if (runtime.activeSourceUrl != url) {
                if (url.isNotEmpty()) opened += runtime.activeSourceUrl.substringAfterLast('/')
                url = runtime.activeSourceUrl
                openUntilMs = nowMs + 1_000L
                startMs = nowMs - 12_000L
                bufferedMs = 1_000.0
                positionMs = 0.0
                isStalled = false
                runtime.initialLoadCompleted = false
                runtime.playbackSnapshot = PlayerPlaybackSnapshot()
            }
            if (nowMs < openUntilMs) return
            val name = url.substringAfterLast('/')
            if (name in broken) {
                if (!runtime.tryUndoAutoSourceAfterError("broken")) runtime.errorMessage = "broken"
                return
            }
            val publishedMs = if (replayMs != null) replayMs.toDouble() else ((nowMs - startMs) / 4_000L) * 4_000.0
            bufferedMs = maxOf(bufferedMs, minOf(bufferedMs + 250.0 * connection((nowMs / 1_000L).toInt()) / speeds.getValue(name), publishedMs))
            isStalled = bufferedMs - positionMs < if (isStalled) 1_000.0 else 250.0
            if (!isStalled) positionMs += 250.0
            runtime.initialLoadCompleted = true
            runtime.playbackSnapshot = PlayerPlaybackSnapshot(
                isLoading = isStalled,
                isOpening = false,
                isPlaying = !isStalled,
                durationMs = replayMs ?: bufferedMs.toLong(),
                positionMs = positionMs.toLong(),
                bufferedPositionMs = bufferedMs.toLong(),
            )
        }
    }
}
