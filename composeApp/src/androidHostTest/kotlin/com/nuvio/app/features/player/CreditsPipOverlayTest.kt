package com.nuvio.app.features.player

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.player.skip.NextEpisodeInfo
import com.nuvio.app.features.player.skip.SeriesCreditsPipOverlay
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w640dp-h360dp-land")
class CreditsPipOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsSynopsisWhenBlurUnwatchedIsOff() {
        showOverlay(
            overview = "  Harmony Cobel returns\n\nto her hometown.  ",
            isWatched = false,
            blurUnwatchedEpisodes = false,
        )

        compose.onNodeWithText("Harmony Cobel returns to her hometown.").assertIsDisplayed()
    }

    @Test
    fun hidesSynopsisForUnwatchedEpisodeWhenBlurUnwatchedIsOn() {
        showOverlay(
            overview = "Spoiler synopsis for next episode.",
            isWatched = false,
            blurUnwatchedEpisodes = true,
        )

        compose.onNodeWithText("Spoiler synopsis for next episode.").assertDoesNotExist()
    }

    @Test
    fun showsSynopsisForWatchedEpisodeEvenWhenBlurUnwatchedIsOn() {
        showOverlay(
            overview = "Already watched synopsis.",
            isWatched = true,
            blurUnwatchedEpisodes = true,
        )

        compose.onNodeWithText("Already watched synopsis.").assertIsDisplayed()
    }

    private fun showOverlay(
        overview: String?,
        isWatched: Boolean,
        blurUnwatchedEpisodes: Boolean,
    ) {
        compose.setContent {
            NuvioTheme {
                Box(modifier = Modifier.size(640.dp, 360.dp)) {
                    SeriesCreditsPipOverlay(
                        visible = true,
                        nextEpisode = NextEpisodeInfo(
                            videoId = "tt11280740:2:8",
                            season = 2,
                            episode = 8,
                            title = "Sweet Vitriol",
                            thumbnail = null,
                            overview = overview,
                            released = "2025-03-07",
                            hasAired = true,
                            isWatched = isWatched,
                            unairedMessage = null,
                        ),
                        isLandscape = true,
                        isAutoPlaySearching = false,
                        autoPlaySourceName = "Torrentio",
                        autoPlayCountdownSec = 8,
                        stillWatchingCountdownSec = null,
                        glassEnabled = false,
                        blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                        onPlayNext = {},
                        onWatchCredits = {},
                    )
                }
            }
        }
        compose.waitForIdle()
    }
}
