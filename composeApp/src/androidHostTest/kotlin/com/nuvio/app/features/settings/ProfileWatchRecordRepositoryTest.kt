package com.nuvio.app.features.settings

import android.app.Application
import kotlinx.datetime.TimeZone
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProfileWatchRecordRepositoryTest {
    private val noon = 1_798_372_800_000L
    private val day = 24L * 60L * 60_000L
    private val marathoner = ProfileMilestoneKind.Marathoner

    @BeforeTest
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        ProfileWatchRecordStorage.initialize(context)
        ProfilePinnedFavoritesStorage.initialize(context)
        clearProfileHighlights()
    }

    @AfterTest
    fun clear() = clearProfileHighlights()

    private fun record(profileId: Int) = ProfileWatchRecordRepository.run {
        ensureLoaded(profileId)
        records.value.getValue(profileId)
    }

    private fun stored(profileId: Int) = decodeProfileWatchRecord(ProfileWatchRecordStorage.loadPayload(profileId))

    @Test
    fun goingOnWithTheSameMovieTheNextDayKeepsBothDays() {
        listOf(noon, noon + day).forEach { start ->
            repeat(7) { minute ->
                ProfileWatchRecordRepository.onPlaybackProgress(
                    profileId = 1,
                    videoId = "tt1",
                    positionMs = minute * 60_000L,
                    isCompleted = false,
                    nowEpochMs = start + minute * 60_000L,
                    timeZone = TimeZone.UTC,
                )
            }
        }
        assertEquals(2, record(1).days.size)
        assertEquals(record(1), stored(1))
        assertEquals(ProfileWatchRecord(), record(2))
    }

    @Test
    fun openingATitleForAMomentIsNoDay() {
        ProfileWatchRecordRepository.onPlaybackProgress(1, "tt1", 3_000_000L, false, noon, TimeZone.UTC)
        ProfileWatchRecordRepository.onPlaybackProgress(1, "tt1", 3_060_000L, false, noon + 60_000L, TimeZone.UTC)
        assertEquals(emptySet(), record(1).days)
    }

    @Test
    fun aLevelIsNewOnlyOnceAndNeverGoesDown() {
        fun remember(episodes: Int) =
            ProfileWatchRecordRepository.rememberBadges(1, listOf(ProfileMilestone(marathoner, episodes)))
        assertEquals(emptySet(), remember(24))
        assertEquals(setOf(marathoner), remember(120))
        assertEquals(emptySet(), remember(130))
        assertEquals(emptySet(), remember(30))
        assertEquals(mapOf(marathoner to 100), stored(1).badges)
        assertEquals(setOf(marathoner), remember(250))
    }

    @Test
    fun theNextProfileWithTheNumberInheritsNothing() {
        listOf(1, 2).forEach { profileId ->
            ProfilePinnedFavoritesRepository.saveFavorites(profileId, listOf(ProfilePinnedFavorite("tt1", "movie", "Dune")))
            ProfileWatchRecordRepository.recordWatched(profileId, noon, TimeZone.UTC)
        }
        removeProfileHighlights(2)
        ProfilePinnedFavoritesRepository.ensureLoaded(2)
        assertEquals(emptyList(), ProfilePinnedFavoritesRepository.favoritesFor(2))
        assertEquals(ProfileWatchRecord(), record(2))
        assertEquals(1, ProfilePinnedFavoritesRepository.favoritesFor(1).size)
        assertEquals(1, record(1).days.size)
    }
}
