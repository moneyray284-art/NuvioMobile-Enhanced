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
        assertEquals(ProfileWatchStreak(), streak)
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
        assertTrue(streak.activeToday)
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
        assertFalse(streak.activeToday)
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
    fun `late night hours between 22 and 04 count as distinct night owl days`() {
        val now = atUtc(2026, 12, 27)
        val timestamps = listOf(
            atUtc(2026, 12, 24, hour = 22, minute = 15),
            atUtc(2026, 12, 24, hour = 23, minute = 30), // same day
            atUtc(2026, 12, 25, hour = 2, minute = 0),
            atUtc(2026, 12, 26, hour = 14, minute = 0), // daytime
            atUtc(2026, 12, 27, hour = 4, minute = 59),
        )
        val streak = computeProfileWatchStreak(timestamps, nowEpochMs = now, timeZone = utc)
        assertEquals(3, streak.lateNightDays)
    }

    @Test
    fun `milestones sort unlocked first then highest progress`() {
        val milestones = buildProfileMilestones(
            bestStreakDays = 7,   // unlocked (1.0)
            episodesWatched = 20, // 0.2
            watchedMovies = 40,   // 0.8
            lateNightDays = 5,    // 0.5
            completedSeries = 0,  // 0.0
            libraryCount = 50,    // unlocked (1.0)
        )
        assertEquals(6, milestones.size)
        assertTrue(milestones[0].unlocked)
        assertTrue(milestones[1].unlocked)
        assertEquals(ProfileMilestoneKind.FilmBuff, milestones[2].kind)
        assertEquals(ProfileMilestoneKind.NightOwl, milestones[3].kind)
        assertEquals(ProfileMilestoneKind.Marathoner, milestones[4].kind)
        assertEquals(ProfileMilestoneKind.Completionist, milestones[5].kind)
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
        assertEquals(listOf("tt1", "tt2", "tt3", "tt4"), decoded.map(ProfilePinnedFavorite::id))
    }

    @Test
    fun `toggle pinned favorite enforces limit and allows removing`() {
        val one = ProfilePinnedFavorite("1", "movie", "One")
        val two = ProfilePinnedFavorite("2", "movie", "Two")
        val three = ProfilePinnedFavorite("3", "movie", "Three")
        val four = ProfilePinnedFavorite("4", "movie", "Four")
        val five = ProfilePinnedFavorite("5", "movie", "Five")

        val full = listOf(one, two, three, four)
        assertNull(toggleProfilePinnedFavorite(full, five))

        val removed = toggleProfilePinnedFavorite(full, two)
        assertEquals(listOf("1", "3", "4"), removed?.map(ProfilePinnedFavorite::id))
    }
}
