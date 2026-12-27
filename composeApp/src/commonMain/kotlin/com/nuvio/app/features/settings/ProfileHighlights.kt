package com.nuvio.app.features.settings

import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal data class ProfileWatchStreak(
    val currentDays: Int = 0,
    val bestDays: Int = 0,
    val activeToday: Boolean = false,
    val lateNightDays: Int = 0,
)

internal enum class ProfileMilestoneKind {
    Streak7,
    Marathoner,
    FilmBuff,
    NightOwl,
    Completionist,
    Collector,
}

internal data class ProfileMilestone(
    val kind: ProfileMilestoneKind,
    val current: Int,
    val target: Int,
) {
    val unlocked: Boolean
        get() = current >= target

    val progress: Float
        get() = (current.toFloat() / target.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
}

internal const val PROFILE_STREAK_MILESTONE_DAYS = 7
internal const val PROFILE_MARATHONER_EPISODES = 100
internal const val PROFILE_FILM_BUFF_MOVIES = 50
internal const val PROFILE_NIGHT_OWL_DAYS = 10
internal const val PROFILE_COMPLETIONIST_SERIES = 5
internal const val PROFILE_COLLECTOR_TITLES = 50

internal fun computeProfileWatchStreak(
    activityTimestampsMs: Iterable<Long>,
    nowEpochMs: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): ProfileWatchStreak {
    if (nowEpochMs <= 0L) return ProfileWatchStreak()
    val todayDay = epochDayOf(nowEpochMs, timeZone)
    val activeDays = HashSet<Long>()
    val lateNightDays = HashSet<Long>()

    activityTimestampsMs.forEach { epochMs ->
        if (epochMs <= 0L) return@forEach
        val local = localDateTimeOf(epochMs, timeZone)
        val day = local.date.toEpochDays().toLong()
        // Ignore future timestamps caused by clock skew so they cannot inflate streaks.
        if (day > todayDay) return@forEach
        activeDays.add(day)
        if (local.hour >= 22 || local.hour < 5) {
            lateNightDays.add(day)
        }
    }

    if (activeDays.isEmpty()) return ProfileWatchStreak()

    var bestRun = 0
    var run = 0
    var previousDay: Long? = null
    activeDays.sorted().forEach { day ->
        run = if (previousDay != null && day == previousDay!! + 1L) run + 1 else 1
        if (run > bestRun) bestRun = run
        previousDay = day
    }

    val activeToday = todayDay in activeDays
    val anchorDay = when {
        activeToday -> todayDay
        (todayDay - 1L) in activeDays -> todayDay - 1L
        else -> null
    }
    var currentRun = 0
    if (anchorDay != null) {
        var cursor = anchorDay
        while (cursor in activeDays) {
            currentRun += 1
            cursor -= 1L
        }
    }

    return ProfileWatchStreak(
        currentDays = currentRun,
        bestDays = bestRun,
        activeToday = activeToday,
        lateNightDays = lateNightDays.size,
    )
}

internal fun buildProfileMilestones(
    bestStreakDays: Int,
    episodesWatched: Int,
    watchedMovies: Int,
    lateNightDays: Int,
    completedSeries: Int,
    libraryCount: Int,
): List<ProfileMilestone> {
    val all = listOf(
        ProfileMilestone(
            kind = ProfileMilestoneKind.Streak7,
            current = bestStreakDays.coerceAtLeast(0),
            target = PROFILE_STREAK_MILESTONE_DAYS,
        ),
        ProfileMilestone(
            kind = ProfileMilestoneKind.Marathoner,
            current = episodesWatched.coerceAtLeast(0),
            target = PROFILE_MARATHONER_EPISODES,
        ),
        ProfileMilestone(
            kind = ProfileMilestoneKind.FilmBuff,
            current = watchedMovies.coerceAtLeast(0),
            target = PROFILE_FILM_BUFF_MOVIES,
        ),
        ProfileMilestone(
            kind = ProfileMilestoneKind.NightOwl,
            current = lateNightDays.coerceAtLeast(0),
            target = PROFILE_NIGHT_OWL_DAYS,
        ),
        ProfileMilestone(
            kind = ProfileMilestoneKind.Completionist,
            current = completedSeries.coerceAtLeast(0),
            target = PROFILE_COMPLETIONIST_SERIES,
        ),
        ProfileMilestone(
            kind = ProfileMilestoneKind.Collector,
            current = libraryCount.coerceAtLeast(0),
            target = PROFILE_COLLECTOR_TITLES,
        ),
    )
    // Unlocked badges first, then the ones closest to completion.
    return all.sortedWith(
        compareByDescending<ProfileMilestone> { it.unlocked }
            .thenByDescending { if (it.unlocked) 0f else it.progress },
    )
}

private fun localDateTimeOf(epochMs: Long, timeZone: TimeZone): LocalDateTime =
    Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)

private fun epochDayOf(epochMs: Long, timeZone: TimeZone): Long =
    localDateTimeOf(epochMs, timeZone).date.toEpochDays().toLong()
