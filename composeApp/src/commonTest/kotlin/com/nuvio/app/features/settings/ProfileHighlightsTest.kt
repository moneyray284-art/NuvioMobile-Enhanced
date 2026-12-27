package com.nuvio.app.features.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class ProfileHighlightsTest {
    private val utc = TimeZone.UTC

    private fun atUtc(year: Int, month: Int, day: Int, hour: Int = 18, minute: Int = 0): Long =
        LocalDateTime(year, month, day, hour, minute).toInstant(utc).toEpochMilliseconds()

    @Test
    fun `empty timestamps yield zero streak`() {
        val streak = computeProfileWatchStreak(emptyList(), nowEpochMs = atUtc(2026, 12, 27), timeZone = utc)
        assertEquals(0, streak.currentDays)
        assertEquals(0, streak.bestDays)
    }

    @Test
    fun `consecutive days ending today count current and best streak`() {
        val now = atUtc(2026, 12, 27, hour = 20)
        val timestamps = listOf(
            atUtc(2026, 12, 24),
            atUtc(2026, 12, 25),
            atUtc(2026, 12, 26),
            atUtc(2026, 12, 27),
            // Duplicate on same day should not double-count.
            atUtc(2026, 12, 27, hour = 21),
        )
        val streak = computeProfileWatchStreak(timestamps, nowEpochMs = now, timeZone = utc)
        assertEquals(4, streak.currentDays)
        assertEquals(4, streak.bestDays)
    }

    @Test
    fun `active yesterday keeps current streak alive until day ends`() {
        val now = atUtc(2026, 12, 27, hour = 9)
        val timestamps = listOf(
            atUtc(2026, 12, 24),
            atUtc(2026, 12, 25),
            atUtc(2026, 12, 26),
        )
        val streak = computeProfileWatchStreak(timestamps, nowEpochMs = now, timeZone = utc)
        assertEquals(3, streak.currentDays)
        assertEquals(3, streak.bestDays)
    }

    @Test
    fun `older longer streak is preserved as best while current resets after gap`() {
        val now = atUtc(2026, 12, 27)
        val timestamps = listOf(
            atUtc(2026, 12, 1),
            atUtc(2026, 12, 2),
            atUtc(2026, 12, 3),
            atUtc(2026, 12, 4),
            atUtc(2026, 12, 5),
            // Gap breaks streak, nothing on 26 or 27.
            atUtc(2026, 12, 20),
        )
        val streak = computeProfileWatchStreak(timestamps, nowEpochMs = now, timeZone = utc)
        assertEquals(0, streak.currentDays)
        assertEquals(5, streak.bestDays)
    }

    @Test
    fun `future timestamps from clock skew are ignored`() {
        val now = atUtc(2026, 12, 27)
        val timestamps = listOf(
            atUtc(2026, 12, 27),
            atUtc(2026, 12, 28),
            atUtc(2026, 12, 29),
        )
        val streak = computeProfileWatchStreak(timestamps, nowEpochMs = now, timeZone = utc)
        assertEquals(1, streak.currentDays)
        assertEquals(1, streak.bestDays)
    }

    @Test
    fun `a night that goes past midnight is one late night`() {
        val streak = computeProfileWatchStreak(
            listOf(
                atUtc(2026, 12, 24, hour = 23, minute = 30),
                atUtc(2026, 12, 25, hour = 1, minute = 15),
                atUtc(2026, 12, 26, hour = 14, minute = 0), // daytime
                atUtc(2026, 12, 27, hour = 4, minute = 59),
            ),
            nowEpochMs = atUtc(2026, 12, 27),
            timeZone = utc,
        )
        assertEquals(2, streak.lateNights)
        // The days themselves still end at midnight.
        assertEquals(4, streak.currentDays)
    }

    @Test
    fun `days recorded while playing fill what the history forgot`() {
        val today = profileWatchMoment(atUtc(2026, 12, 27), utc).day
        val streak = computeProfileWatchStreak(
            listOf(atUtc(2026, 12, 27)),
            nowEpochMs = atUtc(2026, 12, 27),
            timeZone = utc,
            // Tomorrow comes from a clock that was wrong.
            recorded = ProfileWatchRecord(days = setOf(today - 2, today - 1, today + 1), lateNights = setOf(today - 1)),
        )
        assertEquals(3, streak.currentDays)
        assertEquals(1, streak.lateNights)
    }

    @Test
    fun `an evening watched five minutes at a time counts once enough was played`() {
        val meter = ProfilePlaybackMeter()
        val start = atUtc(2026, 12, 27)
        val minute = 60_000L
        fun report(minutes: Long, positionMinutes: Long) =
            meter.report(1, "tt1", positionMinutes * minute, start + minutes * minute, ProfileWatchMoment(1, null))
        assertFalse(report(minutes = 0, positionMinutes = 40))
        assertFalse(report(minutes = 1, positionMinutes = 41))
        // Skipping ahead is not watching, and neither is a pause.
        assertFalse(report(minutes = 2, positionMinutes = 90))
        assertFalse(report(minutes = 60, positionMinutes = 90))
        assertFalse(report(minutes = 61, positionMinutes = 91))
        assertFalse(report(minutes = 62, positionMinutes = 92))
        assertTrue(report(minutes = 63, positionMinutes = 93))
    }

    @Test
    fun `playing past midnight starts the new day from nothing`() {
        val meter = ProfilePlaybackMeter()
        val minute = 60_000L
        var last = false
        repeat(7) { last = meter.report(1, "tt1", it * minute, it * minute, ProfileWatchMoment(1, 1)) }
        assertTrue(last)
        assertFalse(meter.report(1, "tt1", 7 * minute, 7 * minute, ProfileWatchMoment(2, 1)))
    }

    @Test
    fun `the watch record survives being stored`() {
        val record = ProfileWatchRecord(
            days = setOf(20_000L, 20_001L),
            lateNights = setOf(20_000L),
            badges = mapOf(ProfileMilestoneKind.Marathoner to 500),
        )
        assertEquals(record, decodeProfileWatchRecord(encodeProfileWatchRecord(record)))
        assertEquals(ProfileWatchRecord(), decodeProfileWatchRecord("not json"))
        // A badge a later version may drop.
        assertEquals(ProfileWatchRecord(), decodeProfileWatchRecord("""{"b":{"Gone":3}}"""))
    }

    @Test
    fun `every badge has levels that get harder`() {
        ProfileMilestoneKind.entries.forEach { kind ->
            assertTrue(kind.levels.size >= 5, kind.name)
            assertEquals(kind.levels.distinct().sorted(), kind.levels, kind.name)
        }
    }

    @Test
    fun `a badge climbs its levels and shows the way to the next one`() {
        fun episodes(count: Int, earned: Int = 0) =
            ProfileMilestone(kind = ProfileMilestoneKind.Marathoner, current = count, earned = earned)
        assertFalse(episodes(24).unlocked)
        assertEquals(1, episodes(25).reachedLevels)
        assertEquals(250, episodes(180).target)
        assertEquals(0.72f, episodes(180).progress, 0.001f)
        assertTrue(episodes(5_000).completed)
        assertEquals(1f, episodes(9_000).progress)
    }

    @Test
    fun `a level once earned stays when the history shrinks`() {
        val milestone = ProfileMilestone(kind = ProfileMilestoneKind.FilmBuff, current = 12, earned = 100)
        assertEquals(4, milestone.reachedLevels)
        assertEquals(250, milestone.target)
    }

    @Test
    fun `earned badges come first and then the closest`() {
        val milestones = buildProfileMilestones(
            ProfileBadgeCounts(bestStreakDays = 6, episodes = 24, movies = 5, lateNights = 1, topGenre = "Crime", topGenreTitles = 11),
            earned = mapOf(ProfileMilestoneKind.Collector to 10),
        )
        assertEquals(ProfileMilestoneKind.entries.size, milestones.size)
        assertEquals(
            listOf(
                ProfileMilestoneKind.Streak,
                ProfileMilestoneKind.GenreExpert,
                ProfileMilestoneKind.Collector,
                ProfileMilestoneKind.Marathoner,
                ProfileMilestoneKind.FilmBuff,
                ProfileMilestoneKind.NightOwl,
            ),
            milestones.take(6).map(ProfileMilestone::kind),
        )
        assertEquals("Crime", milestones[1].genre)
        assertNull(milestones[0].genre)
    }

    @Test
    fun `the best weekend ends with the sunday night`() {
        val episodes = listOf(
            "series:a:1:1" to atUtc(2026, 12, 19, hour = 10), // Saturday
            "series:a:1:2" to atUtc(2026, 12, 20, hour = 23), // Sunday
            "series:a:1:3" to atUtc(2026, 12, 21, hour = 1), // still Sunday's night
            "series:a:1:3" to atUtc(2026, 12, 20, hour = 12), // the same episode again
            "series:a:1:4" to atUtc(2026, 12, 21, hour = 9), // Monday
            "series:a:1:5" to atUtc(2026, 12, 19, hour = 2), // Friday's night
            "series:a:1:6" to atUtc(2026, 12, 26, hour = 12),
        )
        assertEquals(3, profileBestWeekendEpisodes(episodes, nowEpochMs = atUtc(2026, 12, 27), timeZone = utc))
        assertEquals(0, profileBestWeekendEpisodes(emptyList(), nowEpochMs = atUtc(2026, 12, 27), timeZone = utc))
    }

    @Test
    fun `movies are counted by decade`() {
        assertEquals(3, profileDecadeCount(listOf("1994", "1999-05-01", "2003", "2024", null, "", "soon")))
    }

    @Test
    fun `a title is offered once however often it is stored`() {
        val pinned = ProfilePinnedFavorite("tmdb:900", "movie", "Night Ferry")
        val candidates = profileFavoriteCandidates(
            pinned = listOf(pinned),
            titles = listOf(
                ProfilePinnedFavorite("tt200", "movie", "Night Ferry", poster = "https://img/1"),
                ProfilePinnedFavorite("tt300", "tv", "Low Tide"),
                ProfilePinnedFavorite("tt300", "series", "Low Tide", poster = "https://img/2"),
            ),
            canonicalTitleKeys = mapOf("movie:tt200" to "movie:tt200", "movie:tmdb:900" to "movie:tt200"),
        )
        assertEquals(listOf("tmdb:900", "tt300"), candidates.map(ProfilePinnedFavorite::id))
        assertEquals("https://img/2", candidates.last().poster)
    }

    @Test
    fun `pinned favorites round-trip sanitizes duplicates and caps at limit`() {
        val raw = listOf(
            ProfilePinnedFavorite("tt1", "movie", "Dune: Part Two", poster = "https://img/1"),
            ProfilePinnedFavorite("tt1", "MOVIE", "Dune Duplicate"),
            ProfilePinnedFavorite("tt2", "series", "Severance"),
            ProfilePinnedFavorite("tt3", "movie", "Interstellar"),
            ProfilePinnedFavorite("tt4", "series", "Arcane"),
            ProfilePinnedFavorite("tt5", "movie", "Extra Fifth"),
            ProfilePinnedFavorite("", "movie", "Blank Id"),
        )
        val decoded = decodeProfilePinnedFavorites(encodeProfilePinnedFavorites(raw))
        assertEquals(PROFILE_PINNED_FAVORITES_LIMIT, decoded.size)
        assertEquals(listOf("tt1", "tt2", "tt3"), decoded.map(ProfilePinnedFavorite::id))
    }

    @Test
    fun `toggle pinned favorite enforces limit and allows removing`() {
        val one = ProfilePinnedFavorite("1", "movie", "One")
        val two = ProfilePinnedFavorite("2", "movie", "Two")
        val three = ProfilePinnedFavorite("3", "movie", "Three")
        val four = ProfilePinnedFavorite("4", "movie", "Four")

        val full = listOf(one, two, three)
        assertNull(toggleProfilePinnedFavorite(full, four))

        val removed = toggleProfilePinnedFavorite(full, two)
        assertEquals(listOf("1", "3"), removed?.map(ProfilePinnedFavorite::id))
    }

    @Test
    fun `a movie pinned with another id is still the same movie`() {
        val ferry = ProfilePinnedFavorite("tmdb:900", "movie", "Night Ferry", releaseInfo = "2024")
        val tide = ProfilePinnedFavorite("tt300", "tv", "Low Tide", releaseInfo = "2024")
        val pins = listOf(ferry, tide)
        assertEquals(ferry, pins.pinnedAs(ProfilePinnedFavorite("tt200", "film", "Night Ferry", releaseInfo = "2024-03-01")))
        assertEquals(tide, pins.pinnedAs(ProfilePinnedFavorite("tt300", "series", "Low Tide")))
        assertNull(pins.pinnedAs(ProfilePinnedFavorite("tt201", "movie", "Night Ferry", releaseInfo = "1996")))
        assertNull(pins.pinnedAs(ProfilePinnedFavorite("tt301", "series", "Low Tide", releaseInfo = "2024")))
    }
}
