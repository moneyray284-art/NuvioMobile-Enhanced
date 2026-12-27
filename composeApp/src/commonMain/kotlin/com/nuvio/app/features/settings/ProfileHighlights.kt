package com.nuvio.app.features.settings

import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal data class ProfileWatchStreak(
    val currentDays: Int = 0,
    val bestDays: Int = 0,
    val lateNights: Int = 0,
)

/** The badges, each with what its levels ask for. The first level is quick to reach, the last takes a long time. */
internal enum class ProfileMilestoneKind(val levels: List<Int>) {
    Streak(levels = listOf(3, 7, 14, 30, 60, 100, 365)),
    Marathoner(levels = listOf(25, 100, 250, 500, 1_000, 2_500, 5_000)),
    FilmBuff(levels = listOf(10, 25, 50, 100, 250, 500, 1_000)),
    NightOwl(levels = listOf(5, 10, 25, 50, 100)),
    Completionist(levels = listOf(1, 5, 10, 25, 50, 100)),
    Collector(levels = listOf(10, 25, 50, 100, 250, 500)),
    GenreExpert(levels = listOf(10, 25, 50, 100, 250)),
    Explorer(levels = listOf(3, 5, 8, 12, 15)),
    TimeTraveler(levels = listOf(2, 3, 5, 7, 9)),
    WeekendBinge(levels = listOf(4, 8, 12, 16, 24)),
    WatchTime(levels = listOf(10, 50, 100, 250, 500, 1_000, 2_500)),
}

/** Badges that nobody is told how to earn. They count for no level. */
internal enum class ProfileSecretBadge { OneSitting, Sunrise, TimeWarp, HappyNewYear }

/** The ring around the profile picture. Every badge with all its levels gives one, and the secret badges share one. */
internal sealed interface ProfileAvatarFrame {
    data class Badge(val kind: ProfileMilestoneKind) : ProfileAvatarFrame
    data object Secret : ProfileAvatarFrame
}

/** What the badges are measured by. A title stored under several ids counts once. */
internal data class ProfileBadgeCounts(
    val bestStreakDays: Int = 0,
    val episodes: Int = 0,
    val movies: Int = 0,
    val lateNights: Int = 0,
    val completedSeries: Int = 0,
    val savedTitles: Int = 0,
    val topGenre: String? = null,
    val topGenreTitles: Int = 0,
    val genres: Int = 0,
    val movieDecades: Int = 0,
    val bestWeekendEpisodes: Int = 0,
    val watchedHours: Int = 0,
)

internal data class ProfileMilestone(
    val kind: ProfileMilestoneKind,
    val current: Int,
    /** What the highest level reached so far asked for. It stays reached when the history gets smaller. */
    val earned: Int = 0,
    val genre: String? = null,
) {
    val reachedLevels: Int = kind.levels.count { level -> level <= maxOf(current, earned) }

    val unlocked: Boolean
        get() = reachedLevels > 0

    val completed: Boolean
        get() = reachedLevels == kind.levels.size

    /** What the next level asks for, or the last one when all are reached. */
    val target: Int
        get() = kind.levels[reachedLevels.coerceAtMost(kind.levels.lastIndex)]

    val progress: Float
        get() = if (completed) 1f else (current.toFloat() / target.toFloat()).coerceIn(0f, 1f)
}

private const val LATE_NIGHT_FIRST_HOUR = 22
private const val LATE_NIGHT_END_HOUR = 5

/** The day something was played, and the night when it was late. The hours after midnight belong to the evening before. */
internal data class ProfileWatchMoment(
    val day: Long,
    val lateNight: Long?,
)

internal fun profileWatchMoment(epochMs: Long, timeZone: TimeZone): ProfileWatchMoment {
    val local = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)
    val day = local.date.toEpochDays().toLong()
    return ProfileWatchMoment(
        day = day,
        lateNight = when {
            local.hour >= LATE_NIGHT_FIRST_HOUR -> day
            local.hour < LATE_NIGHT_END_HOUR -> day - 1L
            else -> null
        },
    )
}

/**
 * Counts the days in a row with something watched, from the times the history still has and the days
 * [recorded] while playing.
 */
internal fun computeProfileWatchStreak(
    activityTimestampsMs: Iterable<Long>,
    nowEpochMs: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    recorded: ProfileWatchRecord = ProfileWatchRecord(),
): ProfileWatchStreak {
    if (nowEpochMs <= 0L) return ProfileWatchStreak()
    val today = profileWatchMoment(nowEpochMs, timeZone).day
    val moments = activityTimestampsMs
        .filter { epochMs -> epochMs > 0L }
        .map { epochMs -> profileWatchMoment(epochMs, timeZone) }
        // Ignore future timestamps caused by clock skew so they cannot inflate streaks.
        .filter { moment -> moment.day <= today }
    val activeDays = moments.mapTo(HashSet()) { moment -> moment.day }
    recorded.days.filterTo(activeDays) { day -> day <= today }
    val lateNights = moments.mapNotNullTo(HashSet()) { moment -> moment.lateNight }
    recorded.lateNights.filterTo(lateNights) { night -> night <= today }

    var bestDays = 0
    activeDays.forEach { day ->
        if (day - 1L !in activeDays) bestDays = maxOf(bestDays, activeDays.daysInARowUntil(day, step = 1L))
    }
    return ProfileWatchStreak(
        // Nothing watched yet today does not end the streak, the day is not over.
        currentDays = activeDays.daysInARowUntil(if (today in activeDays) today else today - 1L, step = -1L),
        bestDays = bestDays,
        lateNights = lateNights.size,
    )
}

/** How many days in a row are in this set, going from [start] in the direction of [step]. */
private fun Set<Long>.daysInARowUntil(start: Long, step: Long): Int {
    var day = start
    var count = 0
    while (day in this) {
        count += 1
        day += step
    }
    return count
}

/** The most episodes watched in one weekend, each counted once. A weekend ends when the Sunday night does. */
internal fun profileBestWeekendEpisodes(
    episodes: List<Pair<String, Long>>,
    nowEpochMs: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Int {
    val byWeekend = HashMap<Long, MutableSet<String>>()
    episodes.forEach { (key, watchedAt) ->
        if (watchedAt !in 1L..nowEpochMs) return@forEach
        val moment = profileWatchMoment(watchedAt, timeZone)
        val evening = moment.lateNight ?: moment.day
        val saturday = when (LocalDate.fromEpochDays(evening).dayOfWeek) {
            DayOfWeek.SATURDAY -> evening
            DayOfWeek.SUNDAY -> evening - 1L
            else -> return@forEach
        }
        byWeekend.getOrPut(saturday) { mutableSetOf() } += key
    }
    return byWeekend.values.maxOfOrNull { keys -> keys.size } ?: 0
}

/** From how many decades the movies are. One without a known year does not count. */
internal fun profileDecadeCount(releaseInfos: List<String?>): Int =
    releaseInfos.mapNotNullTo(HashSet()) { info -> info?.profileReleaseYear()?.div(10) }.size

internal fun buildProfileMilestones(
    counts: ProfileBadgeCounts,
    earned: Map<ProfileMilestoneKind, Int> = emptyMap(),
): List<ProfileMilestone> =
    ProfileMilestoneKind.entries
        .map { kind ->
            ProfileMilestone(
                kind = kind,
                current = kind.countIn(counts).coerceAtLeast(0),
                earned = earned[kind] ?: 0,
                genre = counts.topGenre.takeIf { kind == ProfileMilestoneKind.GenreExpert },
            )
        }
        // Earned badges first, and in both groups the ones closest to their next level.
        .sortedWith(
            compareByDescending<ProfileMilestone> { it.unlocked }
                .thenByDescending { it.progress },
        )

/** A movie or an episode that was played to its end. */
internal data class ProfileFinishedTitle(
    val type: String,
    val id: String,
    val finishedAtMs: Long,
    val season: Int? = null,
    val episode: Int? = null,
) {
    fun isSameAs(other: ProfileFinishedTitle): Boolean = copy(finishedAtMs = other.finishedAtMs) == other
}

/** Shorter seasons are over too quickly to be a feat. */
internal const val PROFILE_ONE_SITTING_MIN_EPISODES = 3

private const val TIME_WARP_DECADES = 3

/** The seasons, as type, id and number, with enough episodes finished lately to be a whole one. */
internal fun List<ProfileFinishedTitle>.profileSeasonsToCheck(): Map<Triple<String, String, Int>, Set<Int>> =
    filter { title -> (title.season ?: 0) > 0 && title.episode != null }
        .groupBy(
            keySelector = { title -> Triple(title.type, title.id, title.season ?: 0) },
            valueTransform = { title -> title.episode ?: 0 },
        )
        .mapValues { (_, episodes) -> episodes.toSet() }
        .filterValues { episodes -> episodes.size >= PROFILE_ONE_SITTING_MIN_EPISODES }

internal fun isProfileOneSitting(finished: Set<Int>, wholeSeason: Set<Int>): Boolean =
    wholeSeason.size >= PROFILE_ONE_SITTING_MIN_EPISODES && finished.containsAll(wholeSeason)

internal fun List<ProfileFinishedTitle>.profileMoviesToCheck(): List<ProfileFinishedTitle> =
    filter { title -> title.type.equals("movie", ignoreCase = true) }
        .takeIf { movies -> movies.size >= TIME_WARP_DECADES }
        .orEmpty()

internal fun isProfileTimeWarp(releaseInfos: List<String?>): Boolean =
    profileDecadeCount(releaseInfos) >= TIME_WARP_DECADES

private fun ProfileMilestoneKind.countIn(counts: ProfileBadgeCounts): Int = when (this) {
    ProfileMilestoneKind.Streak -> counts.bestStreakDays
    ProfileMilestoneKind.Marathoner -> counts.episodes
    ProfileMilestoneKind.FilmBuff -> counts.movies
    ProfileMilestoneKind.NightOwl -> counts.lateNights
    ProfileMilestoneKind.Completionist -> counts.completedSeries
    ProfileMilestoneKind.Collector -> counts.savedTitles
    ProfileMilestoneKind.GenreExpert -> counts.topGenreTitles
    ProfileMilestoneKind.Explorer -> counts.genres
    ProfileMilestoneKind.TimeTraveler -> counts.movieDecades
    ProfileMilestoneKind.WeekendBinge -> counts.bestWeekendEpisodes
    ProfileMilestoneKind.WatchTime -> counts.watchedHours
}
