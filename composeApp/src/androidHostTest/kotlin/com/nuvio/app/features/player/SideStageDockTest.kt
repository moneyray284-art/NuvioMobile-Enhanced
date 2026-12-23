package com.nuvio.app.features.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SideStageDockTest {
    @get:Rule val compose = createComposeRule()

    private val sideways = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private val upright = checkNotNull(sideStageLayout(390.dp, 844.dp, 0.dp, 0.dp, 59.dp, 34.dp, 16f / 9f))
    private var openButton by mutableStateOf<PlayerToolbarButton?>(PlayerToolbarButton.SOURCES)
    private val taps = mutableListOf<String>()
    private var scrubbed by mutableStateOf<Long?>(null)
    private var letGoAt: Long? = null

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("nuvio_player_settings", Context.MODE_PRIVATE).edit().clear().commit()
        PlayerSettingsStorage.initialize(context)
        PlayerSettingsRepository.clearLocalState()
        PlayerSettingsRepository.ensureLoaded()
    }

    @After
    fun tearDown() = PlayerSettingsRepository.clearLocalState()

    private fun save(
        bar: List<PlayerToolbarButton>,
        dots: List<PlayerToolbarButton> = emptyList(),
    ) = PlayerSettingsRepository.setToolbarLayout(
        PlayerToolbarLayout(
            PlayerToolbarButton.entries.sortedBy { if (it in bar) bar.indexOf(it) else 100 }.map {
                PlayerToolbarEntry(
                    it,
                    when (it) {
                        in bar -> PlayerToolbarPlacement.BAR
                        in dots -> PlayerToolbarPlacement.OVERFLOW
                        else -> PlayerToolbarPlacement.HIDDEN
                    },
                )
            },
        ),
    )

    private fun show(stage: SideStageLayout, title: String = "The Title") {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(844.dp, 844.dp).background(Color.Black)) {
                    SideStageInfo(
                        layout = stage,
                        title = title,
                        subtitle = "S1E4 · The Fourth One",
                        isPlaying = true,
                        isLoading = false,
                        snapshot = { PlayerPlaybackSnapshot(durationMs = 600_000L) },
                        positionMs = { scrubbed ?: 60_000L },
                        onTogglePlayback = {},
                        onScrubChange = { scrubbed = it },
                        onScrubFinished = { letGoAt = it },
                        badges = { Box(Modifier.testTag("badges").size(200.dp, 25.dp)) },
                        dock = { maxWidth ->
                            Box(Modifier.testTag("dock")) {
                                PlayerControlActions(
                                    playbackSnapshot = PlayerPlaybackSnapshot(),
                                    displayedPositionMs = 0L,
                                    showRemainingTime = false,
                                    onRuntimeClick = {},
                                    metrics = PlayerLayoutMetrics.fromWidth(844.dp),
                                    resizeMode = PlayerResizeMode.Fit,
                                    onSubtitleClick = { taps += "subtitles" },
                                    onAudioClick = { taps += "audio" },
                                    onSourcesClick = { taps += "sources" },
                                    onEpisodesClick = { taps += "episodes" },
                                    onNextEpisodeClick = null,
                                    onSpeedClick = {},
                                    onResizeModeClick = {},
                                    onVideoSettingsClick = {},
                                    onOpenInExternalPlayer = null,
                                    onStreamInfoClick = {},
                                    onSubmitIntroClick = null,
                                    onQualityClick = {},
                                    onInfoClick = {},
                                    onInteraction = {},
                                    cinemaLayout = true,
                                    cinemaPopoverMaxHeight = stage.info.y - 12.dp,
                                    dockFit = CinemaDockFit(maxWidth, openButton),
                                )
                            }
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String): DpRect = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
    private fun button(name: String) = compose.onNodeWithContentDescription(name)

    private fun DpRect.assertWithin(rect: SideStageRect) {
        val slack: Dp = 0.6.dp
        assertTrue(left >= rect.x - slack && right <= rect.x + rect.width + slack, "$this in $rect")
        assertTrue(top >= rect.y - slack && bottom <= rect.y + rect.height + slack, "$this in $rect")
    }

    @Test
    fun theStripFollowsTheSavedLayout() {
        save(
            bar = listOf(PlayerToolbarButton.SOURCES, PlayerToolbarButton.SUBTITLES, PlayerToolbarButton.EPISODES),
            dots = listOf(PlayerToolbarButton.AUDIO),
        )
        show(sideways)

        listOf("Sources", "Subtitles", "Episodes").forEach { button(it).performClick() }
        assertEquals(listOf("sources", "subtitles", "episodes"), taps)
        button("Audio").assertDoesNotExist()
        button("Playback speed").assertDoesNotExist()

        button("More controls").performClick()
        compose.onNodeWithText("Audio").performClick()
        assertEquals("audio", taps.last())
        compose.onNodeWithText("Quality").assertDoesNotExist()
    }

    @Test
    fun theOpenPanelsButtonIsInTheStripAlsoWhenItsPlaceIsUnderTheDots() {
        openButton = PlayerToolbarButton.AUDIO
        save(
            bar = listOf(PlayerToolbarButton.SOURCES, PlayerToolbarButton.SUBTITLES),
            dots = listOf(PlayerToolbarButton.AUDIO, PlayerToolbarButton.QUALITY),
        )
        show(sideways)
        button("Audio").performClick()
        assertEquals(listOf("audio"), taps)

        openButton = PlayerToolbarButton.SOURCES
        compose.waitForIdle()
        button("Audio").assertDoesNotExist()
    }

    @Test
    fun theTimeLineCanBeDragged() {
        save(bar = listOf(PlayerToolbarButton.SOURCES))
        show(sideways)
        compose.onNodeWithText("01:00").assertExists()

        val line = button("Playback position")
        line.performTouchInput {
            down(center.copy(x = width * 0.1f))
            moveTo(center)
            moveTo(center.copy(x = width * 0.75f))
        }
        compose.waitForIdle()
        assertEquals(null, letGoAt)
        compose.onNodeWithText("01:00").assertDoesNotExist()
        line.performTouchInput { up() }
        compose.waitForIdle()
        val end = checkNotNull(letGoAt)
        // Three quarters of the ten minutes, less the first bit of movement that only starts the drag.
        assertTrue(end in 380_000L..450_000L, "$end")
        assertEquals(end, scrubbed)
        line.getUnclippedBoundsInRoot().assertWithin(sideways.info)
    }

    @Test
    fun theTimeLineStandsStillWhileTheSecondsPass() {
        save(bar = listOf(PlayerToolbarButton.SOURCES))
        show(sideways)
        val places = listOf(71_000L, 100_000L, 111_000L, 548_000L).map {
            scrubbed = it
            compose.waitForIdle()
            button("Playback position").getUnclippedBoundsInRoot()
        }
        assertEquals(1, places.toSet().size, "$places")
    }

    @Test
    fun everythingFitsBelowTheFilmWithoutTouching() {
        save(bar = PlayerToolbarButton.entries.toList())
        show(sideways, title = "A Rather Long Title That Goes On And On")

        val dock = bounds("dock")
        val badges = bounds("badges")
        val play = button("Pause").getUnclippedBoundsInRoot()
        listOf(dock, badges).forEach { it.assertWithin(sideways.info) }
        assertTrue(badges.bottom <= play.top && play.bottom <= dock.top, "badges $badges, play $play, buttons $dock")
        button("More controls").assertExists()
    }

    @Test
    fun aShortStripSitsNextToTheTitle() {
        save(bar = listOf(PlayerToolbarButton.SOURCES), dots = listOf(PlayerToolbarButton.AUDIO))
        show(sideways)

        assertTrue(bounds("dock").top < sideways.info.y + 2.dp)
        assertTrue(bounds("badges").top >= bounds("dock").bottom)
    }

    @Test
    fun uprightTheBadgesLeaveTheRoomToTheList() {
        save(bar = PlayerToolbarButton.entries.toList())
        show(upright, title = "A Rather Long Title That Goes On And On")

        val dock = bounds("dock")
        dock.assertWithin(upright.info)
        val title = compose.onNodeWithText("A Rather Long Title That Goes On And On").getUnclippedBoundsInRoot()
        assertTrue(title.right <= dock.left, "title $title, buttons $dock")
        compose.onNodeWithTag("badges").assertIsNotPlaced()
    }

    @Test
    fun theNoticeStaysOnTheSmallFilmAndBothItsPartsWork() {
        var notice by mutableStateOf<SideStageNoticeContent?>(null)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    Box(Modifier.sideStageRect(sideways.video)) {
                        SideStageNoticePill(notice, Modifier.testTag("notice"))
                    }
                }
            }
        }
        notice = SideStageNoticeContent(
            title = "Next Episode · 5s",
            detail = "S1E5 · A Rather Long Title That Goes On And On And Never Seems To End",
            dismissLabel = "Close",
            onClick = { taps += "play" },
            onDismiss = { taps += "stay" },
        )
        compose.onNodeWithText("Next Episode · 5s").performClick()
        button("Close").performClick()
        assertEquals(listOf("play", "stay"), taps)
        bounds("notice").assertWithin(sideways.video)

        notice = null
        compose.waitForIdle()
        button("Close").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertIsNotPlaced() =
        assertTrue(runCatching { assertDoesNotExist() }.isSuccess || !fetchSemanticsNode().layoutInfo.isPlaced)
}
