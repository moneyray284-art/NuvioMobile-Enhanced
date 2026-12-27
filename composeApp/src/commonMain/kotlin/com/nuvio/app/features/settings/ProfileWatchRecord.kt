package com.nuvio.app.features.settings

import com.nuvio.app.features.profiles.MAX_PROFILES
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
    @SerialName("v") val version: Int = 0,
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
            version = RECORD_VERSION_CURRENT_STREAK,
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
    )
}

private fun List<String>.toSecretBadges(): Set<ProfileSecretBadge> =
    ProfileSecretBadge.entries.filterTo(LinkedHashSet()) { secret -> secret.name in this }

/** Playing this long makes it a day something was watched. Opening a title to look at it does not. */
internal const val PROFILE_WATCH_DAY_MIN_MS = 5L * 60_000L

/** Progress is reported every minute while playing. A longer gap was a pause, and a jump after it is no watching. */
private const val WATCH_SAMPLE_MAX_MS = 90_000L

/** The next episode can take a while to start. Longer than this and it was not one evening. */
private const val WATCH_BREAK_MAX_MS = 15L * 60_000L

/** What belongs to one day of watching, which may well go past midnight. */
private const val FINISHED_LATELY_MS = 24L * 60L * 60_000L

private const val SUNRISE_HOUR = 5

/** Adds up the time really played from the positions the player reports. */
internal class ProfilePlaybackMeter {
    private var playing: Pair<Int, String>? = null
    private var moment: ProfileWatchMoment? = null
    private var positionMs = 0L
    private var reportedAtMs = 0L
    private var playedMs = 0L

    /** When something was last playing before the night was over. */
    var nightPlayedAtMs = 0L
        private set

    /** Whether the year turned while it was playing. */
    var sawTheYearTurn = false
        private set

    /** Whether enough was played by now, today and in this part of the night. */
    fun report(
        profileId: Int,
        videoId: String,
        positionMs: Long,
        nowEpochMs: Long,
        moment: ProfileWatchMoment,
    ): Boolean {
        val current = profileId to videoId
        val before = this.moment
        if (moment != before) playedMs = 0L
        val sample = if (current == playing) {
            minOf(positionMs - this.positionMs, nowEpochMs - reportedAtMs, WATCH_SAMPLE_MAX_MS).coerceAtLeast(0L)
        } else {
            0L
        }
        if (sample > 0L && moment.lateNight != null) nightPlayedAtMs = nowEpochMs
        sawTheYearTurn = sample > 0L &&
            nowEpochMs - reportedAtMs <= WATCH_BREAK_MAX_MS &&
            before != null &&
            LocalDate.fromEpochDays(before.day).year < LocalDate.fromEpochDays(moment.day).year
        if (current == playing) {
            playedMs += sample
        } else if (playing?.first != profileId) {
            playedMs = 0L
            nightPlayedAtMs = 0L
        }
        playing = current
        this.moment = moment
        this.positionMs = positionMs
        reportedAtMs = nowEpochMs
        return playedMs >= PROFILE_WATCH_DAY_MIN_MS
    }

    fun reset() {
        playing = null
        moment = null
        playedMs = 0L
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

    fun onPlaybackProgress(
        profileId: Int,
        videoId: String,
        positionMs: Long,
        isCompleted: Boolean,
        nowEpochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ) {
        synchronized(lock) {
            val moment = profileWatchMoment(nowEpochMs, timeZone)
            val watched = meter.report(profileId, videoId, positionMs, nowEpochMs, moment)
            val stayedUp = watched &&
                Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).hour == SUNRISE_HOUR &&
                nowEpochMs - meter.nightPlayedAtMs <= WATCH_BREAK_MAX_MS
            if (watched || isCompleted) record(profileId, moment)
            if (stayedUp) find(profileId, ProfileSecretBadge.Sunrise)
            if (meter.sawTheYearTurn) find(profileId, ProfileSecretBadge.HappyNewYear)
        }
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

    /** For a player that only tells how far it got once it is closed. */
    fun recordWatched(
        profileId: Int,
        nowEpochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ) {
        synchronized(lock) { record(profileId, profileWatchMoment(nowEpochMs, timeZone)) }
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

    private fun record(profileId: Int, moment: ProfileWatchMoment) {
        val current = loaded(profileId)
        val updated = current.copy(
            days = current.days + moment.day,
            lateNights = moment.lateNight?.let { night -> current.lateNights + night } ?: current.lateNights,
        )
        if (updated != current) store(profileId, updated)
    }

    private fun find(profileId: Int, secret: ProfileSecretBadge) {
        val current = loaded(profileId)
        if (secret in current.secrets) return
        store(
            profileId,
            current.copy(secrets = current.secrets + secret, newSecrets = current.newSecrets + secret),
        )
    }

    private fun loaded(profileId: Int): ProfileWatchRecord =
        _records.value[profileId]
            ?: decodeProfileWatchRecord(ProfileWatchRecordStorage.loadPayload(profileId))
                .also { record -> _records.value += profileId to record }

    private fun store(profileId: Int, record: ProfileWatchRecord) {
        _records.value += profileId to record
        ProfileWatchRecordStorage.savePayload(profileId, encodeProfileWatchRecord(record))
    }
}

/** A new profile can get the number of a removed one and must not inherit anything from it. */
internal fun removeProfileHighlights(profileId: Int) {
    ProfilePinnedFavoritesRepository.removeProfile(profileId)
    ProfileWatchRecordRepository.removeProfile(profileId)
    ProfileLevelUps.clear()
    clearProfileInsightsSnapshot()
}

internal fun clearProfileHighlights() {
    ProfilePinnedFavoritesRepository.clearLocalState()
    ProfileWatchRecordRepository.clearLocalState()
    ProfileLevelUps.clear()
    clearProfileInsightsSnapshot()
}
