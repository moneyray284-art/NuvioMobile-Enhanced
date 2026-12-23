package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.autosync.AutoSyncState
import com.nuvio.app.features.autosync.AutoSyncSyncedSubtitle
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SideStageSubtitlesTest {
    @get:Rule val compose = createComposeRule()

    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private val addons = (1..12).map {
        AddonSubtitle(id = "$it", url = "https://subs.test/$it", language = "en", display = "Release.$it", addonName = "SubSource")
    }
    private var selected by mutableStateOf<AddonSubtitle?>(addons[0])
    private val held = mutableListOf<AddonSubtitle>()

    @After
    fun clearStatus() = AutoSyncSyncedSubtitle.clear()

    private fun open() {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalPlayerSideStage provides stage) {
                    Box(Modifier.fillMaxSize()) {
                        SubtitleModal(
                            visible = true,
                            subtitleTracks = listOf(SubtitleTrack(index = 0, id = "0", label = "English (SDH)", language = "en")),
                            selectedSubtitleIndex = -1,
                            addonSubtitles = addons,
                            selectedAddonSubtitleId = selected?.selectionKey,
                            isLoadingAddonSubtitles = false,
                            preferredSubtitleLanguage = "en",
                            secondaryPreferredSubtitleLanguage = null,
                            subtitleStyle = SubtitleStyleState(),
                            subtitleDelayMs = 0,
                            selectedAddonSubtitle = selected,
                            subtitleAutoSyncState = SubtitleAutoSyncUiState(),
                            onBuiltInTrackSelected = { selected = null },
                            onAddonSubtitleSelected = { selected = it },
                            onAddonSubtitleLongPress = { held += it },
                            onStyleChanged = {},
                            onSubtitleDelayChanged = {},
                            onSubtitleDelayReset = {},
                            onSyncByEarClick = {},
                            onAutoSyncCapture = {},
                            onAutoSyncCueSelected = {},
                            onAutoSyncReload = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun theSyncStatusStaysInSightWhileTheListScrolls() {
        AutoSyncSyncedSubtitle.mark(addons[0].url, AutoSyncState.NOT_NEEDED)
        open()

        val before = compose.onNodeWithText("Not needed", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(before.left >= stage.panel.x && before.bottom <= stage.panel.y + stage.panel.height)
        repeat(8) {
            compose.onRoot().performTouchInput {
                swipe(start = Offset(600f, 300f), end = Offset(600f, 160f), durationMillis = 100)
            }
        }
        compose.onNodeWithText("Release.12").assertIsDisplayed()
        assertEquals(before, compose.onNodeWithText("Not needed", useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot())
        assertTrue(compose.onNodeWithText("Release.12").getUnclippedBoundsInRoot().bottom <= before.top)
    }

    @Test
    fun theStatusFollowsTheChosenSubtitleAndHoldingItOpensItsSyncDetails() {
        AutoSyncSyncedSubtitle.mark(addons[1].url, AutoSyncState.SYNCED)
        open()

        compose.onNodeWithText("Synced", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Release.2").performClick()
        compose.onNodeWithText("Synced", useUnmergedTree = true).assertIsDisplayed()
        val status = compose.onNodeWithText("Synced", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithText("Release.2", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom <= status.top)
        compose.onNodeWithText("Release.2").performTouchInput { longClick() }
        assertEquals(listOf(addons[1]), held)
    }

    @Test
    fun timingAndLooksHaveTheirOwnTabs() {
        open()

        compose.onNodeWithText("Style").performClick()
        compose.onNodeWithText("Font Size").assertExists()
        compose.onNodeWithText("Subtitle Delay").assertDoesNotExist()
        compose.onNodeWithText("Sync").performClick()
        compose.onNodeWithText("Subtitle Delay").assertExists()
        compose.onNodeWithText("Font Size").assertDoesNotExist()
        compose.onAllNodesWithText("Subtitles").onLast().performClick()
        compose.onNodeWithText("Release.1").assertExists()
    }

    @Test
    fun theSyncDetailsHaveTheCloseButtonOfTheOtherPanels() {
        AutoSyncSyncedSubtitle.mark(addons[0].url, AutoSyncState.SYNCED)
        var closed = 0
        var beside by mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalPlayerSideStage provides stage.takeIf { beside }) {
                    SubtitleSyncPanel(
                        panel = SubtitleSyncPanelState(addons[0].url, audioSyncAvailable = true, override = null),
                        positionMs = 0L,
                        userDelayMs = 250,
                        onAction = {},
                        onDismiss = { closed++ },
                    )
                }
            }
        }
        compose.onNodeWithText("Synced", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Close").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
        assertEquals(1, closed)

        compose.runOnUiThread { beside = false }
        compose.onNodeWithText("Close").assertIsDisplayed()
    }
}
