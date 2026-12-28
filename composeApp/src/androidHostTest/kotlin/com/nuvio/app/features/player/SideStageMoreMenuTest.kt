package com.nuvio.app.features.player

import android.app.Application
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import kotlinx.coroutines.test.TestScope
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The three dots below the small film, with the film playing and a panel open, as on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w932dp-h430dp-mdpi")
class SideStageMoreMenuTest {
    @get:Rule val compose = createComposeRule()

    private val stage = checkNotNull(sideStageLayout(932.dp, 430.dp, 59.dp, 59.dp, 0.dp, 21.dp, 2f))
    private val behind = mutableListOf<String>()
    private val runtime = testPlayerRuntime(contentType = "movie", sourceUrl = "https://example.com/video.mkv").apply {
        scope = TestScope()
        playbackSnapshot = PlayerPlaybackSnapshot(
            isLoading = false, isPlaying = true, positionMs = 60_000L, durationMs = 6_530_000L,
        )
        showSourcesPanel = true
    }

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("nuvio_player_settings", Context.MODE_PRIVATE).edit().clear().commit()
        PlayerSettingsStorage.initialize(context)
        PlayerSettingsRepository.clearLocalState()
        PlayerSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.setToolbarLayout(
            PlayerToolbarLayout(
                PlayerToolbarButton.entries.map {
                    PlayerToolbarEntry(
                        it,
                        if (it == PlayerToolbarButton.SOURCES || it == PlayerToolbarButton.SUBTITLES) {
                            PlayerToolbarPlacement.BAR
                        } else {
                            PlayerToolbarPlacement.OVERFLOW
                        },
                    )
                },
            ),
        )
    }

    @After
    fun tearDown() = PlayerSettingsRepository.clearLocalState()

    private fun putInStrip(vararg buttons: PlayerToolbarButton) = PlayerSettingsRepository.setToolbarLayout(
        PlayerToolbarLayout(
            PlayerToolbarButton.entries.map {
                PlayerToolbarEntry(it, if (it in buttons) PlayerToolbarPlacement.BAR else PlayerToolbarPlacement.OVERFLOW)
            },
        ),
    )

    private fun openTimes() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sleep timer"))
        compose.onNodeWithText("Sleep timer").performClick()
        play()
    }

    /** The list is in the panel beside the film, and nothing stands over the film or its seek bar. */
    private fun assertTimesAreBesideTheFilm() {
        assertTrue(runtime.isStagePanelOpen(), "the film stays small")
        assertFalse(runtime.showSleepTimerPanel, "no list over the film")
        compose.onAllNodes(isPopup()).assertCountEquals(0)
        val option = compose.onNodeWithText("30 min").assertIsDisplayed().getBoundsInRoot()
        assertTrue(option.left >= stage.panel.x && option.right <= stage.panel.x + stage.panel.width)
    }

    private fun show(openMenu: Boolean = true) {
        compose.setContent {
            NuvioTheme {
                Box(Modifier.size(932.dp, 430.dp).testTag("screen")) {
                    val menus = remember { StageMenuSlot() }
                    Box(Modifier.fillMaxSize().hiddenBehindStageMenu(menus)) {
                        CompositionLocalProvider(LocalPlayerSideStage provides stage) {
                            PlayerSidePanel(
                                visible = runtime.showSourcesPanel,
                                onDismiss = { behind += "closed" },
                            ) {
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(30) { index ->
                                        Text("Source $index", Modifier.fillMaxWidth().height(60.dp).clickable { behind += "source" })
                                    }
                                }
                            }
                        }
                    }
                    CompositionLocalProvider(
                        LocalPlayerSideStage provides stage,
                        LocalStageMenuSlot provides menus,
                    ) {
                        StageMenuPanel(menus)
                        runtime.RenderSideStageInfo(
                            layout = stage.takeIf { runtime.isStagePanelOpen() },
                            isEpisode = false,
                            feedback = null,
                            metrics = PlayerLayoutMetrics.fromWidth(932.dp),
                            screenHeight = 430.dp,
                            creditsShown = false,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        if (!openMenu) return
        compose.onNodeWithContentDescription("More controls").performClick()
        play()
        compose.onNodeWithText("Playback Info").assertExists()
    }

    /** The position changes a few times a second. */
    private fun play(times: Int = 8) = repeat(times) {
        compose.runOnIdle {
            runtime.playbackSnapshot = runtime.playbackSnapshot.let { it.copy(positionMs = it.positionMs + 250L) }
        }
        compose.waitForIdle()
    }

    @Test
    fun aSwipeScrollsTheMenu() {
        show()
        compose.onNodeWithText("Playback Info").performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(0f, -15f)) }
        }
        play(2)
        compose.onNodeWithText("Playback Info").performTouchInput { up() }
        play()
        assertEquals(emptyList<String>(), behind)
        assertTrue(runtime.isMoreMenuBesideFilm && runtime.isStagePanelOpen())
        compose.onAllNodesWithText("More controls").assertCountEquals(1)
    }

    @Test
    fun aRowOpensItsPanel() {
        show()
        compose.onNodeWithText("Audio").performTouchInput { down(center) }
        play(2)
        compose.onNodeWithText("Audio").performTouchInput { up() }
        play()
        assertEquals(emptyList<String>(), behind)
        assertTrue(runtime.showAudioModal && !runtime.showSourcesPanel && !runtime.isMoreMenuBesideFilm)
    }

    private fun assertFilmIsFull() {
        play()
        assertFalse(runtime.isStagePanelOpen())
        assertFalse(runtime.showSourcesPanel || runtime.cinemaMoreMenuOpen)
        assertTrue(runtime.controlsVisible)
        compose.onNodeWithText("Playback Info").assertDoesNotExist()
        compose.onNodeWithText("Source 0").assertDoesNotExist()
        assertEquals(emptyList<String>(), behind)
    }

    @Test
    fun closingTheMenuBringsBackTheFullFilm() {
        show()
        assertFalse(runtime.showSourcesPanel)
        compose.onNodeWithContentDescription("Close").performClick()
        assertFilmIsFull()
    }

    @Test
    fun noPanelComesBackAfterTheMenu() {
        val panels = listOf(
            runtime::showSubtitleModal,
            runtime::showSourcesPanel,
            runtime::showEpisodesPanel,
            runtime::showAudioModal,
            runtime::showChaptersPanel,
            runtime::showCastPanel,
            runtime::showQualityPanel,
            runtime::showVideoSettingsModal,
            runtime::showStreamInfoModal,
            runtime::showUserRatingSheet,
            runtime::showSubmitIntroModal,
            runtime::showDiscTitlesPanel,
            runtime::showPartyPanel,
        )
        runtime.showSourcesPanel = false
        panels.forEach { panel ->
            panel.set(true)
            runtime.onStageMenuOpenChange(true)
            assertTrue(runtime.isStagePanelOpen(), "${panel.name}: the film stays small for the menu")
            runtime.onStageMenuOpenChange(false)
            assertFalse(panel.get() || runtime.isStagePanelOpen() || runtime.showPartyPanel, "${panel.name} comes back")
        }
    }

    @Test
    fun aTapOnTheSmallFilmBringsBackTheFullFilm() {
        show()
        compose.onNodeWithTag("screen").performTouchInput {
            click(Offset((stage.video.x + stage.video.width / 2).toPx(), (stage.video.y + stage.video.height / 2).toPx()))
        }
        assertFilmIsFull()
    }

    @Test
    fun theThreeDotsCloseTheirMenuAsWell() {
        show()
        compose.onNode(hasContentDescription("More controls") and hasClickAction()).performClick()
        assertFilmIsFull()
    }

    @Test
    fun anotherButtonReplacesTheMenu() {
        show()
        compose.onNodeWithContentDescription("Subtitles").performClick()
        play()
        assertTrue(runtime.showSubtitleModal && runtime.isStagePanelOpen())
        assertFalse(runtime.cinemaMoreMenuOpen)
    }

    @Test
    fun theSleepTimerTakesThePlaceOfTheMenu() {
        show()
        openTimes()
        assertTimesAreBesideTheFilm()
        compose.onNodeWithText("Playback Info").assertDoesNotExist()
        compose.onNodeWithText("Off").assertIsDisplayed()
        compose.onNodeWithText("90 min").assertIsDisplayed()
        compose.onNodeWithText("30 min").performClick()
        assertFilmIsFull()
        assertEquals(PlayerSleepTimer.After(30), runtime.sleepTimer)
    }

    @Test
    fun closingTheTimesBringsBackTheFullFilm() {
        show()
        openTimes()
        compose.onNodeWithContentDescription("Close").performClick()
        assertFilmIsFull()
        assertNull(runtime.sleepTimer)
    }

    @Test
    fun theThreeDotsShowTheMenuAgainAfterTheTimes() {
        show()
        openTimes()
        val dots = compose.onNode(hasContentDescription("More controls") and hasClickAction())
        dots.performClick()
        play()
        compose.runOnIdle { runtime.showSourcesPanel = true }
        play()
        dots.performClick()
        play()
        compose.onNodeWithText("Playback Info").assertExists()
        compose.onNodeWithText("30 min").assertDoesNotExist()
    }

    @Test
    fun theSleepTimerInTheStripOpensBesideTheFilmToo() {
        putInStrip(PlayerToolbarButton.SOURCES, PlayerToolbarButton.SLEEP_TIMER)
        show(openMenu = false)
        compose.onNode(hasContentDescription("Sleep timer") and hasClickAction()).performClick()
        play()
        assertTimesAreBesideTheFilm()
        compose.onNode(hasContentDescription("Sleep timer") and hasClickAction()).performClick()
        assertFilmIsFull()
    }

    @Test
    fun aListThatIsOpenOverTheFilmMovesAsideWithIt() {
        runtime.showSleepTimerPanel = true
        show(openMenu = false)
        play()
        assertTimesAreBesideTheFilm()
    }

    @Test
    fun theSpeedsOpenBesideTheFilmToo() {
        putInStrip(PlayerToolbarButton.SOURCES, PlayerToolbarButton.SPEED)
        show(openMenu = false)
        val button = compose.onNode(hasContentDescription("Playback speed", substring = true) and hasClickAction())
        button.performClick()
        play()
        assertTrue(runtime.isStagePanelOpen(), "the film stays small")
        assertFalse(runtime.showSpeedPanel, "no list over the film")
        compose.onAllNodes(isPopup()).assertCountEquals(0)
        listOf("2x", "0.25x").forEach { speed ->
            val row = compose.onNodeWithText(speed).performScrollTo().assertIsDisplayed().getBoundsInRoot()
            assertTrue(row.left >= stage.panel.x && row.right <= stage.panel.x + stage.panel.width)
        }
        button.performClick()
        assertFilmIsFull()
    }

    @Test
    fun theNextResizeModeKeepsTheMenuOpen() {
        show()
        compose.onNodeWithText("Resize").performClick()
        play()
        assertTrue(runtime.cinemaMoreMenuOpen)
        compose.onAllNodesWithText("More controls").assertCountEquals(1)
    }
}
