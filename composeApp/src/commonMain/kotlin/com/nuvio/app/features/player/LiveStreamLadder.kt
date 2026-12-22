package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamItem

/** A stream of a live event, with the connection speed it needs in bits per second. */
internal data class LiveStreamOption(val stream: StreamItem, val url: String, val bandwidth: Long)

/**
 * [chosen] and the lighter streams of the same event, from the lightest to [chosen]: automatic
 * switching never goes above what the user opened. Each step needs clearly less than the next, and
 * of the streams within a step the first one stays, as addons list what they recommend first.
 * Streams at [excludedUrls] are left out, [chosen] too.
 */
internal fun liveStreamLadder(
    chosen: LiveStreamOption,
    streams: List<StreamItem>,
    excludedUrls: Set<String> = emptySet(),
): List<LiveStreamOption> {
    val ladder = ArrayDeque(listOf(chosen))
    streams
        .mapNotNull { it.toLiveStreamOption() }
        .filter { it.url !in excludedUrls }
        .sortedByDescending { it.bandwidth }
        .forEach { option ->
            if (option.bandwidth <= ladder.first().bandwidth * LIGHTER_STREAM_SHARE) ladder.addFirst(option)
        }
    return ladder.filter { it.url !in excludedUrls }
}

/** Null for a stream that cannot simply be opened, or whose label says nothing about its quality. */
internal fun StreamItem.toLiveStreamOption(): LiveStreamOption? {
    if (infoHash != null || nzbUrl != null || clientResolve != null || serverTarget != null) return null
    val url = playableDirectUrl?.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    } ?: return null
    val bandwidth = streamLabelBandwidth(listOfNotNull(name, title, description).distinct().joinToString("\n"))
        ?: return null
    return LiveStreamOption(this, url, bandwidth)
}

/**
 * The bits per second a stream needs by its label: the speed it names ("~5.4 Mbps"), else what is
 * usual for the resolution it names ("1280x720", "1080p60"). Null when it names neither.
 */
internal fun streamLabelBandwidth(label: String): Long? {
    MEGABITS.find(label)?.let { match ->
        val megabits = match.groupValues[1].replace(',', '.').toDoubleOrNull()
        if (megabits != null && megabits > 0.0) return (megabits * 1_000_000).toLong()
    }
    KILOBITS.find(label)?.let { match ->
        val kilobits = match.groupValues[1].toLongOrNull()
        if (kilobits != null && kilobits > 0L) return kilobits * 1_000L
    }
    val named = RESOLUTION_NAME.find(label)
    val height = RESOLUTION_SIZE.find(label)?.groupValues?.get(1)?.toIntOrNull()
        ?: named?.groupValues?.get(1)?.toIntOrNull()
        ?: ULTRA_HD.find(label)?.let { 2160 }
        ?: return null
    val usual = when {
        height >= 2160 -> 18_000_000L
        height >= 1440 -> 10_000_000L
        height >= 1080 -> 6_000_000L
        height >= 720 -> 3_800_000L
        height >= 540 -> 2_200_000L
        height >= 480 -> 1_600_000L
        height >= 360 -> 900_000L
        else -> 500_000L
    }
    val isHighFrameRate = named?.groupValues?.get(2)?.isNotEmpty() == true || HIGH_FRAME_RATE.containsMatchIn(label)
    return if (isHighFrameRate) usual * 14 / 10 else usual
}

private const val LIGHTER_STREAM_SHARE = 0.8

private val MEGABITS = Regex("""(\d{1,3}(?:[.,]\d{1,2})?)\s*(?:mbps|mbit/s|mb/s)""", RegexOption.IGNORE_CASE)
private val KILOBITS = Regex("""(\d{3,5})\s*(?:kbps|kbit/s|kb/s)""", RegexOption.IGNORE_CASE)
private val RESOLUTION_SIZE = Regex("""\b\d{3,4}\s*[x×]\s*(\d{3,4})\b""", RegexOption.IGNORE_CASE)
private val RESOLUTION_NAME = Regex("""\b(2160|1440|1080|720|576|540|480|360|240)[pi](50|60)?\b""", RegexOption.IGNORE_CASE)
private val ULTRA_HD = Regex("""\b(?:4k|uhd)\b""", RegexOption.IGNORE_CASE)
private val HIGH_FRAME_RATE = Regex("""\b(?:50|60)\s*fps\b""", RegexOption.IGNORE_CASE)
