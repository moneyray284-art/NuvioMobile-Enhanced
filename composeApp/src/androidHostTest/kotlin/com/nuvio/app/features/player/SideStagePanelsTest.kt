package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class SideStagePanelsTest {
    @get:Rule val compose = createComposeRule()

    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private val picked = mutableListOf<Any?>()
    private var dismissed = 0

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(844.dp, 390.dp)) {
                    CompositionLocalProvider(LocalPlayerSideStage provides stage, content = content)
                }
            }
        }
        compose.waitForIdle()
    }

    /** Only once: the panel over the film must not open as well. */
    private fun assertInPanel(text: String) {
        compose.onAllNodesWithText(text).assertCountEquals(1)
        val bounds = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        val panel = stage.panel
        assertTrue(
            bounds.left >= panel.x - 1.dp && bounds.right <= panel.x + panel.width + 1.dp &&
                bounds.top >= panel.y - 1.dp && bounds.bottom <= panel.y + panel.height + 1.dp,
            "$text at $bounds, panel $panel",
        )
    }

    private fun isChosen(text: String): Boolean =
        compose.onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .fetchSemanticsNode().config[SemanticsProperties.Selected]

    @Test
    fun audioTracksAreBesideTheFilm() {
        show {
            AudioTrackModal(
                visible = true,
                audioTracks = listOf(
                    AudioTrack(0, "a", "English 5.1", "en"),
                    AudioTrack(1, "b", "Director's commentary", "en"),
                ),
                selectedIndex = 0,
                onTrackSelected = { picked += it },
                onDismiss = { dismissed++ },
            )
        }
        assertInPanel("English 5.1")
        assertInPanel("Director's commentary")
        assertTrue(isChosen("English 5.1"))
        compose.onNodeWithText("Director's commentary").performClick()
        assertEquals(listOf<Any?>(1), picked)
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun oneTapGoesToAChapter() {
        show {
            PlayerChaptersPanel(
                visible = true,
                chapters = listOf(
                    PlayerChapter(startMs = 0L, title = "Tide out"),
                    PlayerChapter(startMs = 60_000L, title = null),
                    PlayerChapter(startMs = 120_000L, title = "Morning"),
                ),
                positionMs = 70_000L,
                durationMs = 200_000L,
                onChapterSelected = { picked += it },
                onDismiss = { dismissed++ },
                cinemaDenseSurface = true,
            )
        }
        listOf("Tide out", "Chapter 2", "Morning", "02:00").forEach(::assertInPanel)
        assertTrue(isChosen("Chapter 2"))
        compose.onNodeWithText("Morning").performClick()
        assertEquals(listOf<Any?>(2), picked)
    }

    @Test
    fun qualitiesAreBesideTheFilm() {
        fun variant(height: Int) = PlayerQualityVariant(
            id = "v$height", name = "${height}p", width = height * 16 / 9, height = height, bandwidth = height * 4_000L,
            codecs = "avc1", audioGroupId = null, absoluteUri = "u$height", playbackUrl = "u$height",
        )
        show {
            PlayerQualityPanel(
                visible = true,
                state = PlayerQualitySelectionState(variants = listOf(variant(1080), variant(720)), recommendedVariantId = "v1080"),
                selectedQualityId = "v720",
                onQualitySelected = { picked += it },
                onDismiss = { dismissed++ },
                cinemaDenseSurface = true,
            )
        }
        listOf("Quality", "1080p", "720p", "Recommended compatible quality").forEach(::assertInPanel)
        assertTrue(isChosen("720p"))
        compose.onNodeWithText("1080p").performClick()
        compose.onNodeWithText("Recommended compatible quality").performClick()
        assertEquals(listOf<Any?>("v1080", null), picked)
    }
}
