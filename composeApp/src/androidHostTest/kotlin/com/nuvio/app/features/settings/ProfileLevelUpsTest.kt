@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.nuvio.app.features.settings

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProfileLevelUpsTest {
    private val activity = MutableStateFlow(ProfileActivity())
    private var episodes = 24
    private var counted = 0

    @BeforeTest
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        ProfileWatchRecordStorage.initialize(context)
        ProfilePinnedFavoritesStorage.initialize(context)
        clearProfileHighlights()
    }

    @AfterTest
    fun clear() = clearProfileHighlights()

    private fun milestones() = listOf(
        ProfileMilestone(ProfileMilestoneKind.Marathoner, episodes),
        ProfileMilestone(ProfileMilestoneKind.Collector, 12),
    )

    private fun TestScope.watch(
        wholeSeason: Set<Int> = emptySet(),
        releases: Map<String, String> = emptyMap(),
    ) = backgroundScope.launch {
        ProfileLevelUps.watch(
            profileId = 1,
            activity = activity,
            milestonesNow = {
                counted += 1
                milestones()
            },
            wholeSeason = { _, _, _ -> wholeSeason },
            releaseInfo = { _, id -> releases[id] },
        )
    }

    private fun TestScope.settle() {
        advanceTimeBy(2_000)
        runCurrent()
    }

    /** Something was watched, whatever it was. */
    private fun watched(count: Int) {
        episodes = count
        activity.value = ProfileActivity(fullyWatchedSeriesKeys = setOf("series:$count"))
    }

    private fun raised() = ProfileLevelUps.pending.value?.milestones?.map { it.kind to it.reachedLevels }

    @Test
    fun aNewLevelIsToldOnce() = runTest {
        ProfileWatchRecordRepository.rememberBadges(1, milestones())
        val watching = watch()
        settle()
        assertNull(raised())
        watched(25)
        settle()
        assertEquals(listOf(ProfileMilestoneKind.Marathoner to 1), raised())
        // The profile page asks for the same one later.
        assertEquals(emptySet(), ProfileWatchRecordRepository.rememberBadges(1, milestones()))
        ProfileLevelUps.shown(ProfileLevelUps.pending.value!!)
        watched(26)
        settle()
        assertNull(raised())
        // Nothing is counted again after the player was opened and closed.
        val counts = counted
        watching.cancel()
        watch()
        settle()
        assertEquals(counts, counted)
    }

    @Test
    fun theFirstBadgesAreLeftToTheProfilePage() = runTest {
        episodes = 600
        watch()
        settle()
        assertNull(raised())
        assertEquals(emptyMap(), decodeProfileWatchRecord(ProfileWatchRecordStorage.loadPayload(1)).badges)
    }

    @Test
    fun theOpenProfilePageTellsItItself() = runTest {
        ProfileWatchRecordRepository.rememberBadges(1, milestones())
        ProfileLevelUps.pageOpened()
        watch()
        watched(25)
        settle()
        assertNull(raised())
        ProfileLevelUps.pageClosed()
        settle()
        assertEquals(listOf(ProfileMilestoneKind.Marathoner to 1), raised())
    }

    @Test
    fun aSeasonOfOneDayIsFound() = runTest {
        watch(wholeSeason = (1..4).toSet())
        fun finish(episode: Int) = ProfileWatchRecordRepository.recordFinished(
            1,
            ProfileFinishedTitle("series", "tt1", finishedAtMs = episode * 1_000L, season = 2, episode = episode),
        )
        (1..3).forEach(::finish)
        watched(1)
        settle()
        assertEquals(emptySet(), ProfileWatchRecordRepository.records.value.getValue(1).secrets)
        finish(4)
        watched(2)
        settle()
        assertEquals(setOf(ProfileSecretBadge.OneSitting), ProfileWatchRecordRepository.records.value.getValue(1).newSecrets)
    }

    @Test
    fun moviesFromThreeDecadesAreFound() = runTest {
        watch(releases = mapOf("tt1" to "1987", "tt2" to "1999", "tt3" to "2024"))
        listOf("tt1", "tt2", "tt3").forEach { id ->
            ProfileWatchRecordRepository.recordFinished(1, ProfileFinishedTitle("movie", id, finishedAtMs = 5L))
        }
        watched(1)
        settle()
        assertEquals(setOf(ProfileSecretBadge.TimeWarp), ProfileWatchRecordRepository.records.value.getValue(1).secrets)
    }
}
