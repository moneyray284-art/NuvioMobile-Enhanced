package com.nuvio.app.features.details

import android.app.Application
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.details.components.detailEpisodeListItems
import com.nuvio.app.features.details.components.rememberEpisodeNavigatorState
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w430dp-h932dp")
class DetailEpisodeListDuplicatesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun anEpisodeSentTwiceByAnAddonDoesNotCrashTheList() {
        val episode = MetaVideo(id = "tt1:1:1", title = "Sent twice", season = 1, episode = 1)
        val meta = MetaDetails(id = "tt1", type = "series", name = "Series", videos = listOf(episode, episode.copy()))
        compose.setContent {
            NuvioTheme {
                val state = rememberLazyListState()
                val navigator = rememberEpisodeNavigatorState(meta.id)
                LazyColumn(modifier = Modifier.height(900.dp), state = state) {
                    detailEpisodeListItems(
                        meta = meta,
                        navigator = navigator,
                        listState = state,
                        firstItemIndex = 0,
                        horizontalPadding = 16.dp,
                        contentMaxWidth = 430.dp,
                        stickyBackground = Color.Black,
                        stickyBackdrop = null,
                        preferredSeasonNumber = 1,
                        progressByVideoId = emptyMap(),
                        watchedKeys = emptySet(),
                        episodeRatingsVisibility = EpisodeRatingsVisibility.SHOW_ALL,
                        blurUnwatchedEpisodes = false,
                        onEpisodeClick = {},
                        onEpisodeLongPress = {},
                        onSeasonLongPress = {},
                        episodeDownloadFor = { null },
                    )
                }
            }
        }
        compose.onAllNodesWithText("Sent twice", substring = true).assertCountEquals(2)
    }
}
