package com.nuvio.app.features.settings

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.LibraryStorage
import com.nuvio.app.features.library.StoredLibraryPayload
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.StoredWatchedPayload
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedStorage
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** The whole way from the stored history to the cards on the profile page. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w393dp-h852dp-xhdpi")
class ProfileTastePageTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = System.currentTimeMillis()
    private val day = 24L * 60L * 60L * 1000L

    private fun movie(id: String, name: String, year: String, daysAgo: Long) = WatchedItem(
        id = id, type = "movie", name = name, releaseInfo = year,
        markedAtEpochMs = now - daysAgo * day,
    )

    private fun series(id: String, name: String, episodes: Int, daysAgo: Long) = (1..episodes).map { episode ->
        WatchedItem(
            id = id, type = "series", name = name, releaseInfo = "2024",
            season = 1, episode = episode, markedAtEpochMs = now - daysAgo * day,
        )
    }

    @BeforeTest
    fun fillHistory() {
        val context = RuntimeEnvironment.getApplication()
        ThemeSettingsStorage.initialize(context)
        ThemeSettingsRepository.clearLocalState()
        ThemeSettingsRepository.ensureLoaded()
        WatchedStorage.initialize(context)
        LibraryStorage.initialize(context)
        ProfileTitleFactsStorage.initialize(context)
        clear()

        val profile = ProfileRepository.activeProfileId
        val watched = series("tt100", "Harbour Nine", episodes = 20, daysAgo = 2) +
            series("tt101", "Paper Kingdoms", episodes = 2, daysAgo = 300) +
            listOf(
                movie("tt200", "Night Ferry", "2023", daysAgo = 3),
                movie("tmdb:900", "Night Ferry", "2023", daysAgo = 3),
                movie("tt201", "Red Static", "2024", daysAgo = 20),
                movie("tt202", "Small Weather", "2019", daysAgo = 500),
                movie("trakt:55", "Kleines Wetter", "", daysAgo = 500),
            )
        WatchedStorage.savePayload(profile, Json.encodeToString(StoredWatchedPayload(items = watched)))
        LibraryStorage.savePayload(
            profile,
            Json.encodeToString(
                StoredLibraryPayload(
                    items = listOf(
                        LibraryItem(
                            id = "tt201", type = "movie", name = "Red Static",
                            genres = listOf("sci-fi", "thriller"), savedAtEpochMs = now,
                        ),
                        LibraryItem(
                            id = "trakt:55", type = "movie", name = "Kleines Wetter", imdbId = "tt202",
                            genres = listOf("drama", "romance"), savedAtEpochMs = now,
                        ),
                    ),
                ),
            ),
        )
        fun facts(key: String, minutes: Int, vararg genres: String) =
            """"$key":{"g":[${genres.joinToString { "\"$it\"" }}],"r":$minutes,"a":$now}"""
        ProfileTitleFactsStorage.save(
            """{"v":1,"t":{${
                listOf(
                    facts("series:tt100", 50, "Crime", "Drama"),
                    facts("series:tt101", 50, "Drama", "Romance"),
                    facts("movie:tt200", 110, "Crime", "Thriller", "Drama"),
                    facts("movie:tmdb:900", 110, "Crime", "Thriller", "Drama"),
                    facts("movie:tt201", 120, "Science Fiction"),
                    facts("movie:tt202", 100, "drama", "romance"),
                ).joinToString(",")
            }}}""",
        )
        WatchedRepository.ensureLoaded()
        LibraryRepository.ensureLoaded()
    }

    @AfterTest
    fun clear() {
        WatchedRepository.clearLocalState()
        LibraryRepository.clearLocalState()
        WatchProgressRepository.clearLocalState()
    }

    private fun show() {
        compose.setContent {
            NuvioTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    profileInsightsContent(
                        isTablet = false,
                        onSwitchProfile = null,
                        onEditProfile = null,
                        onPosterClick = {},
                    )
                }
            }
        }
        compose.waitUntilAtLeastOneExists(hasText("Taste DNA"), 10_000)
        compose.waitUntilAtLeastOneExists(hasText("Crime, then", substring = true), 10_000)
    }

    @Test
    fun historyBecomesOneCardPerGenreAndOpensItsTitles() {
        show()
        // Night Ferry and Small Weather are each stored under two ids and count once: five titles, not seven.
        compose.onNodeWithText("From 5 titles", substring = true).assertExists()
        compose.onNodeWithText("Series leaning").assertExists()
        compose.onNodeWithText("Titles: 60% movies · 40% series").assertExists()

        compose.onAllNodesWithText("Mostly Harbour Nine").onFirst().performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("2 titles"), 5_000)
        compose.onAllNodesWithText("Night Ferry").onFirst().assertExists()
    }

    @Test
    fun theCardsAreSwipedOrReachedByTheirDots() {
        show()
        compose.onAllNodesWithText("Mostly Harbour Nine").onFirst().performScrollTo().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Crime").assertIsNotSelected()
        compose.onNodeWithContentDescription("Romance").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Romance").assertIsSelected()
        compose.onNodeWithText("Mostly Paper Kingdoms").assertIsDisplayed()
    }
}
