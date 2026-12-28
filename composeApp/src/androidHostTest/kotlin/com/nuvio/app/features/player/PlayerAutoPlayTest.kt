package com.nuvio.app.features.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsUiState
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.player.skip.NextEpisodeThresholdMode
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.ProfilePlayedTimeRepository
import com.nuvio.app.features.settings.clearProfileHighlights
import com.nuvio.app.features.settings.letTimePassForTheTimer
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
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertSame
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlayerAutoPlayTest {
    @get:Rule
    val compose = createComposeRule()
    private val dispatcher = StandardTestDispatcher()
    private val scope = CoroutineScope(dispatcher)
    private val playerVisible = mutableStateOf(true)
    private val episodes = (1..8).map {
        MetaVideo(id = "autoplay-test:1:$it", title = "Episode $it", season = 1, episode = it)
    }
    private val nearEnd = PlayerPlaybackSnapshot(
        isLoading = false, isPlaying = false, positionMs = 1_190_000L, durationMs = 1_200_000L,
    )

    @After
    fun cleanup() {
        playerVisible.value = false
        compose.waitForIdle()
        scope.cancel()
        WatchProgressRepository.clearLocalState()
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("nuvio_watch_progress", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun freshEpisodeSnapshotDoesNotStartAnotherAutoPlay() {
        val runtime = startRuntime()
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        compose.runOnIdle { assertTrue(runtime.nextEpisodeAutoPlaySearching) }
        switchEpisode(runtime, 2)
        compose.runOnIdle {
            runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = 0L))
        }
        compose.runOnIdle {
            assertEquals(2, runtime.activeEpisodeNumber)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun aSleepTimerForTheEndOfTheEpisodeKeepsTheNextOneFromStarting() {
        val runtime = startRuntime()
        compose.runOnIdle { runtime.setSleepTimer(PlayerSleepTimer.EndOfEpisode) }
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        compose.runOnIdle {
            assertTrue(runtime.showNextEpisodeCard)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    /** A folded screen hides the buttons behind an open panel, and what stands right above a button with them. */
    @Test
    fun whatAButtonOpensAboveItselfIsNoPanel() {
        val runtime = startRuntime()
        compose.runOnIdle {
            runtime.showSpeedPanel = true
            runtime.showSleepTimerPanel = true
            assertFalse(runtime.isPanelOpen)
            assertTrue(runtime.isAnyOverlayVisible)
            runtime.showSourcesPanel = true
            assertTrue(runtime.isPanelOpen)
        }
    }

    @Test
    fun loadingSnapshotsCannotStartAutoPlayForAnEpisodeThatHasNotPlayed() {
        val runtime = startRuntime()
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        compose.runOnIdle { assertTrue(runtime.nextEpisodeAutoPlaySearching) }
        for (episode in 2..4) {
            switchEpisode(runtime, episode)
            compose.runOnIdle {
                runtime.updatePlaybackSnapshot(nearEnd.copy(isLoading = true))
            }
            compose.runOnIdle {
                assertEquals(episode + 1, runtime.nextEpisodeInfo?.episode)
                assertFalse(runtime.nextEpisodeAutoPlaySearching)
            }
        }
    }

    @Test
    fun freshPositionCancelsAnAutomaticRequest() {
        val runtime = startRuntime()
        switchEpisode(runtime, 2)
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        val autoPlayJob = compose.runOnIdle {
            assertTrue(runtime.nextEpisodeAutoPlaySearching)
            runtime.nextEpisodeAutoPlayJob
        }
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = 0L)) }
        compose.runOnIdle {
            assertFalse(runtime.showNextEpisodeCard)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
            assertTrue(autoPlayJob?.isCancelled == true)
        }
    }

    @Test
    fun loadingEndedSnapshotCannotStartAutoPlay() {
        val runtime = startRuntime()
        switchEpisode(runtime, 2)
        compose.runOnIdle {
            runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(isEnded = true, isLoading = true))
        }
        compose.runOnIdle {
            assertEquals(3, runtime.nextEpisodeInfo?.episode)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun sameUrlAcrossEpisodesResetsThePreviousEndPosition() {
        val runtime = startRuntime()
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        for (episode in 2..4) {
            switchEpisode(runtime, episode, runtime.activeSourceUrl)
            compose.runOnIdle {
                assertEquals(0L, runtime.playbackSnapshot.positionMs)
                assertEquals(episode + 1, runtime.nextEpisodeInfo?.episode)
                assertFalse(runtime.nextEpisodeAutoPlaySearching)
            }
        }
    }

    @Test
    fun lateSnapshotsCannotAdvanceAcrossTheSeason() {
        val runtime = startRuntime()
        val previousKey = runtime.activePlaybackKey
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        switchEpisode(runtime, 2)
        for (episode in 3..7) {
            compose.runOnIdle {
                assertFalse(runtime.updatePlaybackSnapshot(nearEnd.copy(isEnded = true), previousKey))
                runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = episode * 1_000L))
            }
            compose.runOnIdle {
                assertEquals(2, runtime.activeEpisodeNumber)
                assertEquals(3, runtime.nextEpisodeInfo?.episode)
                assertFalse(runtime.nextEpisodeAutoPlaySearching)
                assertNull(runtime.nextEpisodeAutoPlayJob)
            }
        }
    }

    @Test
    fun lateSnapshotsDoNotCancelTheCurrentEpisodesAutoPlay() {
        val runtime = startRuntime()
        val previousKey = runtime.activePlaybackKey
        switchEpisode(runtime, 2)
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        val job = compose.runOnIdle { runtime.nextEpisodeAutoPlayJob }
        compose.runOnIdle {
            assertFalse(runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = 0L), previousKey))
        }
        compose.runOnIdle {
            assertTrue(runtime.nextEpisodeAutoPlaySearching)
            assertSame(job, runtime.nextEpisodeAutoPlayJob)
            assertTrue(job?.isActive == true)
        }
    }

    @Test
    fun manualNextEpisodeRequestSurvivesPositionUpdates() {
        val runtime = startRuntime()
        compose.runOnIdle { runtime.playNextEpisode() }
        val job = compose.runOnIdle { runtime.nextEpisodeAutoPlayJob }
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = 0L)) }
        compose.runOnIdle {
            assertTrue(runtime.nextEpisodeAutoPlaySearching)
            assertSame(job, runtime.nextEpisodeAutoPlayJob)
            assertTrue(job?.isActive == true)
        }
    }

    @Test
    fun endedAndThresholdUpdatesKeepASingleAutoPlayRequest() {
        val runtime = startRuntime()
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd) }
        val job = compose.runOnIdle { runtime.nextEpisodeAutoPlayJob }
        compose.runOnIdle { runtime.updatePlaybackSnapshot(nearEnd.copy(isEnded = true)) }
        compose.runOnIdle {
            assertTrue(runtime.nextEpisodeAutoPlaySearching)
            assertSame(job, runtime.nextEpisodeAutoPlayJob)
            assertTrue(job?.isActive == true)
        }
    }

    @Test
    fun autoPlayWaitsForTheInitialSeekToFinish() {
        val runtime = startRuntime()
        compose.runOnIdle {
            runtime.initialSeekApplied = false
            runtime.updatePlaybackSnapshot(nearEnd)
        }
        compose.runOnIdle {
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
            runtime.initialSeekApplied = true
        }
        compose.runOnIdle { assertTrue(runtime.nextEpisodeAutoPlaySearching) }
    }

    @Test
    fun shortErrorClipsDoNotStartAutoPlayWithMinutesThreshold() {
        val runtime = startRuntime(PlayerSettingsUiState(
            skipIntroEnabled = false,
            streamAutoPlayNextEpisodeEnabled = true,
            streamReuseLastLinkEnabled = false,
            nextEpisodeThresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
            nextEpisodeThresholdMinutesBeforeEnd = 2f,
        ))
        for (episode in 1..4) {
            if (episode > 1) switchEpisode(runtime, episode)
            compose.runOnIdle {
                runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(
                    isLoading = false, positionMs = 0L, durationMs = 90_000L,
                ))
            }
            compose.runOnIdle {
                assertEquals(episode + 1, runtime.nextEpisodeInfo?.episode)
                assertFalse(runtime.nextEpisodeAutoPlaySearching)
                assertFalse(runtime.showNextEpisodeCard)
            }
        }
    }

    @Test
    fun shortErrorClipsDoNotTrackProgressScrobbleSkipOrAutoPlay() {
        val runtime = startRuntime()
        for (durationMs in listOf(8_000L, 30_000L, 120_999L)) {
            for (isEnded in listOf(false, true)) {
                compose.runOnIdle {
                    runtime.skipIntervals = listOf(SkipInterval(0.0, 60.0, "recap", "test"))
                    runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(
                        isLoading = false,
                        isPlaying = !isEnded,
                        isEnded = isEnded,
                        positionMs = if (isEnded) durationMs else durationMs * 99 / 100,
                        durationMs = durationMs,
                    ))
                }
                compose.runOnIdle {
                    assertFalse(runtime.hasRequestedScrobbleStartForCurrentItem)
                    assertFalse(runtime.hasSentCompletionScrobbleForCurrentItem)
                    assertTrue(WatchProgressRepository.uiState.value.entries.isEmpty())
                    assertFalse(runtime.nextEpisodeAutoPlaySearching)
                    assertFalse(runtime.showNextEpisodeCard)
                    assertNull(runtime.activeSkipInterval)
                }
            }
        }
    }

    @Test
    fun errorClipDoesNotOverwriteExistingEpisodeProgressWhenEndingWithoutDuration() {
        val runtime = startRuntime()
        compose.runOnIdle {
            WatchProgressRepository.upsertPlaybackProgress(
                session = runtime.playbackSession,
                snapshot = nearEnd.copy(positionMs = 300_000L),
                syncRemote = false,
            )
            runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(
                isLoading = false, isPlaying = true, positionMs = 29_000L, durationMs = 30_000L,
            ))
        }
        compose.runOnIdle {
            runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(
                isLoading = false, isEnded = true, positionMs = 30_000L,
            ))
        }
        compose.runOnIdle {
            val progress = WatchProgressRepository.uiState.value.entries.single()
            assertEquals(300_000L, progress.lastPositionMs)
            assertEquals(1_200_000L, progress.durationMs)
            assertFalse(progress.isCompleted)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun theTimerCountsWhatPlayedBeforeAndAfterGoingBack() {
        clearProfileHighlights()
        val runtime = startRuntime()
        fun playTo(positionMs: Long, passedMs: Long) {
            letTimePassForTheTimer(passedMs)
            compose.runOnIdle {
                runtime.updatePlaybackSnapshot(
                    PlayerPlaybackSnapshot(
                        isLoading = false, isPlaying = true, positionMs = positionMs, durationMs = 1_200_000L,
                    ),
                )
            }
            compose.waitForIdle()
        }
        playTo(300_000L, passedMs = 0L)
        playTo(350_000L, passedMs = 50_000L)
        compose.runOnIdle { runtime.scheduleProgressSyncAfterSeek(100_000L) }
        playTo(100_000L, passedMs = 1_000L)
        compose.runOnIdle { runtime.flushWatchProgress() }
        playTo(130_000L, passedMs = 30_000L)
        compose.runOnIdle { runtime.flushWatchProgress() }
        val time = ProfilePlayedTimeRepository.times.value.values.single().values.single()
        assertEquals(80_000L, time.playedMs)
        clearProfileHighlights()
    }

    @Test
    fun anEndReportedMidWayStopsAtTheRealPosition() {
        val runtime = startRuntime()
        val playing = PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = 420_000L, durationMs = 1_200_000L,
        )
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playing) }
        compose.runOnIdle { assertTrue(runtime.hasRequestedScrobbleStartForCurrentItem) }
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playing.copy(isPlaying = false, isEnded = true)) }
        compose.runOnIdle {
            assertFalse(runtime.hasRequestedScrobbleStartForCurrentItem)
            assertFalse(runtime.hasSentCompletionScrobbleForCurrentItem)
            assertEquals(35f, runtime.currentPlaybackProgressPercent())
            val progress = WatchProgressRepository.uiState.value.entries.single()
            assertEquals(420_000L, progress.lastPositionMs)
            assertFalse(progress.isCompleted)
            assertFalse(runtime.showNextEpisodeCard)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun theRealEndCompletesThePlaybackAndStartsAutoPlay() {
        val runtime = startRuntime()
        val playing = PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = 420_000L, durationMs = 1_200_000L,
        )
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playing) }
        compose.runOnIdle {
            runtime.updatePlaybackSnapshot(playing.copy(positionMs = 1_199_000L))
            runtime.updatePlaybackSnapshot(playing.copy(isPlaying = false, isEnded = true, positionMs = 1_199_500L))
        }
        compose.runOnIdle {
            assertTrue(runtime.hasSentCompletionScrobbleForCurrentItem)
            assertTrue(WatchProgressRepository.uiState.value.entries.single().isCompleted)
            assertTrue(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun aSeekThatFindsNoDataDoesNotFinishThePlayback() {
        val runtime = startRuntime()
        val playing = PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = 240_000L, durationMs = 1_200_000L,
        )
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playing) }
        compose.runOnIdle {
            runtime.seekBy(360_000L)
            // With no frame to show at the target, mpv with keep-open moves to the end of the file.
            runtime.updatePlaybackSnapshot(playing.copy(isPlaying = false, isEnded = true, positionMs = 1_200_000L))
        }
        compose.runOnIdle {
            assertFalse(runtime.hasRequestedScrobbleStartForCurrentItem)
            assertFalse(runtime.hasSentCompletionScrobbleForCurrentItem)
            assertEquals(20f, runtime.currentPlaybackProgressPercent())
            val progress = WatchProgressRepository.uiState.value.entries.single()
            assertEquals(240_000L, progress.lastPositionMs)
            assertFalse(progress.isCompleted)
            assertFalse(runtime.showNextEpisodeCard)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun aSeekTargetIsSavedOnlyOnceItShows() {
        val runtime = startRuntime()
        val playing = PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = 240_000L, durationMs = 1_200_000L,
        )
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playing) }
        compose.runOnIdle {
            runtime.seekBy(900_000L)
            // Until data arrives, the engines report the target.
            runtime.updatePlaybackSnapshot(playing.copy(isLoading = true, isPlaying = false, positionMs = 1_140_000L))
            dispatcher.scheduler.advanceTimeBy(5_000L)
        }
        compose.runOnIdle {
            assertFalse(WatchProgressRepository.uiState.value.entries.any { it.isCompleted })
            // Leaving now keeps what played.
            runtime.flushWatchProgress()
            assertFalse(runtime.hasSentCompletionScrobbleForCurrentItem)
            assertEquals(20f, runtime.currentPlaybackProgressPercent())
            assertEquals(240_000L, WatchProgressRepository.uiState.value.entries.single().lastPositionMs)

            runtime.updatePlaybackSnapshot(playing.copy(positionMs = 1_140_100L))
            dispatcher.scheduler.advanceTimeBy(1_000L)
        }
        compose.runOnIdle {
            assertEquals(1_140_100L, runtime.reachedSnapshot.positionMs)
            assertTrue(WatchProgressRepository.uiState.value.entries.single().isCompleted)
        }
    }

    @Test
    fun aSeekToTheEndStillFinishesThePlayback() {
        val runtime = startRuntime()
        val playing = PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = 240_000L, durationMs = 1_200_000L,
        )
        compose.runOnIdle { runtime.updatePlaybackSnapshot(playing) }
        compose.runOnIdle {
            runtime.seekBy(1_200_000L)
            runtime.updatePlaybackSnapshot(playing.copy(isPlaying = false, isEnded = true, positionMs = 1_200_000L))
        }
        compose.runOnIdle {
            assertTrue(runtime.hasSentCompletionScrobbleForCurrentItem)
            assertTrue(WatchProgressRepository.uiState.value.entries.single().isCompleted)
        }
    }

    @Test
    fun anEndWithoutAnyPlaybackDoesNotFinishTheItem() {
        val runtime = startRuntime()
        compose.runOnIdle {
            runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(
                isLoading = false, isEnded = true, positionMs = 1_200_000L, durationMs = 1_200_000L,
            ))
        }
        compose.runOnIdle {
            assertFalse(runtime.hasSentCompletionScrobbleForCurrentItem)
            assertTrue(WatchProgressRepository.uiState.value.entries.isEmpty())
            assertFalse(runtime.showNextEpisodeCard)
            assertFalse(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun savedProgressInsideTheMinutesThresholdImmediatelyStartsAutoPlay() {
        val runtime = startRuntime(PlayerSettingsUiState(
            skipIntroEnabled = false,
            streamAutoPlayNextEpisodeEnabled = true,
            streamReuseLastLinkEnabled = false,
            nextEpisodeThresholdMode = NextEpisodeThresholdMode.MINUTES_BEFORE_END,
            nextEpisodeThresholdMinutesBeforeEnd = 2f,
        ))
        compose.runOnIdle {
            WatchProgressRepository.upsertPlaybackProgress(
                session = runtime.playbackSession.copy(videoId = episodes[1].id, episodeNumber = 2),
                snapshot = PlayerPlaybackSnapshot(isLoading = false, positionMs = 510_000L, durationMs = 600_000L),
                syncRemote = false,
            )
        }
        switchEpisode(runtime, 2)
        compose.runOnIdle {
            assertEquals(510_000L, runtime.activeInitialPositionMs)
            runtime.updatePlaybackSnapshot(PlayerPlaybackSnapshot(
                isLoading = false, positionMs = runtime.activeInitialPositionMs, durationMs = 600_000L,
            ))
        }
        compose.runOnIdle {
            assertEquals(3, runtime.nextEpisodeInfo?.episode)
            assertTrue(runtime.nextEpisodeAutoPlaySearching)
        }
    }

    @Test
    fun theSkipButtonGoesAtTheEndAndComesBackWithTheCredits() {
        val runtime = startRuntime()
        val inCredits = nearEnd.copy(positionMs = nearEnd.durationMs - 5_000L)
        compose.runOnIdle {
            // Open-ended, like the outro of a provider that only knows where it starts.
            runtime.skipIntervals = listOf(SkipInterval(nearEnd.durationMs / 1000.0 - 60.0, Double.MAX_VALUE, "outro", "test"))
            runtime.updatePlaybackSnapshot(inCredits)
        }
        compose.runOnIdle {
            assertNotNull(runtime.activeSkipInterval)
            runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = nearEnd.durationMs, isPlaying = false, isEnded = true))
        }
        compose.runOnIdle {
            assertNull(runtime.activeSkipInterval)
            runtime.updatePlaybackSnapshot(inCredits)
        }
        compose.runOnIdle { assertNotNull(runtime.activeSkipInterval) }
    }

    @Test
    fun theEndShowsTheControlsOnceAndLeavesThemAloneAfterThat() {
        val runtime = startRuntime()
        compose.runOnIdle {
            val key = runtime.activePlaybackKey
            runtime.shouldPlay = true
            runtime.controlsVisible = false
            runtime.onEndReported(isEnded = true, playbackKey = key)
            assertTrue(runtime.controlsVisible)
            assertFalse(runtime.shouldPlay)

            runtime.controlsVisible = false
            repeat(4) { runtime.onEndReported(isEnded = true, playbackKey = key) }
            assertFalse(runtime.controlsVisible)

            runtime.onEndReported(isEnded = false, playbackKey = key)
            runtime.onEndReported(isEnded = true, playbackKey = key)
            assertTrue(runtime.controlsVisible)
        }
    }

    @Test
    fun thePausedScreenDoesNotShowAfterTheEnd() {
        val runtime = startRuntime(PlayerSettingsUiState(
            pauseOverlayEnabled = true,
            skipIntroEnabled = false,
            streamAutoPlayNextEpisodeEnabled = false,
        ))
        compose.runOnIdle {
            runtime.controlsVisible = false
            runtime.updatePlaybackSnapshot(nearEnd)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(6_000)
        compose.runOnIdle {
            assertTrue(runtime.pausedOverlayVisible)
            runtime.updatePlaybackSnapshot(nearEnd.copy(positionMs = nearEnd.durationMs, isEnded = true))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(6_000)
        compose.runOnIdle { assertFalse(runtime.pausedOverlayVisible) }
    }

    @Test
    fun theControlsStayAwayBehindTheCastTheChaptersAndTheDiscTitles() {
        val runtime = startRuntime()
        compose.runOnIdle {
            assertFalse(runtime.isPickerOverFilm)
            runtime.openCastPanel()
            assertTrue(runtime.isPickerOverFilm)
            runtime.showCastPanel = false

            // Neither opens a panel when it has nothing to list.
            runtime.showChaptersPanel = true
            runtime.showDiscTitlesPanel = true
            assertFalse(runtime.isPickerOverFilm)
            runtime.chapters = listOf(PlayerChapter(startMs = 0L, title = "Tide out"))
            assertTrue(runtime.isPickerOverFilm)
        }
    }

    @Test
    fun filesInTheCloudAndFilmsFromATvProviderHaveNoCast() {
        val runtime = runtime()
        val withCast = checkNotNull(runtime.metaUiState.meta).copy(cast = listOf(MetaPerson("Mara Linden")))
        runtime.metaUiState = MetaDetailsUiState(meta = withCast)
        runtime.playerMetaRequestKey = playbackMetadataRequestKey(runtime.parentMetaType, runtime.parentMetaId, runtime.activeVideoId)
        assertTrue(runtime.isCastListAvailable)
        val args = runtime.args
        for ((contentType, parentMetaType) in listOf(CloudLibraryContentType to CloudLibraryContentType, "vod" to "live")) {
            runtime.args = args.copy(contentType = contentType, parentMetaType = parentMetaType)
            // The cast would still be found, so that only the kind of title can hide the button.
            runtime.metaUiState = MetaDetailsUiState(meta = withCast.copy(type = parentMetaType))
            runtime.playerMetaRequestKey = playbackMetadataRequestKey(parentMetaType, runtime.parentMetaId, runtime.activeVideoId)
            assertTrue(runtime.currentPlaybackMeta?.cast.orEmpty().isNotEmpty())
            assertFalse(runtime.isCastListAvailable)
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFuseOfSkipIntroFollowsTheFilmWithoutTheLoadingStatus() = assertFuseFollowsTheFilm(showLoadingStatus = false)

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theFuseOfSkipIntroFollowsTheFilmWithTheLoadingStatus() = assertFuseFollowsTheFilm(showLoadingStatus = true)

    private fun assertFuseFollowsTheFilm(showLoadingStatus: Boolean) {
        fun at(positionMs: Long) =
            PlayerPlaybackSnapshot(isLoading = false, isPlaying = false, positionMs = positionMs, durationMs = 1_200_000L)
        // Where the controls last were, which can be left from another test.
        PlayerEndTimeAnchor.topFromBottomPx = 0f
        PlayerEndTimeAnchor.endFromRightPx = 0f
        val runtime = runtime()
        runtime.playerSettingsUiState = PlayerSettingsUiState(
            playerLayoutMode = PlayerLayoutMode.CINEMA,
            playerControlGlassEnabled = false,
            showPlayerLoadingStatus = showLoadingStatus,
        )
        runtime.initialLoadCompleted = true
        runtime.controlsVisible = false
        runtime.activeSkipInterval = SkipInterval(startTime = 10.0, endTime = 100.0, type = "intro", provider = "test")
        runtime.playbackSnapshot = at(10_000L)
        compose.setContent {
            NuvioTheme(appTheme = AppTheme.CRIMSON_CARBON) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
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
                }
            }
        }
        compose.waitForIdle()
        fun lit(): Int = compose.onRoot().captureToImage().toPixelMap().let { screen ->
            (0 until screen.width).sumOf { x ->
                (0 until screen.height).count { y -> screen[x, y].let { it.red > 0.8f && it.green < 0.45f && it.blue < 0.6f } }
            }
        }
        val atTheStart = lit()
        compose.runOnIdle { runtime.playbackSnapshot = at(95_000L) }
        compose.waitForIdle()
        val nearTheEnd = lit()
        assertTrue(atTheStart > 100 && nearTheEnd < atTheStart / 2, "$atTheStart $nearTheEnd")

        // Turning the phone moves it as well, now that nothing draws this again by itself.
        val right = compose.onNodeWithText("Skip Intro", ignoreCase = true).getUnclippedBoundsInRoot().right
        compose.runOnIdle { runtime.sliderEdgePadding += 40.dp }
        compose.waitForIdle()
        assertEquals(
            right - 40.dp,
            compose.onNodeWithText("Skip Intro", ignoreCase = true).getUnclippedBoundsInRoot().right,
        )
    }

    @Test
    fun incompleteMetadataJumpsToTheNextListedEpisode() {
        val next = PlayerNextEpisodeRules.resolveNextEpisode(
            videos = listOf(episodes[0], episodes[3], episodes[4]),
            currentSeason = 1,
            currentEpisode = 1,
        )
        assertEquals(4, next?.episode)
    }

    private fun startRuntime(settings: PlayerSettingsUiState? = null): PlayerScreenRuntime {
        WatchProgressStorage.initialize(RuntimeEnvironment.getApplication())
        SubtitleDevicePreferencesStorage.initialize(RuntimeEnvironment.getApplication())
        WatchProgressRepository.clearLocalState()
        val runtime = runtime()
        if (settings != null) runtime.playerSettingsUiState = settings
        compose.setContent { if (playerVisible.value) runtime.BindPlayerRuntimeEffects() }
        compose.runOnIdle { assertEquals(2, runtime.nextEpisodeInfo?.episode) }
        return runtime
    }

    private fun switchEpisode(runtime: PlayerScreenRuntime, episode: Int, url: String = "https://example.com/episode-$episode.mp4") {
        compose.runOnIdle {
            runtime.switchToEpisodeStream(
                StreamItem(url = url, addonName = "Test", addonId = "test"),
                episodes[episode - 1],
            )
        }
        compose.waitForIdle()
    }

    private fun runtime() = PlayerScreenRuntime(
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
            modifier = Modifier,
            logo = null,
            poster = null,
            background = null,
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Episode 1",
            episodeThumbnail = null,
            contentType = "series",
            videoId = "autoplay-test:1:1",
            parentMetaId = "autoplay-test",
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
        scope = this@PlayerAutoPlayTest.scope
        playerSettingsUiState = PlayerSettingsUiState(
            skipIntroEnabled = false,
            streamAutoPlayNextEpisodeEnabled = true,
            streamReuseLastLinkEnabled = false,
        )
        metaUiState = MetaDetailsUiState(meta = MetaDetails(
            id = "autoplay-test", type = "series", name = "Series", videos = episodes,
        ))
    }

}
