package com.nuvio.app.features.settings

import com.nuvio.app.features.profiles.MAX_PROFILES
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The time of one movie or episode, as far as its progress and the watched history cannot tell it. */
internal data class ProfilePlayedTime(
    /** What it had when its progress was deleted. */
    val keptMs: Long = 0L,
    /** What it had when the player here first opened it. */
    val beforeMs: Long = 0L,
    /** What really played here since then, every time it was watched. Null when it never was. */
    val playedMs: Long? = null,
    /** How much of its progress is in the two above, so that it does not count again. */
    val accountedMs: Long = 0L,
    /** For one that was watched before the player here opened it: its length counts too, beyond this much. */
    val lengthBeyondMs: Long? = null,
    /** Being watched is the work of the player here, so its length is no more than what played. */
    val finishedHere: Boolean = false,
) {
    fun totalMs(progressMs: Long, lengthMs: Long): Long {
        if (playedMs == null) return maxOf(keptMs, progressMs, lengthMs)
        val beforeWithLengthMs = beforeMs + lengthBeyondMs?.let { counted -> lengthMs - counted }.orZero()
        val claimedMs = maxOf(keptMs, progressMs, lengthMs.takeIf { lengthBeyondMs == null && !finishedHere }.orZero())
        val explainedMs = maxOf(accountedMs, lengthMs.takeIf { lengthBeyondMs != null }.orZero())
        return beforeWithLengthMs + playedMs + (claimedMs - explainedMs).orZero()
    }

    /** The player here opens it, with [progressMs] of progress and in the watched history or not. */
    fun opened(progressMs: Long, isWatched: Boolean): ProfilePlayedTime {
        // The first time that is all it has. Later it is what was watched somewhere else in between.
        val newMs = (maxOf(keptMs, progressMs) - accountedMs).orZero()
        val accounted = accountedMs + newMs
        return copy(
            beforeMs = beforeMs + newMs,
            playedMs = playedMs ?: 0L,
            accountedMs = accounted,
            lengthBeyondMs = lengthBeyondMs?.plus(newMs) ?: accounted.takeIf { isWatched && !finishedHere },
        )
    }

    /** The same episode under another id of its title. What it had before is the same time, what played is not. */
    fun mergedWith(other: ProfilePlayedTime): ProfilePlayedTime {
        val kept = maxOf(keptMs, other.keptMs)
        if (playedMs == null) return other.copy(keptMs = kept)
        if (other.playedMs == null) return copy(keptMs = kept)
        return ProfilePlayedTime(
            keptMs = kept,
            beforeMs = maxOf(beforeMs, other.beforeMs),
            playedMs = playedMs + other.playedMs,
            accountedMs = maxOf(accountedMs, other.accountedMs),
            lengthBeyondMs = lengthBeyondMs?.let { own -> other.lengthBeyondMs?.let { minOf(own, it) } },
            finishedHere = finishedHere || other.finishedHere,
        )
    }

    private fun Long?.orZero(): Long = this?.coerceAtLeast(0L) ?: 0L
}

/**
 * How long movies and episodes were really watched. The player adds what it plays, as often as something is watched,
 * and what is deleted from the progress stays here: clearing a title from Continue Watching takes no time away.
 * Kept on this device and per profile, by the key a movie or an episode has everywhere in the profile.
 */
internal object ProfilePlayedTimeRepository {
    private data class Playing(val profileId: Int, val videoId: String, val playerId: Any?)

    private val lock = SynchronizedObject()
    private val _times = MutableStateFlow<Map<Int, Map<String, ProfilePlayedTime>>>(emptyMap())
    val times: StateFlow<Map<Int, Map<String, ProfilePlayedTime>>> = _times.asStateFlow()

    private var playing: Playing? = null
    private var isOpened = false
    private var newMs = 0L

    fun ensureLoaded(profileId: Int) {
        synchronized(lock) { loaded(profileId) }
    }

    /** [ranMs] of a video played, which counts with the next [onProgressSaved]. */
    fun onPlayed(profileId: Int, videoId: String, playerId: Any?, ranMs: Long) {
        synchronized(lock) {
            val current = Playing(profileId, videoId, playerId)
            // A player outside of the app tells everything at once, so it always starts anew.
            if (current != playing || playerId == null) {
                playing = current
                isOpened = false
                newMs = 0L
            }
            newMs += ranMs.coerceAtLeast(0L)
        }
    }

    /**
     * Before the progress of the video that is playing is saved as [entry]. [progressBefore] and [isWatched] tell
     * what is known of it so far, and are asked once every time it is opened.
     */
    fun onProgressSaved(
        profileId: Int,
        videoId: String,
        entry: WatchProgressEntry,
        progressBefore: () -> List<WatchProgressEntry>,
        isWatched: () -> Boolean,
    ) {
        if (!entry.isProfileInsightProgressEntry()) return
        val key = entry.profileActivityKey() ?: return
        val opens = synchronized(lock) {
            if (playing?.let { it.profileId == profileId && it.videoId == videoId } != true) return
            !isOpened
        }
        // Not under the lock, both have locks of their own.
        val knownMs = if (opens) {
            playedDurations(progressBefore().filter { it.profileActivityKey() == key })[key] ?: 0L
        } else {
            0L
        }
        val wasWatched = opens && isWatched()
        synchronized(lock) {
            val current = loaded(profileId)
            val before = current[key] ?: ProfilePlayedTime()
            val opened = if (opens) before.opened(progressMs = knownMs, isWatched = wasWatched) else before
            val updated = opened.copy(
                playedMs = (opened.playedMs ?: 0L) + newMs,
                accountedMs = maxOf(opened.accountedMs, entry.profileTrackedDurationMs()),
                finishedHere = opened.finishedHere || entry.isEffectivelyCompleted,
            )
            isOpened = true
            newMs = 0L
            if (updated != before) store(profileId, current + (key to updated))
        }
    }

    /** Before [entries] are deleted from the progress. */
    fun keep(profileId: Int, entries: Collection<WatchProgressEntry>) {
        val durations = playedDurations(entries.map(WatchProgressEntry::normalizedCompletion))
            .filterValues { durationMs -> durationMs >= SECOND_MS }
        if (durations.isEmpty()) return
        synchronized(lock) {
            val current = loaded(profileId)
            val updated = current + durations.mapValues { (key, durationMs) ->
                val time = current[key] ?: ProfilePlayedTime()
                time.copy(keptMs = maxOf(time.keptMs, durationMs))
            }
            if (updated != current) store(profileId, updated)
        }
    }

    /** [items] are not watched any more. */
    fun forget(profileId: Int, items: Collection<WatchedItem>) {
        val keys = items.mapNotNullTo(HashSet(), WatchedItem::profileActivityKey)
        if (keys.isEmpty()) return
        synchronized(lock) {
            val current = loaded(profileId)
            val updated = current - keys
            if (updated.size != current.size) store(profileId, updated)
        }
    }

    fun removeProfile(profileId: Int) {
        synchronized(lock) {
            stopPlaying()
            _times.value -= profileId
            ProfileWatchRecordStorage.removePlayedTimes(profileId)
        }
    }

    fun clearLocalState() {
        synchronized(lock) {
            stopPlaying()
            _times.value = emptyMap()
            (1..MAX_PROFILES).forEach(ProfileWatchRecordStorage::removePlayedTimes)
        }
    }

    private fun stopPlaying() {
        playing = null
        isOpened = false
        newMs = 0L
    }

    private fun playedDurations(entries: List<WatchProgressEntry>): Map<String, Long> =
        profileProgressDurationByActivityKey(entries.filter(WatchProgressEntry::isProfileInsightProgressEntry))

    private fun loaded(profileId: Int): Map<String, ProfilePlayedTime> =
        _times.value[profileId]
            ?: decodeProfilePlayedTimes(ProfileWatchRecordStorage.loadPlayedTimes(profileId))
                .also { times -> _times.value += profileId to times }

    private fun store(profileId: Int, times: Map<String, ProfilePlayedTime>) {
        _times.value += profileId to times
        ProfileWatchRecordStorage.savePlayedTimes(profileId, encodeProfilePlayedTimes(times))
    }
}

/**
 * The time watched of every movie and episode, on one key per real title. [progressMs] is what their progress says,
 * and [lengthMs] how long the ones in the watched history are.
 */
internal fun profileWatchedTimes(
    progressMs: Map<String, Long>,
    lengthMs: Map<String, Long>,
    playedTimes: Map<String, ProfilePlayedTime>,
    canonicalKeys: Map<String, String>,
): Map<String, Long> {
    val progress = mergeProfileTasteDurations(progressMs, canonicalKeys)
    val lengths = mergeProfileTasteDurations(lengthMs, canonicalKeys)
    val played = HashMap<String, ProfilePlayedTime>()
    playedTimes.forEach { (activityKey, time) ->
        val key = activityKey.profileCanonicalActivityKey(canonicalKeys)
        played[key] = played[key]?.mergedWith(time) ?: time
    }
    val unknown = ProfilePlayedTime()
    return (progress.keys + lengths.keys + played.keys).associateWith { key ->
        (played[key] ?: unknown).totalMs(progressMs = progress[key] ?: 0L, lengthMs = lengths[key] ?: 0L)
    }
}

private const val SECOND_MS = 1_000L
private const val NOT_SET = -1L

private val playedTimesJson = Json { ignoreUnknownKeys = true }

/** Seconds, and every episode under its title, which a long show would otherwise repeat hundreds of times. */
internal fun encodeProfilePlayedTimes(times: Map<String, ProfilePlayedTime>): String =
    playedTimesJson.encodeToString(
        times.entries
            .groupBy { (key, _) -> key.profileTasteTitleKeyOfActivity() }
            .mapValues { (titleKey, episodes) ->
                episodes.associate { (key, time) -> key.removePrefix("$titleKey:") to time.toSeconds() }
            },
    )

internal fun decodeProfilePlayedTimes(payload: String?): Map<String, ProfilePlayedTime> {
    if (payload.isNullOrBlank()) return emptyMap()
    val stored = runCatching { playedTimesJson.decodeFromString<Map<String, Map<String, List<Long>>>>(payload) }
        .getOrDefault(emptyMap())
    return buildMap {
        stored.forEach { (titleKey, episodes) ->
            episodes.forEach { (episode, seconds) -> put("$titleKey:$episode", seconds.toPlayedTime()) }
        }
    }
}

private fun ProfilePlayedTime.toSeconds(): List<Long> =
    if (playedMs == null) {
        listOf(keptMs / SECOND_MS)
    } else {
        listOf(
            keptMs / SECOND_MS,
            beforeMs / SECOND_MS,
            playedMs / SECOND_MS,
            accountedMs / SECOND_MS,
            lengthBeyondMs?.let { it / SECOND_MS } ?: NOT_SET,
            if (finishedHere) 1L else 0L,
        )
    }

private fun List<Long>.toPlayedTime(): ProfilePlayedTime {
    fun at(index: Int): Long? = getOrNull(index)?.takeIf { it >= 0L }
    fun msAt(index: Int): Long = (at(index) ?: 0L) * SECOND_MS
    return ProfilePlayedTime(
        keptMs = msAt(0),
        beforeMs = msAt(1),
        playedMs = at(2)?.let { it * SECOND_MS },
        accountedMs = msAt(3),
        lengthBeyondMs = at(4)?.let { it * SECOND_MS },
        finishedHere = at(5) == 1L,
    )
}
