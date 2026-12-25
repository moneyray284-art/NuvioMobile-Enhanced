package com.nuvio.app.features.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeApi
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsUiState
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedUiState
import com.nuvio.app.features.watched.watchedItemKeys
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import com.nuvio.app.features.watchprogress.WatchProgressUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
@OptIn(InternalComposeApi::class, InternalComposeTracingApi::class)
class PlayerPanelRecompositionTest {
    @get:Rule
    val compose = createComposeRule()

    private val scope = CoroutineScope(StandardTestDispatcher())
    private val initialEpisodes = listOf(
        MetaVideo(id = "recomp-test:1:1", title = "Episode 1", season = 1, episode = 1),
        MetaVideo(id = "recomp-test:1:2", title = "Episode 2", season = 1, episode = 2),
    )

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("nuvio_player_settings", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("nuvio_watch_progress", Context.MODE_PRIVATE).edit().clear().commit()
        PlayerSettingsStorage.initialize(context)
        PlayerSettingsRepository.clearLocalState()
        PlayerSettingsRepository.ensureLoaded()
        WatchProgressStorage.initialize(context)
        WatchProgressRepository.clearLocalState()
        SubtitleDevicePreferencesStorage.initialize(context)
    }

    @After
    fun tearDown() {
        scope.cancel()
        PlayerSettingsRepository.clearLocalState()
        WatchProgressRepository.clearLocalState()
    }

    @Test
    fun filmReportsLeaveThePlayerAndTheOpenPanelAlone() {
        val runtime = createRuntime()
        showPlayer(runtime)

        val panels = listOf<Pair<String, PlayerScreenRuntime.(Boolean) -> Unit>>(
            "none" to { },
            "sources" to { showSourcesPanel = it },
            "episodes" to { showEpisodesPanel = it },
            "subtitles" to { showSubtitleModal = it },
            "audio" to { showAudioModal = it },
            "cast" to { showCastPanel = it },
        )
        panels.forEach { (name, show) ->
            val opened = functionsRunning {
                compose.runOnIdle { runtime.show(true) }
                compose.mainClock.advanceTimeBy(1_000)
                compose.waitForIdle()
            }
            assertEquals(name != "none", opened.isNotEmpty(), "Opened $name: $opened")

            val ran = functionsRunning { repeat(8) { report(runtime) } }
            assertEquals(emptySet(), ran, "Drawn again by film reports, open panel: $name")

            compose.runOnIdle { runtime.show(false) }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }

        // A real change still reaches the player.
        val ran = functionsRunning {
            compose.runOnIdle { runtime.updatePlaybackSnapshot(runtime.playbackSnapshot.copy(isPlaying = false)) }
            compose.waitForIdle()
        }
        assertTrue("RenderPlayerControls" in ran, "Pausing has to reach the buttons: $ran")
    }

    @Test
    fun playbackInfoFollowsTheFilmWhileItIsOpen() {
        val runtime = createRuntime()
        showPlayer(runtime)
        compose.runOnIdle { runtime.showStreamInfoModal = true }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("HEVC", substring = true, ignoreCase = true).assertExists()

        compose.runOnIdle {
            runtime.updatePlaybackSnapshot(
                runtime.playbackSnapshot.copy(mediaInfoJson = """{"videoCodec":"av1","videoBitrate":15000}"""),
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText("AV1", substring = true, ignoreCase = true).assertExists()
    }

    @Test
    fun sideStageDockTracksCurrentChapterAndHandlesBeforeFirstChapter() {
        PlayerSettingsRepository.setToolbarLayout(
            PlayerToolbarLayout(
                PlayerToolbarButton.entries.map {
                    PlayerToolbarEntry(
                        it,
                        if (it == PlayerToolbarButton.SOURCES) {
                            PlayerToolbarPlacement.BAR
                        } else {
                            PlayerToolbarPlacement.OVERFLOW
                        },
                    )
                },
            ),
        )
        val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
        val runtime = createRuntime().apply {
            showSourcesPanel = true
            chapters = listOf(
                PlayerChapter(startMs = 30_000L, title = "Opening"),
                PlayerChapter(startMs = 90_000L, title = "Act 1"),
                PlayerChapter(startMs = 180_000L, title = "Act 2"),
            )
            playbackSnapshot = playbackSnapshot.copy(positionMs = 10_000L)
        }

        compose.setContent {
            runtime.hapticFeedback = LocalHapticFeedback.current
            NuvioTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    val menus = remember { StageMenuSlot() }
                    CompositionLocalProvider(
                        LocalPlayerSideStage provides stage,
                        LocalStageMenuSlot provides menus,
                    ) {
                        StageMenuPanel(menus)
                        runtime.RenderSideStageInfo(
                            layout = stage,
                            isEpisode = true,
                            feedback = null,
                            metrics = runtime.metrics,
                            screenHeight = 390.dp,
                            creditsShown = false,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("More controls").performClick()
        compose.waitForIdle()

        // Before the first chapter starts, displayedPositionMs is -1 so only the count is shown.
        compose.onNodeWithText("3").assertExists()
        compose.onNodeWithText("1 / 3").assertDoesNotExist()

        // Moving into chapter 2 updates the subtitle and keeps it across 250ms ticks.
        compose.runOnIdle {
            runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 100_000L)
        }
        compose.waitForIdle()
        compose.onNodeWithText("2 / 3").assertExists()

        compose.runOnIdle {
            runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 100_250L)
        }
        compose.waitForIdle()
        compose.onNodeWithText("2 / 3").assertExists()

        // Crossing into chapter 3 updates the subtitle again.
        compose.runOnIdle {
            runtime.playbackSnapshot = runtime.playbackSnapshot.copy(positionMs = 185_000L)
        }
        compose.waitForIdle()
        compose.onNodeWithText("3 / 3").assertExists()
    }

    @Test
    fun watchedProgressAndDetailsUpdatesReachPanelsAndNextEpisodeInfo() {
        val runtime = createRuntime()

        compose.setContent {
            runtime.hapticFeedback = LocalHapticFeedback.current
            runtime.BindPlayerRuntimeEffects()
            NuvioTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    runtime.RenderPlayerRuntimeUi(
                        partyPanelWidth = 420.dp,
                        partyPanelInset = 0.dp,
                        dockPartyPanel = false,
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        // Open the Episodes panel after BindPlayerRuntimeEffects finishes its initial source reset.
        compose.runOnIdle {
            runtime.initialLoadCompleted = true
            runtime.updatePlaybackSnapshot(
                PlayerPlaybackSnapshot(
                    isLoading = false,
                    isPlaying = true,
                    positionMs = 10_000L,
                    durationMs = 1_200_000L,
                ),
            )
            runtime.showEpisodesPanel = true
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        compose.runOnIdle {
            assertEquals(2, runtime.nextEpisodeInfo?.episode)
            assertEquals("Episode 2", runtime.nextEpisodeInfo?.title)
            assertFalse(runtime.nextEpisodeInfo?.isWatched == true)
        }
        compose.onNodeWithText("Episode 2").assertExists()
        compose.onNodeWithContentDescription("Watched").assertDoesNotExist()

        // 1. Watch progress update reaches the Episodes panel (partial progress) and nextEpisodeInfo (completed).
        compose.onNodeWithText("Episode 2").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithText("45%").assertDoesNotExist()

        compose.runOnIdle {
            runtime.watchProgressUiState = WatchProgressUiState(
                entries = listOf(
                    WatchProgressEntry(
                        contentType = "series",
                        parentMetaId = "recomp-test",
                        parentMetaType = "series",
                        videoId = "recomp-test:1:2",
                        title = "Series",
                        seasonNumber = 1,
                        episodeNumber = 2,
                        episodeTitle = "Episode 2",
                        lastPositionMs = 450_000L,
                        durationMs = 1_000_000L,
                        lastUpdatedEpochMs = 1_000L,
                    ),
                ),
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText("45%").assertExists()
        compose.runOnIdle { assertFalse(runtime.nextEpisodeInfo?.isWatched == true) }

        compose.runOnIdle {
            runtime.watchProgressUiState = WatchProgressUiState(
                entries = listOf(
                    WatchProgressEntry(
                        contentType = "series",
                        parentMetaId = "recomp-test",
                        parentMetaType = "series",
                        videoId = "recomp-test:1:2",
                        title = "Series",
                        seasonNumber = 1,
                        episodeNumber = 2,
                        episodeTitle = "Episode 2",
                        lastPositionMs = 950_000L,
                        durationMs = 1_000_000L,
                        lastUpdatedEpochMs = 2_000L,
                        isCompleted = true,
                    ),
                ),
            )
        }
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(runtime.nextEpisodeInfo?.isWatched == true) }
        compose.onNodeWithContentDescription("Watched").assertExists()

        // Reset progress before verifying watchedUiState independently.
        compose.runOnIdle { runtime.watchProgressUiState = WatchProgressUiState() }
        compose.waitForIdle()
        compose.runOnIdle { assertFalse(runtime.nextEpisodeInfo?.isWatched == true) }
        compose.onNodeWithContentDescription("Watched").assertDoesNotExist()

        // 2. Watched update reaches both the Episodes panel and nextEpisodeInfo without a playback snapshot.
        compose.runOnIdle {
            runtime.watchedUiState = WatchedUiState(
                watchedKeys = watchedItemKeys(type = "series", id = "recomp-test", season = 1, episode = 2),
            )
        }
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(runtime.nextEpisodeInfo?.isWatched == true) }
        compose.onNodeWithContentDescription("Watched").assertExists()

        // 3. Details update reaches the Episodes panel, nextEpisodeInfo, and the Cast panel.
        val updatedEpisodes = listOf(
            MetaVideo(id = "recomp-test:1:1", title = "Episode 1", season = 1, episode = 1),
            MetaVideo(id = "recomp-test:1:2", title = "Episode 2 Revised", season = 1, episode = 2),
            MetaVideo(id = "recomp-test:1:3", title = "Episode 3", season = 1, episode = 3),
        )
        compose.runOnIdle {
            runtime.metaUiState = MetaDetailsUiState(
                meta = MetaDetails(
                    id = "recomp-test",
                    type = "series",
                    name = "Series",
                    videos = updatedEpisodes,
                    cast = listOf(MetaPerson("Elena Vance", "Captain")),
                ),
            )
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals("Episode 2 Revised", runtime.nextEpisodeInfo?.title)
        }
        compose.onNodeWithText("Episode 2 Revised").assertExists()
        compose.onNodeWithText("Episode 3").assertExists()

        // Open the Cast panel and verify subsequent metaUiState changes also reach it directly.
        compose.runOnIdle {
            runtime.showEpisodesPanel = false
            runtime.showCastPanel = true
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("Elena Vance").assertExists()

        compose.runOnIdle {
            val current = checkNotNull(runtime.metaUiState.meta)
            runtime.metaUiState = MetaDetailsUiState(
                meta = current.copy(cast = listOf(MetaPerson("Marcus Hale", "Navigator"))),
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText("Marcus Hale").assertExists()
    }

    private fun createRuntime(): PlayerScreenRuntime = PlayerScreenRuntime(
        PlayerScreenArgs(
            profileId = ProfileRepository.activeProfileId,
            title = "Series",
            sourceUrl = "https://example.com/episode-1.mp4",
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
            modifier = Modifier.fillMaxSize(),
            logo = null,
            poster = null,
            background = null,
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Episode 1",
            episodeThumbnail = null,
            contentType = "series",
            videoId = "recomp-test:1:1",
            parentMetaId = "recomp-test",
            parentMetaType = "series",
            providerAddonId = "test",
            // Keep playerSurfaceSourceUrl null so the host test exercises the Compose player UI without ExoPlayer.
            torrentInfoHash = "0123456789abcdef0123456789abcdef01234567",
            torrentFileIdx = 0,
            torrentFilename = "episode-1.mkv",
            torrentTrackers = emptyList(),
            initialPositionMs = 0L,
            initialProgressFraction = null,
        ),
    ).apply {
        scope = this@PlayerPanelRecompositionTest.scope
        metrics = PlayerLayoutMetrics.fromWidth(844.dp)
        playerSettingsUiState = PlayerSettingsUiState(
            playerLayoutMode = PlayerLayoutMode.CINEMA,
            playerControlGlassEnabled = false,
            skipIntroEnabled = false,
            streamAutoPlayNextEpisodeEnabled = false,
            streamReuseLastLinkEnabled = false,
            seekPreviewEnabled = false,
            showLoadingOverlay = false,
        )
        metaUiState = MetaDetailsUiState(
            meta = MetaDetails(
                id = "recomp-test",
                type = "series",
                name = "Series",
                videos = initialEpisodes,
            ),
        )
        playerMetaRequestKey = playbackMetadataRequestKey(parentMetaType, parentMetaId, activeVideoId)
        playerMeta = metaUiState.meta
        playerMetaVideos = initialEpisodes
        initialLoadCompleted = true
        controlsVisible = false
        updatePlaybackSnapshot(
            PlayerPlaybackSnapshot(
                isLoading = false,
                isPlaying = true,
                positionMs = 10_000L,
                durationMs = 1_200_000L,
                videoWidth = 1920,
                videoHeight = 1080,
                mediaInfoJson = """{"videoCodec":"hevc","videoBitrate":8000}""",
            ),
        )
    }

    private fun showPlayer(runtime: PlayerScreenRuntime) {
        compose.setContent {
            runtime.hapticFeedback = LocalHapticFeedback.current
            NuvioTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    runtime.RenderPlayerRuntimeUi(
                        partyPanelWidth = 420.dp,
                        partyPanelInset = 0.dp,
                        dockPartyPanel = false,
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    /** What the engine reports four times a second: the film moved on, and its bitrate changed. */
    private fun report(runtime: PlayerScreenRuntime) {
        compose.runOnIdle {
            val last = runtime.playbackSnapshot
            val positionMs = last.positionMs + 250L
            runtime.updatePlaybackSnapshot(
                last.copy(
                    positionMs = positionMs,
                    bufferedPositionMs = positionMs + 30_000L,
                    discFeaturePositionMs = positionMs,
                    mediaInfoJson = """{"videoCodec":"hevc","videoBitrate":$positionMs}""",
                ),
            )
        }
        compose.waitForIdle()
    }

    /** The player's functions that ran during [block]. One that was skipped is not among them. */
    private fun functionsRunning(block: () -> Unit): Set<String> {
        val ran = mutableSetOf<String>()
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                val name = info.substringBefore(" (")
                if (name.startsWith(PlayerPackage)) ran += name.removePrefix(PlayerPackage).substringBefore('.')
            }

            override fun traceEventEnd() = Unit
            override fun isTraceInProgress() = true
        })
        try {
            block()
        } finally {
            Composer.setTracer(null)
        }
        return ran
    }
}

private const val PlayerPackage = "com.nuvio.app.features.player."
