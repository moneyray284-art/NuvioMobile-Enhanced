package com.nuvio.app.features.settings

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.time.isoDateFromEpochDay
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.calendar.CalendarEpisode
import com.nuvio.app.features.calendar.CalendarRepository
import com.nuvio.app.features.calendar.CalendarSeries
import com.nuvio.app.features.calendar.CalendarSnapshot
import com.nuvio.app.features.calendar.CalendarStorage
import com.nuvio.app.features.calendar.calendarToday
import com.nuvio.app.features.home.HomeContinueWatchingRowHolder
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.LibraryStorage
import com.nuvio.app.features.library.StoredLibraryPayload
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.StoredWatchedPayload
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedStorage
import com.nuvio.app.features.watchprogress.WatchProgressCodec
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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

    private fun progress(episode: Int, percent: Float) = WatchProgressEntry(
        contentType = "series", parentMetaId = "tt102", parentMetaType = "series",
        videoId = "tt102:1:$episode", title = "Low Tide", seasonNumber = 1, episodeNumber = episode,
        lastPositionMs = (percent * 30_000L).toLong(), durationMs = 3_000_000L,
        lastUpdatedEpochMs = now - day, progressPercent = percent, isCompleted = percent >= 100f,
    )

    @BeforeTest
    fun fillHistory() = fillHistory(emptyList(), emptyList(), emptyList())

    private fun fillHistory(
        moreWatched: List<WatchedItem>,
        moreSaved: List<LibraryItem>,
        moreProgress: List<WatchProgressEntry>,
    ) {
        val context = RuntimeEnvironment.getApplication()
        ThemeSettingsStorage.initialize(context)
        ThemeSettingsRepository.clearLocalState()
        ThemeSettingsRepository.ensureLoaded()
        WatchedStorage.initialize(context)
        LibraryStorage.initialize(context)
        WatchProgressStorage.initialize(context)
        ProfileTitleFactsStorage.initialize(context)
        ProfileWatchRecordStorage.initialize(context)
        ProfilePinnedFavoritesStorage.initialize(context)
        CalendarStorage.initialize(context)
        clear()

        val profile = ProfileRepository.activeProfileId
        val watched = series("tt100", "Harbour Nine", episodes = 20, daysAgo = 2) +
            series("tt101", "Paper Kingdoms", episodes = 2, daysAgo = 300) +
            moreWatched +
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
                    ) + moreSaved,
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
        WatchProgressStorage.savePayload(
            profile,
            WatchProgressCodec.encodeEntries(moreProgress),
        )
        // Celebrated before, so nothing opens over the page.
        ProfileWatchRecordRepository.rememberBadges(
            profile,
            ProfileMilestoneKind.entries.map { kind -> ProfileMilestone(kind, current = kind.levels[1]) },
        )
        WatchedRepository.ensureLoaded()
        LibraryRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
    }

    @AfterTest
    fun clear() {
        WatchedRepository.clearLocalState()
        LibraryRepository.clearLocalState()
        WatchProgressRepository.clearLocalState()
        clearProfileHighlights()
        HomeContinueWatchingRowHolder.clear()
        CalendarRepository.clearLocalState()
        authState().value = AuthState.Loading
    }

    @Suppress("UNCHECKED_CAST")
    private fun authState(): MutableStateFlow<AuthState> =
        AuthRepository::class.java.getDeclaredField("_state").apply { isAccessible = true }
            .get(AuthRepository) as MutableStateFlow<AuthState>

    private fun show(titles: Int = 5) {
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
        compose.waitUntilAtLeastOneExists(hasText("From $titles titles", substring = true), 10_000)
        compose.waitUntilAtLeastOneExists(hasText(", then", substring = true), 10_000)
    }

    // Tall enough to have the cards on screen, a touch outside of it reaches nothing.
    @Test
    @Config(qualifiers = "w393dp-h2000dp-xhdpi")
    fun historyBecomesOneCardPerGenreAndOpensItsTitles() {
        show()
        // Night Ferry and Small Weather are each stored under two ids and count once: five titles, not seven.
        compose.onNodeWithText("From 5 titles", substring = true).assertExists()
        compose.onNodeWithText("Series leaning").assertExists()
        compose.onNodeWithText("Titles: 60% movies · 40% series").assertExists()

        compose.onAllNodesWithText("Mostly Harbour Nine").onFirst().performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Close"), 5_000)
        compose.onAllNodesWithText("Night Ferry").onFirst().assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitUntilDoesNotExist(hasContentDescription("Close"), 5_000)

        compose.onAllNodesWithText("Mostly Harbour Nine").onFirst().performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Close"), 5_000)
        compose.waitForIdle()
        compose.onAllNodesWithText("2 titles").onLast().performTouchInput { swipeDown(startY = centerY, endY = centerY + 400f) }
        compose.waitUntilDoesNotExist(hasContentDescription("Close"), 5_000)
    }

    @Test
    fun theWeekCountsWhatWasReallyFinishedAndOnlyOnce() {
        fillHistory(
            // Played one after the other, and kept under two ids by two services.
            moreWatched = listOf("tt102", "tmdb:77").flatMap { id ->
                series(id, "Low Tide", episodes = 7, daysAgo = 1).mapIndexed { index, episode ->
                    episode.copy(markedAtEpochMs = episode.markedAtEpochMs + index * 60_000L)
                }
            } + WatchedItem(id = "tt100", type = "series", name = "Harbour Nine", markedAtEpochMs = now - 2 * day),
            moreSaved = listOf(
                LibraryItem(
                    id = "tt102", type = "series", name = "Low Tide", tmdbId = 77,
                    genres = listOf("Romance"), savedAtEpochMs = now,
                ),
            ),
            moreProgress = listOf(progress(episode = 8, percent = 100f), progress(episode = 9, percent = 3f)),
        )
        show(titles = 6)
        // Eight of Low Tide, one of which only its playback knows, and Night Ferry. The twenty episodes
        // of Harbour Nine were marked in one go, and the last one of Low Tide was only started.
        compose.onNodeWithText("watched this week").assertExists()
        compose.waitUntilExactlyOneExists(hasText("9"), 10_000)
    }

    @Test
    fun watchingIsTheRowOfTheHomeScreen() {
        fun started(id: String, name: String) = progress(episode = 3, percent = 12f).copy(
            parentMetaId = id, videoId = "$id:1:3", title = name, lastUpdatedEpochMs = now - 4 * day,
        )
        // All of Harbour Nine was watched after its third episode was left halfway.
        val entries = listOf(started("tt100", "Harbour Nine"), started("tt102", "Low Tide"), started("tt103", "Blue Hour"))
        fillHistory(moreWatched = emptyList(), moreSaved = emptyList(), moreProgress = entries)
        HomeContinueWatchingRowHolder.show(
            profileId = ProfileRepository.activeProfileId,
            items = entries.take(2).map(WatchProgressEntry::toContinueWatchingItem),
            startedEntries = entries,
        )
        show()
        compose.onNodeWithText("Ongoing").assertDoesNotExist()
        compose.onNode(hasClickAction() and hasText("Watching") and hasText("1")).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Continue Watching"), 5_000)
        compose.onNodeWithText("Low Tide").assertExists()
        compose.onNodeWithText("Blue Hour").assertDoesNotExist()
    }

    @Test
    fun upcomingHasTheNextEpisodeOfAShowThatIsWatchedButNotSaved() {
        fun scheduled(id: String, name: String, vararg episodes: Pair<Int, Long>) = CalendarSeries(
            contentId = id, contentType = "series", name = name, fetchedAt = now, nextRefreshAt = now + day,
            episodes = episodes.map { (episode, inDays) ->
                CalendarEpisode(
                    videoId = "$id:1:$episode", season = 1, episode = episode,
                    released = isoDateFromEpochDay(calendarToday() + inDays),
                )
            },
        )
        CalendarStorage.savePayload(
            ProfileRepository.activeProfileId,
            Json.encodeToString(
                CalendarSnapshot(
                    series = listOf(
                        // Everything that is out was watched, and the next one is more than a week away.
                        scheduled("tt100", "Harbour Nine", 19 to -2L, 20 to 0L, 21 to 8L, 22 to 15L),
                        scheduled("tt900", "Never Started", 1 to 3L),
                    ),
                ),
            ),
        )
        authState().value = AuthState.Unauthenticated
        show()
        val tile = hasClickAction() and hasText("Upcoming") and hasText("1")
        compose.waitUntilAtLeastOneExists(tile, 10_000)
        compose.onNode(tile).performClick()
        compose.waitUntilAtLeastOneExists(hasText("S1E21", substring = true), 5_000)
        compose.onNodeWithText("S1E22", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Never Started").assertDoesNotExist()
    }

    @Test
    fun theLoadingLineGoesWhenNothingMoreCanBeFound() {
        show()
        // No service knows the title kept as trakt:55.
        compose.waitUntilDoesNotExist(hasText("Loading title details", substring = true), 10_000)
        compose.waitUntilDoesNotExist(hasText("so far", substring = true), 10_000)
    }

    // Tall enough to have the cards on screen, a touch outside of it reaches nothing.
    @Test
    @Config(qualifiers = "w393dp-h2000dp-xhdpi")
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

    @Test
    fun badgesAreEarnedOnceAndOpenTheirLevels() {
        clearProfileHighlights()
        show()
        // Explorer for five genres, Time Traveler for two decades and Screen Time for a day of watching.
        compose.waitUntilAtLeastOneExists(hasText("3 badges leveled up!"), 10_000)
        // A tap anywhere on it is enough.
        compose.onNodeWithText("3 badges leveled up!").performTouchInput { click() }
        compose.waitUntilDoesNotExist(hasText("3 badges leveled up!"), 10_000)

        compose.onNodeWithText("Marathoner").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntilAtLeastOneExists(hasText("5000 episodes watched"), 5_000)
        compose.onAllNodesWithText("22 / 25").onFirst().assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitUntilDoesNotExist(hasText("5000 episodes watched"), 5_000)
        // Three movies, two of which are kept under two ids.
        compose.onAllNodesWithText("3 / 10").onFirst().assertExists()
    }

    @Test
    fun thePictureOpensTheFramesAndALockedOneItsBadge() {
        val profile = ProfileRepository.activeProfileId
        ProfileWatchRecordRepository.findSecret(profile, ProfileSecretBadge.Sunrise)
        show()
        val picture = SemanticsMatcher("changes the frame") { node ->
            node.config.getOrNull(SemanticsActions.OnClick)?.label == "Change avatar frame"
        }
        compose.onNode(picture).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntilAtLeastOneExists(hasText("Finish a badge to wear its frame"), 5_000)
        compose.onNode(hasText("Secret") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(ProfileAvatarFrame.Secret, ProfileWatchRecordRepository.records.value.getValue(profile).frame)
        compose.onNode(hasText("Film Buff") and hasText("2 of 7")).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("1000 movies watched"), 5_000)
        compose.waitUntilDoesNotExist(hasText("Finish a badge to wear its frame"), 5_000)
    }

    @Test
    fun aStreakComesFromTheDaysSomethingWasPlayed() {
        val profile = ProfileRepository.activeProfileId
        (0..3).forEach { daysAgo -> ProfileWatchRecordRepository.recordWatched(profile, PROFILE_WATCH_DAY_MIN_MS, now - daysAgo * day) }
        show()
        compose.waitUntilAtLeastOneExists(hasContentDescription("4-day streak"), 10_000)
    }

    @Test
    fun theStreakBadgeGoesByTheStreakOnThePicture() {
        val profile = ProfileRepository.activeProfileId
        // 13 days up to now, and 25 in a row before that.
        ((0..12) + (20..44)).forEach { daysAgo ->
            ProfileWatchRecordRepository.recordWatched(profile, PROFILE_WATCH_DAY_MIN_MS, now - daysAgo * day)
        }
        show()
        compose.waitUntilAtLeastOneExists(hasContentDescription("13-day streak"), 10_000)
        compose.onNode(hasText("Daily Streak") and hasText("Level 2 of 7"))
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntilAtLeastOneExists(hasText("13 / 14"), 5_000)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theStreakLeavesTheHeaderOfANarrowPhoneAsItWas() {
        ProfileWatchRecordRepository.recordWatched(ProfileRepository.activeProfileId, PROFILE_WATCH_DAY_MIN_MS, now)
        compose.setContent {
            NuvioTheme {
                LazyColumn(Modifier.fillMaxSize()) {
                    profileInsightsContent(
                        isTablet = false,
                        onSwitchProfile = {},
                        onEditProfile = {},
                        onBack = {},
                        onPosterClick = {},
                    )
                }
            }
        }
        compose.waitUntilAtLeastOneExists(hasContentDescription("1-day streak"), 10_000)
        val pill = compose.onNodeWithContentDescription("1-day streak").getBoundsInRoot()
        // The page title is at the top, the same word is also the name of a profile without one.
        val titles = compose.onAllNodesWithText("Profile")
        val titleBottom = titles.fetchSemanticsNodes().indices.minOf { index -> titles[index].getBoundsInRoot().bottom }
        // The pill hangs 6dp out of the 78dp avatar.
        val avatarTop = pill.bottom - 84.dp
        assertTrue(avatarTop >= titleBottom, "avatar starts at $avatarTop, title ends at $titleBottom")
    }
}
