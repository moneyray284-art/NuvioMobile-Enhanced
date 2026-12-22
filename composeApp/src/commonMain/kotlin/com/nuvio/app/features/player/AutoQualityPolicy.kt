package com.nuvio.app.features.player

/** What the player reports at one moment, in the terms [AutoQualityPolicy] decides on. */
internal data class AutoQualitySample(
    val nowMs: Long,
    /** The stream is still being opened: nothing has played yet. */
    val isOpening: Boolean,
    /** The stream is open but playback waits for data. */
    val isStalled: Boolean,
    val isPaused: Boolean,
    val positionMs: Long,
    /** Timestamp up to which the stream is downloaded. */
    val bufferedPositionMs: Long,
)

/**
 * Picks the quality of a live stream for a player that cannot change it by itself. mpv opens one
 * variant of an HLS stream and stays on it, so a connection slower than that variant stalls for as
 * long as the stream runs.
 *
 * The connection is measured by how much media arrives while a download is under way. A live stream
 * waits for each new segment, so the plain average is never above real time and says nothing about
 * room for a better quality. Every change reopens the stream for a moment, so the policy goes down
 * only when the current quality cannot keep up, and up only with clear room.
 *
 * [bandwidths] are the variants' bitrates in ascending order.
 */
internal class AutoQualityPolicy(
    private val bandwidths: List<Long>,
    startIndex: Int,
    private var raiseHoldMs: Long = RAISE_HOLD_MS,
) {
    var index: Int = startIndex.coerceIn(bandwidths.indices)
        private set

    private class Progress(val atMs: Long, val bufferedMs: Long)

    private val history = ArrayDeque<Progress>()
    private var openingSinceMs: Long? = null
    private var stalledSinceMs: Long? = null
    private var stopCounted = false
    private val stops = ArrayDeque<Long>()
    private var lastTroubleAtMs: Long? = null
    private var switchedAtMs: Long? = null
    private var lastRaiseAtMs: Long? = null
    private var slowOpeningHandled = false

    /** Takes in [sample] and returns the variant to change to, or null to stay on this one. */
    fun onSample(sample: AutoQualitySample): Int? {
        val now = sample.nowMs
        // Right after a change the player still reports the stream it is leaving.
        switchedAtMs?.let { if (now - it < SETTLE_MS) return null }

        if (sample.isOpening) {
            resetMeasurement()
            val since = openingSinceMs ?: now.also { openingSinceMs = it }
            if (!slowOpeningHandled && index > 0 && now - since >= SLOW_OPENING_MS) {
                slowOpeningHandled = true
                return change(to = 0, now = now)
            }
            return null
        }
        openingSinceMs = null
        if (sample.isPaused) {
            resetMeasurement()
            return null
        }

        val previous = history.lastOrNull()
        if (previous != null && (
                sample.bufferedPositionMs < previous.bufferedMs - TIMELINE_JUMP_MS ||
                    now - previous.atMs > SAMPLE_GAP_MS
                )
        ) {
            resetMeasurement()
        }
        // mpv's timestamp goes back and forth by about 100 ms while nothing arrives. Only what goes
        // beyond the furthest point counts, or a waiting stream looks like a slow download.
        val bufferedMs = maxOf(sample.bufferedPositionMs, history.lastOrNull()?.bufferedMs ?: sample.bufferedPositionMs)
        history.addLast(Progress(now, bufferedMs))
        while (now - history.first().atMs > WINDOW_MS) history.removeFirst()

        val stalledSince = if (sample.isStalled) {
            lastTroubleAtMs = now
            stalledSinceMs ?: now.also { stalledSinceMs = it }
        } else {
            stalledSinceMs = null
            null
        }
        if (stalledSince == null) {
            stopCounted = false
        } else if (!stopCounted && now - stalledSince >= STALL_MS) {
            stopCounted = true
            stops.addLast(now)
        }
        while (stops.isNotEmpty() && now - stops.first() > REPEATED_STOPS_WINDOW_MS) stops.removeFirst()
        return lowerIfTooSlow(sample, stalledSince) ?: lowerIfItKeepsStopping(now) ?: raiseIfRoom(sample)
    }

    private fun lowerIfTooSlow(sample: AutoQualitySample, stalledSince: Long?): Int? {
        if (index == 0) return null
        val now = sample.nowMs
        val aheadMs = sample.bufferedPositionMs - sample.positionMs
        val stalledLong = stalledSince != null && now - stalledSince >= STALL_MS
        if (!stalledLong && aheadMs >= LOW_BUFFER_MS) return null
        val rate = arrivalRate(now) ?: return null
        // The stream arrives in real time: the wait is for the broadcast, not for the connection.
        if (rate >= KEEPS_UP_RATE) return null
        // Segments that come late but download fast are held up at the source. A slow connection is
        // busy downloading most of the time.
        val recent = downloads(sinceMs = now - LOWER_WINDOW_MS)
        if (recent.activeMs < LOWER_MIN_DOWNLOAD_MS || recent.rate >= FAST_DOWNLOAD_RATE) return null

        val affordable = bandwidths[index] * rate * LOWER_MARGIN
        return lower(to = (index - 1 downTo 0).firstOrNull { bandwidths[it] <= affordable } ?: 0, now = now)
    }

    /**
     * The player waits longer with every stop. When that does not help, the source is unreliable or
     * the connection comes and goes, and neither can be measured: a step down is worth a try.
     */
    private fun lowerIfItKeepsStopping(now: Long): Int? =
        if (index > 0 && stops.size >= REPEATED_STOPS) lower(to = index - 1, now = now) else null

    private fun lower(to: Int, now: Long): Int {
        val raisedAt = lastRaiseAtMs
        if (raisedAt != null && now - raisedAt <= FAILED_RAISE_MS) {
            raiseHoldMs = (raiseHoldMs * 2).coerceAtMost(RAISE_HOLD_MAX_MS)
        }
        lastRaiseAtMs = null
        return change(to = to, now = now)
    }

    private fun raiseIfRoom(sample: AutoQualitySample): Int? {
        if (index == bandwidths.lastIndex) return null
        val now = sample.nowMs
        switchedAtMs?.let { if (now - it < raiseHoldMs) return null }
        lastTroubleAtMs?.let { if (now - it < raiseHoldMs) return null }
        if (now - history.first().atMs < RAISE_MIN_SPAN_MS) return null
        val affordable = bandwidths[index] * downloads().rate / RAISE_MARGIN
        val target = (bandwidths.lastIndex downTo index + 1).firstOrNull { bandwidths[it] <= affordable } ?: return null
        lastRaiseAtMs = now
        return change(to = target, now = now)
    }

    /**
     * Seconds of media received per second lately. Null when too little is known, and when nothing
     * arrives at all: the connection or the server is gone then, and reopening the stream would
     * turn a wait into an error. Such gaps are left out, so the end of one is not taken for a slow
     * connection.
     */
    private fun arrivalRate(now: Long): Double? {
        val recent = history.filter { now - it.atMs <= LOWER_WINDOW_MS }
        var countedMs = 0L
        var gainedMs = 0L
        var idleMs = 0L
        for (at in 1..recent.lastIndex) {
            val elapsedMs = recent[at].atMs - recent[at - 1].atMs
            val gained = recent[at].bufferedMs - recent[at - 1].bufferedMs
            if (gained <= 0L) {
                idleMs += elapsedMs
                continue
            }
            if (idleMs < OUTAGE_MS) countedMs += idleMs
            countedMs += elapsedMs
            gainedMs += gained
            idleMs = 0L
        }
        if (idleMs >= OUTAGE_MS) return null
        countedMs += idleMs
        return if (countedMs >= LOWER_MIN_SPAN_MS) gainedMs.toDouble() / countedMs else null
    }

    /** The time spent downloading, and the seconds of media received per second of it. */
    private class Downloads(val activeMs: Long, val rate: Double)

    /**
     * The downloads since [sinceMs]. A pause of a single sample inside a download counts as
     * downloading, so an unevenly reported download is not taken for a fast one.
     */
    private fun downloads(sinceMs: Long = 0L): Downloads {
        val history = history.filter { it.atMs >= sinceMs }
        var activeMs = 0L
        var gainedMs = 0L
        var idleMs = 0L
        var idleSamples = 0
        var hasDownloaded = false
        for (at in 1..history.lastIndex) {
            val elapsedMs = history[at].atMs - history[at - 1].atMs
            val gained = history[at].bufferedMs - history[at - 1].bufferedMs
            if (gained <= 0L) {
                idleMs += elapsedMs
                idleSamples += 1
                continue
            }
            if (hasDownloaded && idleSamples <= 1) activeMs += idleMs
            activeMs += elapsedMs
            gainedMs += gained
            idleMs = 0L
            idleSamples = 0
            hasDownloaded = true
        }
        return Downloads(activeMs, if (activeMs > 0L) gainedMs.toDouble() / activeMs else 0.0)
    }

    private fun change(to: Int, now: Long): Int {
        index = to
        switchedAtMs = now
        openingSinceMs = null
        stops.clear()
        resetMeasurement()
        return to
    }

    private fun resetMeasurement() {
        history.clear()
        stalledSinceMs = null
        stopCounted = false
    }

    internal companion object {
        /** How long after a change the player's reports are ignored. */
        const val SETTLE_MS = 1_500L

        /** A stream still opening after this long is retried once in the lowest quality. */
        const val SLOW_OPENING_MS = 8_000L

        const val WINDOW_MS = 24_000L
        const val SAMPLE_GAP_MS = 2_000L
        const val TIMELINE_JUMP_MS = 500L

        const val LOWER_WINDOW_MS = 10_000L
        const val LOWER_MIN_SPAN_MS = 6_000L
        const val STALL_MS = 1_000L

        const val REPEATED_STOPS = 3
        const val REPEATED_STOPS_WINDOW_MS = 120_000L

        /** Without any new data for this long, the stream is not slow but interrupted. */
        const val OUTAGE_MS = 3_000L
        const val LOW_BUFFER_MS = 4_000L
        const val KEEPS_UP_RATE = 0.9
        const val LOWER_MARGIN = 0.85
        const val LOWER_MIN_DOWNLOAD_MS = 2_000L
        const val FAST_DOWNLOAD_RATE = 1.5

        const val RAISE_HOLD_MS = 20_000L
        const val RAISE_HOLD_MAX_MS = 600_000L
        const val RAISE_MIN_SPAN_MS = 16_000L
        const val RAISE_MARGIN = 1.4

        /** A quality that has to be lowered this soon after it was raised was too much. */
        const val FAILED_RAISE_MS = 120_000L
    }
}
