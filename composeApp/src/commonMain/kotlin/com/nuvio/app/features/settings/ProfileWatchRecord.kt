package com.nuvio.app.features.settings

import com.nuvio.app.features.profiles.MAX_PROFILES
import com.nuvio.app.features.watching.domain.isShortPlaceholderDuration
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlin.time.Instant
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * What the watch history cannot tell afterwards. It keeps one time per title, so going on with a movie
 * the next day would erase the day before, and a badge would be lost with the titles that earned it.
 */
internal data class ProfileWatchRecord(
    /** Days something was played, as days since 1970 in the time zone of that moment. */
    val days: Set<Long> = emptySet(),
    val lateNights: Set<Long> = emptySet(),
    /** What the highest level reached of each badge asked for, which outlives a change to the levels. */
    val badges: Map<ProfileMilestoneKind, Int> = emptyMap(),
    /** What was played to its end within a day of the last one. */
    val finishedLately: List<ProfileFinishedTitle> = emptyList(),
    val secrets: Set<ProfileSecretBadge> = emptySet(),
    /** Found, but not shown yet. */
    val newSecrets: Set<ProfileSecretBadge> = emptySet(),
    val frame: ProfileAvatarFrame? = null,
    val frameShape: ProfileFrameShape = ProfileFrameShape.Wave,
    /** From then on only [days], [lateNights] and [weekendEpisodes] tell what was watched, and not the history. */
    val playedOnlySinceMs: Long? = null,
    val weekendEpisodes: List<ProfileWeekendEpisode> = emptyList(),
) {
    /** Ticking an episode leaves the same time in the history as watching it, which nobody can tell apart later. */
    fun trustsHistoryAt(epochMs: Long): Boolean = playedOnlySinceMs == null || epochMs <= playedOnlySinceMs

    /** Only what brings a badge further. */
    fun counted(): ProfileWatchRecord = ProfileWatchRecord(
        days = days,
        lateNights = lateNights,
        playedOnlySinceMs = playedOnlySinceMs,
        weekendEpisodes = weekendEpisodes.filter(ProfileWeekendEpisode::counts),
    )
}

/** How much of an episode ran in the weekend that began on the day [saturday]. */
internal data class ProfileWeekendEpisode(
    val key: String,
    val saturday: Long,
    val ranMs: Long,
    /** Since at least half of it ran. */
    val counts: Boolean,
)

/** An episode that is playing, with the key the history has for it. */
internal data class ProfilePlayingEpisode(
    val key: String,
    val durationMs: Long,
)

@Serializable
private data class StoredProfileWatchRecord(
    @SerialName("d") val days: List<Long> = emptyList(),
    @SerialName("n") val lateNights: List<Long> = emptyList(),
    @SerialName("b") val badges: Map<String, Int> = emptyMap(),
    @SerialName("f") val finishedLately: List<StoredFinishedTitle> = emptyList(),
    @SerialName("s") val secrets: List<String> = emptyList(),
    @SerialName("u") val newSecrets: List<String> = emptyList(),
    @SerialName("w") val frame: String? = null,
    @SerialName("l") val frameShape: String? = null,
    @SerialName("v") val version: Int = 0,
    @SerialName("p") val playedOnlySinceMs: Long? = null,
    @SerialName("e") val weekendEpisodes: List<StoredWeekendEpisode> = emptyList(),
)

@Serializable
private data class StoredWeekendEpisode(
    @SerialName("k") val key: String,
    @SerialName("s") val saturday: Long,
    @SerialName("r") val ranMs: Long,
    @SerialName("c") val counts: Boolean = false,
)

@Serializable
private data class StoredFinishedTitle(
    @SerialName("t") val type: String,
    @SerialName("i") val id: String,
    @SerialName("a") val finishedAtMs: Long,
    @SerialName("s") val season: Int? = null,
    @SerialName("e") val episode: Int? = null,
)

private const val SECRET_FRAME = "Secret"

/** Before this version the streak badge went by the longest streak ever, and not by the one shown on the picture. */
private const val RECORD_VERSION_CURRENT_STREAK = 1

private val watchRecordJson = Json { ignoreUnknownKeys = true }

/** Stands for a level that was shown as reached and has to be earned again. */
private const val TAKEN_BACK = 0

internal fun encodeProfileWatchRecord(record: ProfileWatchRecord): String =
    watchRecordJson.encodeToString(
        StoredProfileWatchRecord(
            days = record.days.sorted(),
            lateNights = record.lateNights.sorted(),
            badges = record.badges.mapKeys { (kind, _) -> kind.name },
            finishedLately = record.finishedLately.map { title ->
                StoredFinishedTitle(title.type, title.id, title.finishedAtMs, title.season, title.episode)
            },
            secrets = record.secrets.map { secret -> secret.name },
            newSecrets = record.newSecrets.map { secret -> secret.name },
            frame = when (val frame = record.frame) {
                is ProfileAvatarFrame.Badge -> frame.kind.name
                ProfileAvatarFrame.Secret -> SECRET_FRAME
                null -> null
            },
            frameShape = record.frameShape.name,
            version = RECORD_VERSION_CURRENT_STREAK,
            playedOnlySinceMs = record.playedOnlySinceMs,
            weekendEpisodes = record.weekendEpisodes.map { episode ->
                StoredWeekendEpisode(episode.key, episode.saturday, episode.ranMs, episode.counts)
            },
        ),
    )

internal fun decodeProfileWatchRecord(payload: String?): ProfileWatchRecord {
    if (payload.isNullOrBlank()) return ProfileWatchRecord()
    val stored = runCatching { watchRecordJson.decodeFromString<StoredProfileWatchRecord>(payload) }
        .getOrNull()
        ?: return ProfileWatchRecord()
    return ProfileWatchRecord(
        days = stored.days.toSet(),
        lateNights = stored.lateNights.toSet(),
        badges = ProfileMilestoneKind.entries
            .mapNotNull { kind -> stored.badges[kind.name]?.let { level -> kind to level } }
            .toMap()
            .let { badges ->
                val countsLongestStreak = stored.version < RECORD_VERSION_CURRENT_STREAK
                if (countsLongestStreak && ProfileMilestoneKind.Streak in badges) {
                    badges + (ProfileMilestoneKind.Streak to TAKEN_BACK)
                } else {
                    badges
                }
            },
        finishedLately = stored.finishedLately.map { title ->
            ProfileFinishedTitle(title.type, title.id, title.finishedAtMs, title.season, title.episode)
        },
        secrets = stored.secrets.toSecretBadges(),
        newSecrets = stored.newSecrets.toSecretBadges(),
        frame = if (stored.frame == SECRET_FRAME) {
            ProfileAvatarFrame.Secret
        } else {
            ProfileMilestoneKind.entries
                .firstOrNull { kind -> kind.name == stored.frame }
                ?.let(ProfileAvatarFrame::Badge)
        },
        frameShape = ProfileFrameShape.entries.firstOrNull { shape -> shape.name == stored.frameShape }
            ?: ProfileFrameShape.Wave,
        playedOnlySinceMs = stored.playedOnlySinceMs,
        weekendEpisodes = stored.weekendEpisodes.map { episode ->
            ProfileWeekendEpisode(episode.key, episode.saturday, episode.ranMs, episode.counts)
        },
    )
}

private fun List<String>.toSecretBadges(): Set<ProfileSecretBadge> =
    ProfileSecretBadge.entries.filterTo(LinkedHashSet()) { secret -> secret.name in this }

/** Playing this long makes it a day something was watched. Opening a title to look at it does not. */
internal const val PROFILE_WATCH_DAY_MIN_MS = 5L * 60_000L

/** Progress is reported every minute while playing. A longer gap was a pause, and a jump after it is no watching. */
private const val WATCH_SAMPLE_MAX_MS = 90_000L

private const val CLOCK_STEP_MS = 1_000L

/** The next episode can take a while to start. Longer than this and it was not one evening. */
private const val WATCH_BREAK_MAX_MS = 15L * 60_000L

/** What belongs to one day of watching, which may well go past midnight. */
private const val FINISHED_LATELY_MS = 24L * 60L * 60_000L

private const val SUNRISE_HOUR = 5

/** Some players do not tell how long an episode is. */
private const val UNKNOWN_EPISODE_MS = 20L * 60_000L

/** The levels of a weekend are kept as soon as the app counts them, so a few weekends are more than enough. */
private const val WEEKENDS_KEPT_DAYS = 28L

/** Adds up the time really played from the positions the player reports. */
internal class ProfilePlaybackMeter {
    private data class Playing(val profileId: Int, val videoId: String, val playerId: Any?)

    private var playing: Playing? = null
    private var moment: ProfileWatchMoment? = null
    private var positionMs = 0L
    private var reportedAtMs = 0L
    private var dayPlayedMs = 0L
    private var nightPlayedMs = 0L
    private var partPlayedMs = 0L
    private var spareMs = 0L

    /** How far the title went since the report before. Skipping ahead is not part of it, playing it faster is. */
    var ranMs = 0L
        private set

    val playedEnoughOfTheNight: Boolean
        get() = nightPlayedMs >= PROFILE_WATCH_DAY_MIN_MS

    /** Since the night began or ended, or the day did. */
    val playedEnoughOfThisPart: Boolean
        get() = partPlayedMs >= PROFILE_WATCH_DAY_MIN_MS

    /** When something was last playing before the night was over. */
    var nightPlayedAtMs = 0L
        private set

    /** Whether the year turned while it was playing. */
    var sawTheYearTurn = false
        private set

    /**
     * Whether enough was played today by now. The player in the app says which one it is with [playerId], and
     * reports every skip on its own. One that was not reported for long then went on playing out of sight.
     */
    fun report(
        profileId: Int,
        videoId: String,
        positionMs: Long,
        nowEpochMs: Long,
        moment: ProfileWatchMoment,
        speed: Float = 1f,
        playerId: Any? = null,
    ): Boolean {
        val current = Playing(profileId, videoId, playerId)
        val before = this.moment
        if (playing?.profileId != profileId) {
            dayPlayedMs = 0L
            nightPlayedMs = 0L
            nightPlayedAtMs = 0L
        }
        if (moment.day != before?.day) dayPlayedMs = 0L
        if (moment.lateNight != before?.lateNight) nightPlayedMs = 0L
        if (moment != before || playing?.profileId != profileId) partPlayedMs = 0L
        val movedMs = if (current == playing) positionMs - this.positionMs else 0L
        val passedMs = nowEpochMs - reportedAtMs
        val shortlyMs = minOf(passedMs, WATCH_SAMPLE_MAX_MS)
        // Nobody knows how much of a long time was before midnight.
        val sample = minOf(movedMs, if (playerId != null && moment == before) passedMs else shortlyMs).coerceAtLeast(0L)
        val couldRunMs = ((if (playerId != null) passedMs else shortlyMs) * speed.coerceAtLeast(1f).toDouble()).toLong() +
            if (current == playing) spareMs else 0L
        ranMs = minOf(movedMs, couldRunMs).coerceAtLeast(0L)
        // The clock of the iPhone only knows whole seconds, so a report can be a little early for how far it went.
        spareMs = (couldRunMs - ranMs).coerceIn(0L, CLOCK_STEP_MS)
        if (sample > 0L && moment.lateNight != null) nightPlayedAtMs = nowEpochMs
        sawTheYearTurn = sample > 0L &&
            nowEpochMs - reportedAtMs <= WATCH_BREAK_MAX_MS &&
            before != null &&
            LocalDate.fromEpochDays(before.day).year < LocalDate.fromEpochDays(moment.day).year
        dayPlayedMs += sample
        if (moment.lateNight != null) nightPlayedMs += sample
        partPlayedMs += sample
        playing = current
        this.moment = moment
        this.positionMs = positionMs
        reportedAtMs = nowEpochMs
        return dayPlayedMs >= PROFILE_WATCH_DAY_MIN_MS
    }

    fun reset() {
        playing = null
        moment = null
        dayPlayedMs = 0L
        nightPlayedMs = 0L
        partPlayedMs = 0L
        spareMs = 0L
        ranMs = 0L
        nightPlayedAtMs = 0L
        sawTheYearTurn = false
    }
}

/** Kept on this device and per profile. */
internal object ProfileWatchRecordRepository {
    private val lock = SynchronizedObject()
    private val meter = ProfilePlaybackMeter()
    private val _records = MutableStateFlow<Map<Int, ProfileWatchRecord>>(emptyMap())
    val records: StateFlow<Map<Int, ProfileWatchRecord>> = _records.asStateFlow()

    fun ensureLoaded(profileId: Int) {
        synchronized(lock) { loaded(profileId) }
    }

    /** Returns how far the video played since the report before. */
    fun onPlaybackProgress(
        profileId: Int,
        videoId: String,
        positionMs: Long,
        nowEpochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        speed: Float = 1f,
        episode: ProfilePlayingEpisode? = null,
        playerId: Any? = null,
    ): Long =
        synchronized(lock) {
            val moment = profileWatchMoment(nowEpochMs, timeZone)
            val watchedToday = meter.report(profileId, videoId, positionMs, nowEpochMs, moment, speed, playerId)
            val stayedUp = meter.playedEnoughOfThisPart &&
                Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).hour == SUNRISE_HOUR &&
                nowEpochMs - meter.nightPlayedAtMs <= WATCH_BREAK_MAX_MS
            record(
                profileId = profileId,
                day = moment.day.takeIf { watchedToday },
                lateNight = moment.lateNight.takeIf { meter.playedEnoughOfTheNight },
            )
            episode?.let { recordRun(profileId, it, meter.ranMs, moment) }
            if (stayedUp) find(profileId, ProfileSecretBadge.Sunrise)
            if (meter.sawTheYearTurn) find(profileId, ProfileSecretBadge.HappyNewYear)
            meter.ranMs
        }

    /** Keeps what was finished within a day, for the badges that take more than one title. */
    fun recordFinished(profileId: Int, title: ProfileFinishedTitle) {
        synchronized(lock) {
            val current = loaded(profileId)
            val lately = current.finishedLately.filter { earlier ->
                title.finishedAtMs - earlier.finishedAtMs < FINISHED_LATELY_MS
            }
            // The end is reported again and again while the credits run.
            if (lately.none(title::isSameAs)) store(profileId, current.copy(finishedLately = lately + title))
        }
    }

    fun findSecret(profileId: Int, secret: ProfileSecretBadge) {
        synchronized(lock) { find(profileId, secret) }
    }

    fun secretShown(profileId: Int, secret: ProfileSecretBadge) {
        synchronized(lock) {
            val current = loaded(profileId)
            if (secret in current.newSecrets) store(profileId, current.copy(newSecrets = current.newSecrets - secret))
        }
    }

    fun wearFrame(profileId: Int, frame: ProfileAvatarFrame?) {
        synchronized(lock) {
            val current = loaded(profileId)
            if (current.frame != frame) store(profileId, current.copy(frame = frame))
        }
    }

    fun shapeFrame(profileId: Int, shape: ProfileFrameShape) {
        synchronized(lock) {
            val current = loaded(profileId)
            if (current.frameShape != shape) store(profileId, current.copy(frameShape = shape))
        }
    }

    /** For a player that only tells how far it got once it is closed. */
    fun recordWatched(
        profileId: Int,
        playedMs: Long,
        nowEpochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
        episode: ProfilePlayingEpisode? = null,
    ) {
        synchronized(lock) {
            val moment = profileWatchMoment(nowEpochMs, timeZone)
            if (playedMs >= PROFILE_WATCH_DAY_MIN_MS) record(profileId, moment.day, moment.lateNight)
            episode?.let { recordRun(profileId, it, playedMs, moment) }
        }
    }

    /**
     * Keeps the days the history has from before only playing counted. Marking a whole show gives all its
     * episodes a new date, and the days they were watched on would be gone with the old ones.
     */
    fun keepHistory(
        profileId: Int,
        activityTimestampsMs: Iterable<Long>,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ) {
        synchronized(lock) {
            val current = loaded(profileId)
            val moments = activityTimestampsMs
                .filter { epochMs -> epochMs > 0L && current.trustsHistoryAt(epochMs) }
                .map { epochMs -> profileWatchMoment(epochMs, timeZone) }
            val updated = current.copy(
                days = current.days + moments.map(ProfileWatchMoment::day),
                lateNights = current.lateNights + moments.mapNotNull(ProfileWatchMoment::lateNight),
            )
            if (updated != current) store(profileId, updated)
        }
    }

    /** Keeps the levels reached, which only ever go up, and tells which badges got a new one. */
    fun rememberBadges(profileId: Int, milestones: List<ProfileMilestone>): Set<ProfileMilestoneKind> =
        synchronized(lock) {
            val current = loaded(profileId)
            val raised = milestones
                .filter(ProfileMilestone::unlocked)
                .associate { milestone -> milestone.kind to milestone.kind.levels[milestone.reachedLevels - 1] }
                .filter { (kind, level) -> level > (current.badges[kind] ?: 0) }
            if (raised.isNotEmpty()) store(profileId, current.copy(badges = current.badges + raised))
            // One that was taken back has been celebrated already.
            raised.keys.filterTo(LinkedHashSet()) { kind -> current.badges[kind] != TAKEN_BACK }
        }

    fun removeProfile(profileId: Int) {
        synchronized(lock) {
            meter.reset()
            _records.value -= profileId
            ProfileWatchRecordStorage.removePayload(profileId)
        }
    }

    fun clearLocalState() {
        synchronized(lock) {
            meter.reset()
            _records.value = emptyMap()
            (1..MAX_PROFILES).forEach(ProfileWatchRecordStorage::removePayload)
        }
    }

    private fun record(profileId: Int, day: Long?, lateNight: Long?) {
        val current = loaded(profileId)
        val updated = current.copy(
            days = current.days + listOfNotNull(day),
            lateNights = current.lateNights + listOfNotNull(lateNight),
        )
        if (updated != current) store(profileId, updated)
    }

    private fun recordRun(profileId: Int, episode: ProfilePlayingEpisode, ranMs: Long, moment: ProfileWatchMoment) {
        val saturday = moment.weekend() ?: return
        if (ranMs <= 0L || isShortPlaceholderDuration(episode.durationMs)) return
        val current = loaded(profileId)
        val before = current.weekendEpisodes.find { it.key == episode.key && it.saturday == saturday }
        if (before?.counts == true) return
        val allMs = (before?.ranMs ?: 0L) + ranMs
        val durationMs = episode.durationMs.takeIf { it > 0L } ?: UNKNOWN_EPISODE_MS
        val updated = ProfileWeekendEpisode(
            key = episode.key,
            saturday = saturday,
            ranMs = allMs,
            counts = allMs * 2 >= durationMs,
        )
        val others = current.weekendEpisodes.filter { it != before && saturday - it.saturday <= WEEKENDS_KEPT_DAYS }
        store(profileId, current.copy(weekendEpisodes = others + updated))
    }

    private fun find(profileId: Int, secret: ProfileSecretBadge) {
        val current = loaded(profileId)
        if (secret in current.secrets) return
        store(
            profileId,
            current.copy(secrets = current.secrets + secret, newSecrets = current.newSecrets + secret),
        )
    }

    private fun loaded(profileId: Int): ProfileWatchRecord {
        _records.value[profileId]?.let { return it }
        val record = decodeProfileWatchRecord(ProfileWatchRecordStorage.loadPayload(profileId))
        if (record.playedOnlySinceMs != null) {
            _records.value += profileId to record
            return record
        }
        // What was watched before this was kept is only in the history, so up to now that counts.
        return record.copy(playedOnlySinceMs = WatchProgressClock.nowEpochMs())
            .also { started -> store(profileId, started) }
    }

    private fun store(profileId: Int, record: ProfileWatchRecord) {
        _records.value += profileId to record
        ProfileWatchRecordStorage.savePayload(profileId, encodeProfileWatchRecord(record))
    }
}

/** A new profile can get the number of a removed one and must not inherit anything from it. */
internal fun removeProfileHighlights(profileId: Int) {
    ProfilePinnedFavoritesRepository.removeProfile(profileId)
    ProfileWatchRecordRepository.removeProfile(profileId)
    ProfilePlayedTimeRepository.removeProfile(profileId)
    ProfileLevelUps.clear()
    clearProfileInsightsSnapshot()
}

internal fun clearProfileHighlights() {
    ProfilePinnedFavoritesRepository.clearLocalState()
    ProfileWatchRecordRepository.clearLocalState()
    ProfilePlayedTimeRepository.clearLocalState()
    ProfileLevelUps.clear()
    clearProfileInsightsSnapshot()
}
