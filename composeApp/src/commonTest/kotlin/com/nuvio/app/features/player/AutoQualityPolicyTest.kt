package com.nuvio.app.features.player

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The policy against a simulated live stream: segments of a few seconds over a connection of a given speed. */
class AutoQualityPolicyTest {
    private val ladder = listOf(950_000L, 2_250_000L, 4_300_000L)

    @Test
    fun staysOnTheBestQualityWhenTheConnectionKeepsUp() {
        val run = LiveRun(ladder, start = 2) { 12_000_000L }

        run.play(seconds = 600)

        assertEquals(emptyList(), run.changes)
        assertEquals(0L, run.stalledMs)
    }

    @Test
    fun aSlowerConnectionLowersTheQualityOnceBeforeItStalls() {
        val run = LiveRun(ladder, start = 2) { seconds -> if (seconds < 30) 12_000_000L else 2_800_000L }

        run.play(seconds = 300)

        assertEquals(listOf(1), run.changes.map { it.to })
        assertEquals(0L, run.stalledMs)
    }

    @Test
    fun aVerySlowConnectionGoesStraightToTheLowestQuality() {
        val run = LiveRun(ladder, start = 2) { seconds -> if (seconds < 30) 12_000_000L else 1_200_000L }

        run.play(seconds = 300)

        assertEquals(listOf(0), run.changes.map { it.to })
    }

    @Test
    fun theQualityComesBackWithTheConnection() {
        val run = LiveRun(ladder, start = 2) { seconds -> if (seconds in 30..<120) 1_200_000L else 12_000_000L }

        run.play(seconds = 300)

        assertEquals(0, run.changes.first().to)
        assertEquals(2, run.changes.last().to)
        assertTrue(run.changes.size <= 3, "changes ${run.changes.map { it.to }}")
        assertTrue(run.changes.last().atSeconds in 120..165, "raised at ${run.changes.last().atSeconds}s")
    }

    @Test
    fun shortAndLongSegmentsAreMeasuredAlike() {
        for (segment in listOf(2, 6, 10)) {
            val run = LiveRun(ladder, start = 2, segmentSeconds = segment) { seconds ->
                if (seconds in 30..<150) 1_300_000L else 12_000_000L
            }

            run.play(seconds = 400)

            assertEquals(0, run.changes.filter { it.atSeconds < 150 }.last().to, "segments of $segment s")
            assertEquals(2, run.changes.last().to, "segments of $segment s")
            assertTrue(run.changes.size <= 4, "segments of $segment s: ${run.changes.map { it.to }}")
        }
    }

    @Test
    fun aConnectionBetweenTwoQualitiesDoesNotSwingBetweenThem() {
        val run = LiveRun(ladder, start = 2) { 3_000_000L }

        run.play(seconds = 1_800)

        assertEquals(listOf(1), run.changes.map { it.to })
    }

    @Test
    fun aDeadConnectionIsWaitedFor() {
        val run = LiveRun(ladder, start = 2) { seconds -> if (seconds in 30..<90) 0L else 12_000_000L }

        run.play(seconds = 300)

        assertEquals(emptyList(), run.changes)
        assertTrue(run.stalledMs > 0L)
    }

    @Test
    fun aSlowConnectionThatComesInBurstsStillCountsAsSlow() {
        // Two seconds of nothing, then one of data: a third of the speed the best quality needs.
        val run = LiveRun(ladder, start = 2) { seconds ->
            if (seconds < 30 || seconds % 3 == 0) 4_500_000L else 0L
        }

        run.play(seconds = 240)

        assertEquals(0, run.changes.last().to)
    }

    @Test
    fun segmentsThatComeLateFromTheSourceAreNotTakenForASlowConnection() {
        for (seed in 1..20) {
            val random = Random(seed)
            // The source loses time once and is uneven after that.
            val lateMs = List(200) { segment -> if (segment > 8) 12_000.0 + random.nextInt(3_000) else 0.0 }
            val run = LiveRun(ladder, start = 2, lateMs = lateMs) { 15_000_000L }

            run.play(seconds = 300)

            assertEquals(emptyList(), run.changes.map { it.to }, "seed $seed")
            assertTrue(run.stalledMs > 0L)
        }
    }

    @Test
    fun aSourceThatKeepsStoppingIsLeftStepByStep() {
        // Five seconds are lost out of every twenty, so no reserve lasts.
        val lateMs = List(200) { segment -> segment / 5 * 5_000.0 }
        val run = LiveRun(ladder, start = 2, lateMs = lateMs) { 15_000_000L }

        run.play(seconds = 240)

        assertEquals(1, run.changes.first().to)
        assertTrue(run.changes.first().atSeconds > 40, "changed at ${run.changes.first().atSeconds}s")
    }

    @Test
    fun aStreamThatDoesNotOpenIsTriedOnceInTheLowestQuality() {
        val policy = AutoQualityPolicy(ladder, startIndex = 2)
        val changes = (0..240).mapNotNull { step ->
            policy.onSample(sample(nowMs = step * 250L, isOpening = true))?.let { step * 250L to it }
        }

        assertEquals(listOf(AutoQualityPolicy.SLOW_OPENING_MS to 0), changes)
    }

    @Test
    fun pausingIsNotTakenForASlowConnection() {
        val policy = AutoQualityPolicy(ladder, startIndex = 2)

        val changes = (0..400).mapNotNull { step ->
            policy.onSample(sample(nowMs = step * 250L, isPaused = true, bufferedMs = 3_000L + step))
        }

        assertEquals(emptyList(), changes)
    }

    @Test
    fun aRaiseThatFailsMakesTheNextOneWaitLonger() {
        // Fast while it is quiet, slow as soon as the better quality asks for more.
        lateinit var run: LiveRun
        run = LiveRun(ladder, start = 0) { if (run.policy.index == 0) 12_000_000L else 1_500_000L }

        run.play(seconds = 900)

        val raises = run.changes.filter { it.to > 0 }.map { it.atSeconds }
        val waits = raises.zipWithNext { a, b -> b - a }
        assertTrue(raises.size in 3..6, "raised at $raises")
        assertTrue(waits.zipWithNext().all { (a, b) -> b > a }, "waits $waits")
    }

    @Test
    fun ladderLeavesOutWhatAutoNeverPicks() {
        val ladder = autoQualityLadder(
            listOf(
                variant("1080", height = 1080, bandwidth = 5_000_000L),
                variant("720p60", height = 720, bandwidth = 5_500_000L),
                variant("720", height = 720, bandwidth = 2_800_000L),
                variant("720 backup", height = 720, bandwidth = 2_800_000L),
                variant("av1", height = 2160, bandwidth = 9_000_000L, codecs = "av01.0.08M.08"),
                variant("audio", height = null, bandwidth = 96_000L, codecs = "mp4a.40.2", name = ""),
                variant("360", height = 360, bandwidth = 800_000L),
                variant("unknown", height = 480, bandwidth = null),
            ),
        )

        assertEquals(listOf("360", "720", "1080"), ladder.map { it.id })
    }

    @Test
    fun onlyARunningBroadcastIsLive() {
        val segments = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n#EXTINF:4.0,\n1.ts\n"

        assertTrue(isLiveHlsMediaPlaylist(segments))
        assertFalse(isLiveHlsMediaPlaylist("$segments#EXT-X-ENDLIST\n"))
        assertFalse(isLiveHlsMediaPlaylist("#EXTM3U\n#EXT-X-PLAYLIST-TYPE:EVENT\n#EXTINF:4.0,\n1.ts\n"))
        assertFalse(isLiveHlsMediaPlaylist("<html>403</html>"))
    }

    private fun sample(
        nowMs: Long,
        isOpening: Boolean = false,
        isPaused: Boolean = false,
        bufferedMs: Long = 0L,
    ) = AutoQualitySample(
        nowMs = nowMs, isOpening = isOpening, isStalled = false, isPaused = isPaused,
        positionMs = 0L, bufferedPositionMs = bufferedMs,
    )

    private fun variant(
        id: String,
        height: Int?,
        bandwidth: Long?,
        codecs: String = "avc1.64001f,mp4a.40.2",
        name: String = "",
    ) = PlayerQualityVariant(
        id = id, name = name, width = null, height = height, bandwidth = bandwidth, codecs = codecs,
        audioGroupId = null, absoluteUri = "https://example.com/$id.m3u8", playbackUrl = "file:///$id.m3u8",
    )

    private class Change(val atSeconds: Int, val to: Int)

    /** Plays a live stream three segments behind its edge and reopens it whenever the policy says so. */
    private class LiveRun(
        private val bandwidths: List<Long>,
        start: Int,
        private val segmentSeconds: Int = 4,
        private val lateMs: List<Double> = emptyList(),
        private val connection: (seconds: Int) -> Long,
    ) {
        val policy = AutoQualityPolicy(bandwidths, start)
        val changes = mutableListOf<Change>()
        var stalledMs = 0L
            private set
        private var nowMs = 0L
        private var openUntilMs = 1_000L
        private var firstSegmentMs = 0.0
        private var bufferedMs = 0.0
        private var positionMs = 0.0
        private var isStalled = false
        private var stops = 0

        fun play(seconds: Int) {
            while (nowMs < seconds * 1_000L) step()
        }

        private fun step() {
            nowMs += 250L
            val isOpening = nowMs < openUntilMs
            if (!isOpening) {
                val publishedMs = publishedSegments() * segmentSeconds * 1_000.0 - firstSegmentMs
                val receivedMs = 250.0 * connection((nowMs / 1_000L).toInt()) / bandwidths[policy.index]
                bufferedMs = minOf(bufferedMs + receivedMs, maxOf(publishedMs, bufferedMs))
                val ahead = bufferedMs - positionMs
                // The iOS player waits for more after every stop.
                val needed = if (isStalled) 4_000.0 * stops.coerceAtMost(3) else 250.0
                if (ahead < needed && !isStalled) stops++
                isStalled = ahead < needed
                if (isStalled) stalledMs += 250L else positionMs += 250.0
            }
            // mpv's timestamp goes back and forth, also while nothing arrives.
            val wobbleMs = if (nowMs / 250L % 3L == 0L) 109L else 0L
            val target = policy.onSample(
                AutoQualitySample(
                    nowMs = nowMs, isOpening = isOpening, isStalled = isStalled && !isOpening, isPaused = false,
                    positionMs = positionMs.toLong(), bufferedPositionMs = bufferedMs.toLong() - wobbleMs,
                ),
            ) ?: return
            changes += Change((nowMs / 1_000L).toInt(), target)
            open()
        }

        private fun publishedSegments(): Long {
            val onTime = nowMs / (segmentSeconds * 1_000L)
            if (lateMs.isEmpty()) return onTime
            return (0L..onTime).takeWhile { it * segmentSeconds * 1_000.0 + lateMs[it.toInt()] <= nowMs }.size.toLong()
        }

        private fun open() {
            openUntilMs = nowMs + 1_000L
            firstSegmentMs = (publishedSegments() - 3) * segmentSeconds * 1_000.0
            bufferedMs = 1_000.0
            positionMs = 0.0
            isStalled = false
            stops = 0
        }

        init {
            open()
        }
    }
}
