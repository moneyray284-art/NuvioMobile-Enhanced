package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.AppTheme
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w844dp-h390dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CreditsSidePanelTest {
    @get:Rule val compose = createComposeRule()

    private val stage = checkNotNull(sideStageLayout(844.dp, 390.dp, 59.dp, 59.dp, 0.dp, 21.dp, 16f / 9f))
    private val did = mutableListOf<String>()

    private fun show(theme: AppTheme = AppTheme.WHITE, content: @Composable () -> Unit) {
        // The countdown on the button runs on.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NuvioTheme(appTheme = theme) {
                Box(Modifier.testTag("screen").size(844.dp, 390.dp)) {
                    CompositionLocalProvider(LocalPlayerSideStage provides stage, content = content)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    private fun assertInPanel(text: String) {
        val bounds = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        val panel = stage.panel
        assertTrue(
            bounds.left >= panel.x - 1.dp && bounds.right <= panel.x + panel.width + 1.dp &&
                bounds.top >= panel.y - 1.dp && bounds.bottom <= panel.y + panel.height + 1.dp,
            "$text at $bounds, panel $panel",
        )
    }

    @Composable
    private fun NextEpisode(hideUnwatched: Boolean = false, countdown: Int? = 8, stillWatching: Int? = null) {
        SeriesCreditsSidePanel(
            visible = true,
            nextEpisode = NextEpisodeInfo(
                videoId = "tt1:1:5", season = 1, episode = 5, title = "Slack Tide", thumbnail = null,
                overview = "The lamp\n\nis lit again.", released = "2025-03-07", hasAired = true, isWatched = false,
                unairedMessage = null,
            ),
            isAutoPlaySearching = false,
            autoPlaySourceName = null,
            autoPlayCountdownSec = countdown,
            stillWatchingCountdownSec = stillWatching,
            hideUnwatched = hideUnwatched,
            onPlayNext = { did += "next" },
            onWatchCredits = { did += "credits" },
            onDismiss = { did += "close" },
        )
    }

    @Test
    fun theNextEpisodeIsBesideTheFilm() {
        show { NextEpisode() }
        listOf("Next Episode", "8s", "S1 E5 · Slack Tide", "The lamp is lit again.", "Watch Credits", "Play Now")
            .forEach(::assertInPanel)
        compose.onNodeWithText("Play Now").performClick()
        compose.onNodeWithText("Watch Credits").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("next", "credits", "close"), did)
    }

    @Test
    fun thePictureSitsInTheTopCornerAndPlaysTheNextEpisode() {
        show { NextEpisode() }
        val picture = compose.onNodeWithContentDescription("Next episode thumbnail").getUnclippedBoundsInRoot()
        val panel = stage.panel
        assertEquals((panel.x + panel.width).value, picture.right.value, 1f)
        assertEquals(panel.y.value, picture.top.value, 1f)
        assertTrue(picture.right - picture.left < panel.width * 0.8f, "not the whole width: $picture")
        val title = compose.onNodeWithText("S1 E5 · Slack Tide").getUnclippedBoundsInRoot()
        assertTrue(title.bottom > picture.bottom, "the words are below the picture: $title, $picture")

        compose.onNodeWithContentDescription("Next episode thumbnail").performClick()
        assertEquals(listOf("next"), did)
    }

    /** How many pixels of Play Now, away from its words, are the full green of Racing Emerald: left and right half. */
    private fun fullGreen(): Pair<Int, Int> {
        val words = compose.onNodeWithText("Play Now", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val screen: PixelMap = compose.onNodeWithTag("screen").captureToImage().toPixelMap()
        val centre = ((words.left + words.right).value / 2).toInt()
        val y = words.top.value.toInt() - 5
        fun count(xs: IntRange) = xs.count { x -> screen[x, y].let { it.green > 0.6f && it.green > it.red + 0.1f } }
        return count(centre - 60 until centre) to count(centre until centre + 60)
    }

    @Test
    fun playNowFillsWithTheMetalOfAKineticTheme() {
        show(AppTheme.RACING_EMERALD) { NextEpisode() }
        compose.mainClock.advanceTimeBy(3_200)
        val (left, right) = fullGreen()
        assertTrue(left > 25, "filled on the left: $left")
        assertTrue(right < 12, "not yet on the right: $right")
        compose.mainClock.advanceTimeBy(3_600)
        assertTrue(fullGreen().second > 40, "filled near the end: ${fullGreen()}")
    }

    @Test
    fun playNowStaysPlainOnOtherThemes() {
        show(AppTheme.WHITE) { NextEpisode() }
        compose.mainClock.advanceTimeBy(5_000)
        assertEquals(0 to 0, fullGreen())
    }

    @Test
    fun whatHappensInAnUnwatchedEpisodeCanStayHidden() {
        show { NextEpisode(hideUnwatched = true) }
        assertInPanel("S1 E5 · Slack Tide")
        compose.onAllNodesWithText("The lamp is lit again.").assertCountEquals(0)
    }

    @Test
    fun moreFilmsAreBesideTheFilm() {
        show {
            MovieCreditsSidePanel(
                visible = true,
                recommendations = listOf("Low Water", "The Keeper").mapIndexed { i, name ->
                    MetaPreview(id = "tt$i", type = "movie", name = name)
                },
                onOpenRecommendation = { did += it.name },
                onDismiss = { did += "close" },
            )
        }
        listOf("More Like This", "Low Water", "The Keeper").forEach(::assertInPanel)
        compose.onNodeWithText("The Keeper").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("The Keeper", "close"), did)
    }

    private fun player() = testPlayerRuntime(contentType = "series", sourceUrl = "https://example.com/video.mkv")

    @Test
    fun theFilmStaysBesideTheCreditsWhileItsOwnButtonsAreUsed() {
        val player = player()
        assertFalse(player.creditsWait(besideFilm = false))

        player.isScrubbingTimeline = true
        assertTrue(player.creditsWait(besideFilm = false))
        assertFalse(player.creditsWait(besideFilm = true))
        player.isScrubbingTimeline = false

        player.cinemaMoreMenuOpen = true
        player.showSpeedPanel = true
        assertTrue(player.creditsWait(besideFilm = false))
        assertFalse(player.creditsWait(besideFilm = true))

        player.showSubtitleModal = true
        assertTrue(player.creditsWait(besideFilm = true))
    }

    @Test
    fun leavingTheCreditsKeepsTheNextEpisodeAway() {
        val player = player()
        player.showNextEpisodeCard = true
        player.watchCreditsAtFullSize(isSeriesCredits = true)
        assertTrue(player.nextEpisodeCardDismissed)
        assertFalse(player.showNextEpisodeCard)
    }
}
