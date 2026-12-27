package com.nuvio.app.features.settings

import com.nuvio.app.features.profiles.MAX_PROFILES
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.TimeZone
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
)

@Serializable
private data class StoredProfileWatchRecord(
    @SerialName("d") val days: List<Long> = emptyList(),
    @SerialName("n") val lateNights: List<Long> = emptyList(),
    @SerialName("b") val badges: Map<String, Int> = emptyMap(),
)

private val watchRecordJson = Json { ignoreUnknownKeys = true }

internal fun encodeProfileWatchRecord(record: ProfileWatchRecord): String =
    watchRecordJson.encodeToString(
        StoredProfileWatchRecord(
            days = record.days.sorted(),
            lateNights = record.lateNights.sorted(),
            badges = record.badges.mapKeys { (kind, _) -> kind.name },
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
            .toMap(),
    )
}

/** Playing this long makes it a day something was watched. Opening a title to look at it does not. */
internal const val PROFILE_WATCH_DAY_MIN_MS = 5L * 60_000L

/** Progress is reported every minute while playing. A longer gap was a pause, and a jump after it is no watching. */
private const val WATCH_SAMPLE_MAX_MS = 90_000L

/** Adds up the time really played from the positions the player reports. */
internal class ProfilePlaybackMeter {
    private var playing: Pair<Int, String>? = null
    private var moment: ProfileWatchMoment? = null
    private var positionMs = 0L
    private var reportedAtMs = 0L
    private var playedMs = 0L

    /** Whether enough was played by now, today and in this part of the night. */
    fun report(
        profileId: Int,
        videoId: String,
        positionMs: Long,
        nowEpochMs: Long,
        moment: ProfileWatchMoment,
    ): Boolean {
        val current = profileId to videoId
        if (moment != this.moment) playedMs = 0L
        if (current == playing) {
            playedMs += minOf(
                positionMs - this.positionMs,
                nowEpochMs - reportedAtMs,
                WATCH_SAMPLE_MAX_MS,
            ).coerceAtLeast(0L)
        } else if (playing?.first != profileId) {
            playedMs = 0L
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
            if (watched || isCompleted) record(profileId, moment)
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
            raised.keys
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
    clearProfileInsightsSnapshot()
}

internal fun clearProfileHighlights() {
    ProfilePinnedFavoritesRepository.clearLocalState()
    ProfileWatchRecordRepository.clearLocalState()
    clearProfileInsightsSnapshot()
}
