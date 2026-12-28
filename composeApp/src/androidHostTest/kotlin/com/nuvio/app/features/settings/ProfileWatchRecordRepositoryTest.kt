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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ProfileWatchRecordRepositoryTest {
    private val noon = 1_798_372_800_000L
    private val day = 24L * 60L * 60_000L
    private val minute = 60_000L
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
                    nowEpochMs = start + minute * 60_000L,
                    timeZone = TimeZone.UTC,
                )
            }
        }
        assertEquals(2, record(1).days.size)
        assertEquals(record(1), stored(1))
        assertEquals(ProfileWatchRecord(), record(2).copy(playedOnlySinceMs = null))
    }

    @Test
    fun openingATitleForAMomentIsNoDay() {
        ProfileWatchRecordRepository.onPlaybackProgress(1, "tt1", 3_000_000L, noon, TimeZone.UTC)
        ProfileWatchRecordRepository.onPlaybackProgress(1, "tt1", 3_060_000L, noon + 60_000L, TimeZone.UTC)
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
    fun aStreakLevelFromTheLongestStreakHasToBeEarnedAgain() {
        val streak = ProfileMilestoneKind.Streak
        ProfileWatchRecordStorage.savePayload(1, """{"b":{"Streak":14,"Marathoner":500},"w":"Marathoner"}""")
        fun milestone(days: Int) =
            buildProfileMilestones(ProfileBadgeCounts(streakDays = days), record(1).badges).first { it.kind == streak }
        fun remember(days: Int) = ProfileWatchRecordRepository.rememberBadges(1, listOf(milestone(days)))

        assertEquals(500, record(1).badges[marathoner])
        assertEquals(2, milestone(13).reachedLevels)
        assertEquals(14, milestone(13).target)
        // These were celebrated before.
        assertEquals(emptySet(), remember(13))
        assertEquals(7, stored(1).badges[streak])

        assertEquals(setOf(streak), remember(14))
        assertEquals(14, stored(1).badges[streak])
        assertEquals(30, milestone(14).target)
        // A streak that ends takes nothing away that was earned.
        assertEquals(3, milestone(0).reachedLevels)
        assertEquals(emptySet(), remember(0))
        assertEquals(14, stored(1).badges[streak])
    }

    @Test
    fun theNextProfileWithTheNumberInheritsNothing() {
        listOf(1, 2).forEach { profileId ->
            ProfilePinnedFavoritesRepository.saveFavorites(profileId, listOf(ProfilePinnedFavorite("tt1", "movie", "Dune")))
            ProfileWatchRecordRepository.recordWatched(profileId, PROFILE_WATCH_DAY_MIN_MS, noon, TimeZone.UTC)
        }
        removeProfileHighlights(2)
        ProfilePinnedFavoritesRepository.ensureLoaded(2)
        assertEquals(emptyList(), ProfilePinnedFavoritesRepository.favoritesFor(2))
        assertEquals(ProfileWatchRecord(), record(2).copy(playedOnlySinceMs = null))
        assertEquals(1, ProfilePinnedFavoritesRepository.favoritesFor(1).size)
        assertEquals(1, record(1).days.size)
    }

    /** Plays without a break, reported every minute like the player does. */
    private fun play(from: String, minutes: Int, videoId: String = "tt1") {
        val start = Instant.parse(from).toEpochMilliseconds()
        repeat(minutes + 1) { minute ->
            ProfileWatchRecordRepository.onPlaybackProgress(
                profileId = 1,
                videoId = videoId,
                positionMs = minute * 60_000L,
                nowEpochMs = start + minute * 60_000L,
                timeZone = TimeZone.UTC,
            )
        }
    }

    @Test
    fun jumpingToTheEndIsNoDayAndNoEpisode() {
        val saturday = Instant.parse("2026-12-26T12:00:00Z").toEpochMilliseconds()
        val episode = ProfilePlayingEpisode("series:tt1:1:1", durationMs = 40 * minute)
        listOf(0L to 0L, 5_000L to 39 * minute, 65_000L to 40 * minute).forEach { (after, position) ->
            ProfileWatchRecordRepository.onPlaybackProgress(
                1, "tt1:1:1", position, saturday + after, TimeZone.UTC, episode = episode,
            )
        }
        assertEquals(emptySet(), record(1).days)
        assertEquals(emptyList(), record(1).counted().weekendEpisodes)
    }

    @Test
    fun anEpisodeCountsForTheWeekendOnceHalfOfItRan() {
        fun counted() = record(1).counted().weekendEpisodes.map { it.key }
        // In two goes, half of what is needed each.
        playEpisode("2026-12-26T12:00:00Z", episode = 1, minutes = 10)
        assertEquals(emptyList(), counted())
        assertEquals(record(1), stored(1))
        playEpisode("2026-12-27T12:00:00Z", episode = 1, minutes = 10, from = 10)
        assertEquals(listOf("series:tt1:1:1"), counted())
        // Again in the same weekend, and another one on a Monday.
        playEpisode("2026-12-27T20:00:00Z", episode = 1, minutes = 40)
        playEpisode("2026-12-28T12:00:00Z", episode = 2, minutes = 40)
        assertEquals(listOf("series:tt1:1:1"), counted())
        // The next weekend counts it anew.
        playEpisode("2027-01-02T12:00:00Z", episode = 1, minutes = 40)
        assertEquals(listOf("series:tt1:1:1", "series:tt1:1:1"), counted())
        assertEquals(record(1), stored(1))
    }

    @Test
    fun playedFasterItIsStillTheWholeEpisode() {
        playEpisode("2026-12-26T12:00:00Z", episode = 1, minutes = 11, speed = 2f)
        assertEquals(1, record(1).counted().weekendEpisodes.size)
    }

    @Test
    fun aDayGoesOnWhenTheNightBegins() {
        play("2026-12-27T21:57:00Z", minutes = 6)
        assertEquals(1, record(1).days.size)
        assertEquals(emptySet(), record(1).lateNights)
        // The night goes on when the day ends.
        play("2026-12-28T23:57:00Z", minutes = 6)
        assertEquals(1, record(1).days.size)
        assertEquals(1, record(1).lateNights.size)
    }

    @Test
    fun theHistoryCountsUpToTheFirstTimeOnly() {
        val before = System.currentTimeMillis()
        ProfileWatchRecordStorage.savePayload(1, """{"d":[20000],"b":{"WeekendBinge":16},"v":1}""")
        val since = record(1).playedOnlySinceMs!!
        assertTrue(since in before..System.currentTimeMillis())
        assertTrue(record(1).trustsHistoryAt(since))
        assertFalse(record(1).trustsHistoryAt(since + 1))
        assertEquals(setOf(20_000L), record(1).days)
        assertEquals(mapOf(ProfileMilestoneKind.WeekendBinge to 16), record(1).badges)
        // It stays the same from then on.
        assertEquals(since, stored(1).playedOnlySinceMs)
    }

    @Test
    fun theDaysFromBeforeStayWhenTheHistoryChanges() {
        val since = record(1).playedOnlySinceMs!!
        val today = profileWatchMoment(since, TimeZone.UTC).day
        ProfileWatchRecordRepository.keepHistory(1, listOf(0L, since - day, since, since + day), TimeZone.UTC)
        assertEquals(setOf(today - 1, today), stored(1).days)
        // The whole show was marked, so nothing in the history is from back then any more.
        ProfileWatchRecordRepository.keepHistory(1, listOf(since + day), TimeZone.UTC)
        assertEquals(setOf(today - 1, today), record(1).days)
    }

    /** An episode of 40 minutes, reported every minute like the player does. */
    private fun playEpisode(at: String, episode: Int, minutes: Int, from: Int = 0, speed: Float = 1f) {
        val start = Instant.parse(at).toEpochMilliseconds()
        repeat(minutes + 1) { passed ->
            ProfileWatchRecordRepository.onPlaybackProgress(
                profileId = 1,
                videoId = "tt1:1:$episode",
                positionMs = ((from + passed * speed) * minute).toLong(),
                nowEpochMs = start + passed * minute,
                timeZone = TimeZone.UTC,
                speed = speed,
                episode = ProfilePlayingEpisode("series:tt1:1:$episode", durationMs = 40 * minute),
            )
        }
    }

    @Test
    fun stillWatchingAtFiveIsASunrise() {
        // Up early is not up late.
        play("2026-12-26T05:10:00Z", minutes = 30)
        assertEquals(emptySet(), record(1).secrets)
        play("2026-12-27T04:30:00Z", minutes = 29)
        assertEquals(emptySet(), record(1).secrets)
        play("2026-12-28T04:30:00Z", minutes = 40)
        assertEquals(setOf(ProfileSecretBadge.Sunrise), record(1).secrets)
        assertEquals(record(1), stored(1))
    }

    @Test
    fun theNextEpisodeDoesNotEndTheNight() {
        play("2026-12-27T04:10:00Z", minutes = 45, videoId = "tt1:1:1")
        play("2026-12-27T04:57:00Z", minutes = 12, videoId = "tt1:1:2")
        assertEquals(setOf(ProfileSecretBadge.Sunrise), record(1).secrets)
    }

    @Test
    fun watchingWhenTheYearTurnsIsFoundOnce() {
        play("2026-12-30T23:50:00Z", minutes = 30)
        assertEquals(emptySet(), record(1).secrets)
        play("2026-12-31T23:50:00Z", minutes = 30)
        assertEquals(setOf(ProfileSecretBadge.HappyNewYear), record(1).newSecrets)
        ProfileWatchRecordRepository.secretShown(1, ProfileSecretBadge.HappyNewYear)
        play("2027-12-31T23:50:00Z", minutes = 30)
        assertEquals(emptySet(), record(1).newSecrets)
        assertEquals(setOf(ProfileSecretBadge.HappyNewYear), stored(1).secrets)
    }

    @Test
    fun aMoviePausedOverMidnightIsNoNewYear() {
        val before = Instant.parse("2026-12-31T23:30:00Z").toEpochMilliseconds()
        val after = Instant.parse("2027-01-01T09:00:00Z").toEpochMilliseconds()
        listOf(before to 60_000L, before + 60_000L to 120_000L, after to 180_000L).forEach { (at, position) ->
            ProfileWatchRecordRepository.onPlaybackProgress(1, "tt1", position, at, TimeZone.UTC)
        }
        assertEquals(emptySet(), record(1).secrets)
    }

    @Test
    fun whatWasFinishedLatelyIsKeptForADay() {
        fun finish(episode: Int, at: Long) = ProfileWatchRecordRepository.recordFinished(
            1,
            ProfileFinishedTitle(type = "series", id = "tt1", finishedAtMs = at, season = 1, episode = episode),
        )
        finish(1, noon)
        // Said again while the credits run.
        finish(1, noon + 60_000L)
        finish(2, noon + day - 1)
        assertEquals(listOf(1, 2), record(1).finishedLately.map(ProfileFinishedTitle::episode))
        finish(3, noon + day)
        assertEquals(listOf(2, 3), record(1).finishedLately.map(ProfileFinishedTitle::episode))
        assertEquals(record(1), stored(1))
    }

    @Test
    fun aFrameIsPutOnAndTakenOff() {
        val frame = ProfileAvatarFrame.Badge(marathoner)
        ProfileWatchRecordRepository.wearFrame(1, frame)
        assertEquals(frame, stored(1).frame)
        assertEquals(null, record(2).frame)
        ProfileWatchRecordRepository.wearFrame(1, null)
        assertEquals(null, stored(1).frame)
    }
}
