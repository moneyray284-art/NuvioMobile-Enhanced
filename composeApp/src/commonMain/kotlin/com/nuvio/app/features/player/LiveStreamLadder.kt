package com.nuvio.app.features.player

import com.nuvio.app.features.streams.StreamItem

/** A playable stream of a live event with its parsed resolution, bitrate, and metadata. */
internal data class LiveStreamOption(
    val stream: StreamItem,
    val url: String,
    val bandwidth: Long,
    val resolutionHeight: Int? = null,
)

/** One clean resolution tier (e.g. 1080p, 720p) backed by ranked feeds of the same match. */
internal data class LiveQualityTier(
    val height: Int,
    val candidates: List<LiveStreamOption>,
) {
    val id: String
        get() = "live-tier-$height"

    val label: String
        get() = playerQualityNameForHeight(height, forButton = false) ?: "${height}p"

    val buttonLabel: String
        get() = playerQualityNameForHeight(height, forButton = true) ?: "${height}p"
}

/**
 * Groups verified streams of [eventTitle] into clean, deduplicated resolution tiers ordered from
 * highest to lowest (e.g. 1080p, 720p, 480p). Wrong matches, dead/ended slots, and mismatched
 * commentary languages are filtered out so switching quality never jumps to another game or language.
 */
internal fun liveQualityTiers(
    eventTitle: String,
    currentStream: StreamItem,
    currentUrl: String,
    currentVideoHeight: Int?,
    streams: List<StreamItem>,
    excludedUrls: Set<String> = emptySet(),
    anchorStream: StreamItem = currentStream,
    anchorUrl: String = currentUrl,
): List<LiveQualityTier> {
    val anchorLabel = anchorStream.liveStreamLabel()
    val preferredLanguage = streamLabelLanguage(anchorLabel)
    val preferredChannel = streamLabelChannel(anchorLabel)
    val preferredRegion = streamLabelRegion(anchorLabel)
    val preferredAddonId = anchorStream.addonId.trim().lowercase()

    val currentLabel = currentStream.liveStreamLabel()
    val currentHeight = normalizeQualityHeight(
        streamLabelResolutionHeight(currentLabel) ?: currentVideoHeight,
    )
    val currentBandwidth = streamLabelBandwidth(currentLabel)
        ?: currentHeight?.let(::usualBandwidthForHeight)
        ?: 0L

    val seenUrls = hashSetOf<String>()
    val candidates = mutableListOf<LiveStreamOption>()
    if (currentHeight != null && currentUrl !in excludedUrls) {
        seenUrls += currentUrl
        candidates += LiveStreamOption(
            stream = currentStream,
            url = currentUrl,
            bandwidth = currentBandwidth,
            resolutionHeight = currentHeight,
        )
    }

    if (anchorUrl != currentUrl && anchorUrl !in excludedUrls) {
        val anchorHeight = normalizeQualityHeight(streamLabelResolutionHeight(anchorLabel))
        if (anchorHeight != null && seenUrls.add(anchorUrl)) {
            candidates += LiveStreamOption(
                stream = anchorStream,
                url = anchorUrl,
                bandwidth = streamLabelBandwidth(anchorLabel) ?: usualBandwidthForHeight(anchorHeight),
                resolutionHeight = anchorHeight,
            )
        }
    }

    streams.forEach { stream ->
        val option = stream.toLiveStreamOption() ?: return@forEach
        val height = option.resolutionHeight ?: return@forEach
        if (option.url in excludedUrls || !seenUrls.add(option.url)) return@forEach
        val label = stream.liveStreamLabel()
        if (isNonLiveOrSupportStream(label)) return@forEach
        if (!matchesLiveEventTitle(eventTitle, label)) return@forEach
        if (!matchesPreferredLanguage(preferredLanguage, preferredChannel, eventTitle, label)) return@forEach
        candidates += option.copy(resolutionHeight = height)
    }

    val grouped = candidates.groupBy { it.resolutionHeight!! }
    if (grouped.size < 2) return emptyList()

    return grouped.entries
        .sortedByDescending { it.key }
        .map { (height, group) ->
            val ranked = group.sortedWith(
                compareByDescending<LiveStreamOption> { it.url == currentUrl }
                    .thenByDescending { it.url == anchorUrl }
                    .thenByDescending {
                        preferredChannel != null && streamLabelChannel(it.stream.liveStreamLabel()) == preferredChannel
                    }
                    .thenByDescending { explicitlyMatchesEvent(eventTitle, it.stream.liveStreamLabel()) }
                    .thenByDescending {
                        preferredRegion != null && streamLabelRegion(it.stream.liveStreamLabel()) == preferredRegion
                    }
                    .thenByDescending {
                        preferredAddonId.isNotEmpty() && it.stream.addonId.trim().lowercase() == preferredAddonId
                    }
                    .thenByDescending { it.bandwidth },
            )
            LiveQualityTier(height = height, candidates = ranked)
        }
}

/**
 * Legacy helper kept for compatibility: [chosen] and strictly filtered lighter streams of the same
 * event, from lightest to [chosen].
 */
internal fun liveStreamLadder(
    chosen: LiveStreamOption,
    streams: List<StreamItem>,
    excludedUrls: Set<String> = emptySet(),
    eventTitle: String = "",
): List<LiveStreamOption> {
    val chosenLabel = chosen.stream.liveStreamLabel()
    val chosenLanguage = streamLabelLanguage(chosenLabel)
    val chosenChannel = streamLabelChannel(chosenLabel)
    val ladder = ArrayDeque(listOf(chosen))
    streams
        .mapNotNull { it.toLiveStreamOption() }
        .filter { option ->
            if (option.url in excludedUrls) return@filter false
            val label = option.stream.liveStreamLabel()
            if (isNonLiveOrSupportStream(label)) return@filter false
            if (eventTitle.isNotBlank() && !matchesLiveEventTitle(eventTitle, label)) return@filter false
            if (!matchesPreferredLanguage(chosenLanguage, chosenChannel, eventTitle, label)) return@filter false
            true
        }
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
    val label = liveStreamLabel()
    val height = normalizeQualityHeight(streamLabelResolutionHeight(label))
    val bandwidth = streamLabelBandwidth(label)
        ?: height?.let(::usualBandwidthForHeight)
        ?: return null
    return LiveStreamOption(this, url, bandwidth, height)
}

internal fun StreamItem.liveStreamLabel(): String =
    listOfNotNull(name, title, description).distinct().joinToString("\n")

/**
 * The bits per second a stream needs by its label: the speed it names ("~5.4 Mbps"), else what is
 * usual for the resolution it names ("1280x720", "1080p60"). Null when it names neither.
 */
internal fun streamLabelBandwidth(label: String): Long? {
    val qualitySegment = extractQualitySegment(label)
    val primary = qualitySegment ?: label
    findExplicitBitrate(primary)?.let { return it }
    if (qualitySegment != null) {
        findExplicitBitrate(label)?.let { return it }
    }
    val height = normalizeQualityHeight(streamLabelResolutionHeight(label)) ?: return null
    val usual = usualBandwidthForHeight(height)
    val named = RESOLUTION_NAME.find(primary) ?: RESOLUTION_NAME.find(label)
    val isHighFrameRate = named?.groupValues?.get(2)?.isNotEmpty() == true ||
        HIGH_FRAME_RATE.containsMatchIn(primary) ||
        HIGH_FRAME_RATE.containsMatchIn(label)
    return if (isHighFrameRate) usual * 14 / 10 else usual
}

internal fun streamLabelResolutionHeight(label: String): Int? {
    val qualitySegment = extractQualitySegment(label)
    if (qualitySegment != null) {
        parseResolutionHeight(qualitySegment)?.let { return it }
        if (QUALITY_UNSPECIFIED.containsMatchIn(qualitySegment)) return null
    }
    return parseResolutionHeight(label)
}

private fun parseResolutionHeight(text: String): Int? {
    RESOLUTION_SIZE.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
    RESOLUTION_NAME.find(text)?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
    if (ULTRA_HD.containsMatchIn(text)) return 2160
    return null
}

private fun findExplicitBitrate(text: String): Long? {
    MEGABITS.find(text)?.let { match ->
        val megabits = match.groupValues[1].replace(',', '.').toDoubleOrNull()
        if (megabits != null && megabits > 0.0) return (megabits * 1_000_000).toLong()
    }
    KILOBITS.find(text)?.let { match ->
        val kilobits = match.groupValues[1].toLongOrNull()
        if (kilobits != null && kilobits > 0L) return kilobits * 1_000L
    }
    return null
}

internal fun normalizeQualityHeight(height: Int?): Int? {
    val h = height?.takeIf { it > 0 } ?: return null
    return when {
        h >= 2100 -> 2160
        h >= 1400 -> 1440
        h >= 1000 -> 1080
        h >= 680 -> 720
        h >= 560 -> 576
        h >= 520 -> 540
        h >= 450 -> 480
        h >= 340 -> 360
        h >= 220 -> 240
        else -> null
    }
}

private fun usualBandwidthForHeight(height: Int): Long = when {
    height >= 2160 -> 18_000_000L
    height >= 1440 -> 10_000_000L
    height >= 1080 -> 6_000_000L
    height >= 720 -> 3_800_000L
    height >= 540 -> 2_200_000L
    height >= 480 -> 1_600_000L
    height >= 360 -> 900_000L
    else -> 500_000L
}

private fun extractQualitySegment(label: String): String? =
    QUALITY_LINE.find(label)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

internal fun isNonLiveOrSupportStream(label: String): Boolean =
    SUPPORT_ENTRY.containsMatchIn(label) ||
        NON_LIVE_ENTRY.containsMatchIn(label) ||
        NEXT_SLOT_MARKER.containsMatchIn(label) ||
        STUDIO_WRAP_SHOW.containsMatchIn(label)

/**
 * Returns false when [candidateLabel] names a different fixture or scheduled show than [eventTitle].
 * Channel-only labels (e.g. "SKY SPORTS PREMIER LEAGUE") are allowed because they do not name a
 * conflicting matchup.
 */
internal fun matchesLiveEventTitle(eventTitle: String, candidateLabel: String): Boolean {
    val expectedTeams = extractMatchupTeams(cleanEventTitle(eventTitle)) ?: return true
    val candidateMatchup = extractCandidateMatchup(candidateLabel)
    if (candidateMatchup != null) {
        return teamsMatchEvent(expectedTeams, candidateMatchup)
    }
    if (SCHEDULED_EVENT_AT_DATE.containsMatchIn(candidateLabel)) {
        val candidateTokens = tokenizeTeamText(candidateLabel)
        val hasTeamA = teamMatchesTokens(expectedTeams.first, candidateTokens)
        val hasTeamB = teamMatchesTokens(expectedTeams.second, candidateTokens)
        return hasTeamA && hasTeamB
    }
    return true
}

internal fun explicitlyMatchesEvent(eventTitle: String, candidateLabel: String): Boolean {
    val expectedTeams = extractMatchupTeams(cleanEventTitle(eventTitle)) ?: return false
    val candidateMatchup = extractCandidateMatchup(candidateLabel) ?: return false
    return teamsMatchEvent(expectedTeams, candidateMatchup)
}

private fun matchesPreferredLanguage(
    preferredLanguage: String?,
    preferredChannel: String?,
    eventTitle: String,
    candidateLabel: String,
): Boolean {
    if (preferredLanguage == null) return true
    val candidateLanguage = streamLabelLanguage(candidateLabel)
    if (candidateLanguage != null) return candidateLanguage == preferredLanguage
    if (explicitlyMatchesEvent(eventTitle, candidateLabel)) return true
    val candidateChannel = streamLabelChannel(candidateLabel)
    return preferredChannel != null && candidateChannel == preferredChannel
}

internal fun streamLabelLanguage(label: String): String? {
    BRACKETED_LANGUAGE.find(label)?.let { match ->
        val raw = match.groupValues[1].trim().lowercase()
        KNOWN_LANGUAGES[raw]?.let { return it }
    }
    REGION_PREFIX_LANGUAGE.find(label)?.let { match ->
        val code = match.groupValues[1].uppercase()
        REGION_DEFAULT_LANGUAGE[code]?.let { return it }
    }
    FINNISH_PROVIDER.find(label)?.let { return "finnish" }
    return null
}

internal fun streamLabelRegion(label: String): String? {
    BRACKETED_REGION.find(label)?.let { return it.groupValues[1].uppercase() }
    REGION_PREFIX_LANGUAGE.find(label)?.let { return it.groupValues[1].uppercase() }
    return null
}

internal fun streamLabelChannel(label: String): String? {
    val firstContentLine = label.lineSequence()
        .map(String::trim)
        .firstOrNull { line ->
            line.isNotEmpty() &&
                !line.startsWith("Quality:", ignoreCase = true) &&
                !line.contains("Direct Stream", ignoreCase = true)
        } ?: return null
    val withoutQuality = firstContentLine.substringBefore("Quality:")
    val segments = withoutQuality.split('|', '┃')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val rawChannel = segments.lastOrNull { seg ->
        !KNOWN_PROVIDERS.containsMatchIn(seg) && !COUNTRY_CODE_ONLY.matches(seg)
    } ?: return null
    val cleaned = rawChannel
        .replace(BRACKET_TAG, " ")
        .replace(FEED_SUFFIX, " ")
        .replace(CHANNEL_QUALITY_NOISE, " ")
        .replace(NON_ALNUM_SPACE, " ")
        .replace(MULTI_SPACE, " ")
        .trim()
        .lowercase()
    return cleaned.takeIf { it.length >= 3 }
}

private fun cleanEventTitle(title: String): String =
    title
        .replace(LIVE_PREFIX, "")
        .replace(LEAGUE_PREFIX, "")
        .trim()

private fun extractCandidateMatchup(label: String): Pair<String, String>? {
    label.lineSequence().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.contains("Quality:", ignoreCase = true)) return@forEach
        trimmed.split('|').forEach { segment ->
            val cleaned = segment
                .replace(SCHEDULE_SUFFIX, "")
                .replace(MATCHWEEK_SUFFIX, "")
                .replace(FEED_SUFFIX, "")
                .replace(BRACKET_TAG, "")
                .replace(LEAGUE_PREFIX, "")
                .trim()
            extractMatchupTeams(cleaned)?.let { return it }
        }
    }
    return null
}

private fun extractMatchupTeams(text: String): Pair<String, String>? {
    val match = MATCHUP_PATTERN.find(text) ?: return null
    val left = cleanTeamFragment(match.groupValues[1])
    val right = cleanTeamFragment(match.groupValues[2])
    if (left.length < 2 || right.length < 2) return null
    return left to right
}

private fun cleanTeamFragment(fragment: String): String =
    fragment
        .replace(LEADING_DECORATION, "")
        .replace(TRAILING_PARENS, "")
        .replace(MULTI_SPACE, " ")
        .trim()

private fun teamsMatchEvent(expected: Pair<String, String>, candidate: Pair<String, String>): Boolean {
    val candA = tokenizeTeamText(candidate.first)
    val candB = tokenizeTeamText(candidate.second)
    if (candA.isEmpty() || candB.isEmpty()) return false
    val direct = teamMatchesTokens(expected.first, candA) && teamMatchesTokens(expected.second, candB)
    val swapped = teamMatchesTokens(expected.first, candB) && teamMatchesTokens(expected.second, candA)
    return direct || swapped
}

private fun teamMatchesTokens(expectedTeam: String, candidateTokens: Set<String>): Boolean {
    val expectedTokens = tokenizeTeamText(expectedTeam)
    if (expectedTokens.isEmpty() || candidateTokens.isEmpty()) return false
    val overlap = expectedTokens.count { exp ->
        candidateTokens.any { cand -> tokensEquivalent(exp, cand) }
    }
    val required = if (expectedTokens.size == 1 || candidateTokens.size == 1) 1 else minOf(expectedTokens.size, candidateTokens.size)
    return overlap >= required
}

private fun tokensEquivalent(a: String, b: String): Boolean {
    if (a == b) return true
    if (a.length >= 4 && b.length >= 4 && (a.startsWith(b) || b.startsWith(a))) return true
    return false
}

private fun tokenizeTeamText(text: String): Set<String> =
    text.lowercase()
        .replace(NON_ALNUM_SPACE, " ")
        .split(MULTI_SPACE)
        .asSequence()
        .map { TEAM_ALIASES[it] ?: it }
        .filter { it.length >= 2 && it !in TEAM_STOPWORDS }
        .toSet()

private const val LIGHTER_STREAM_SHARE = 0.8

private val QUALITY_LINE = Regex("""Quality:\s*([^\r\n]+)""", RegexOption.IGNORE_CASE)
private val QUALITY_UNSPECIFIED = Regex("""^\s*(?:unknown|hd|sd|raw|auto)\s*$""", RegexOption.IGNORE_CASE)
private val MEGABITS = Regex("""(\d{1,3}(?:[.,]\d{1,2})?)\s*(?:mbps|mbit/s|mb/s)""", RegexOption.IGNORE_CASE)
private val KILOBITS = Regex("""(\d{3,5})\s*(?:kbps|kbit/s|kb/s)""", RegexOption.IGNORE_CASE)
private val RESOLUTION_SIZE = Regex("""\b\d{3,4}\s*[x×]\s*(\d{3,4})\b""", RegexOption.IGNORE_CASE)
private val RESOLUTION_NAME = Regex("""\b(2160|1440|1080|720|576|540|480|360|240)[pi](50|60)?\b""", RegexOption.IGNORE_CASE)
private val ULTRA_HD = Regex("""\b(?:4k|uhd)\b""", RegexOption.IGNORE_CASE)
private val HIGH_FRAME_RATE = Regex("""\b(?:50|59\.94|60)\s*fps\b""", RegexOption.IGNORE_CASE)

private val SUPPORT_ENTRY = Regex("""support us|donat|ko-?fi|patreon|buy (?:me|us) a coffee""", RegexOption.IGNORE_CASE)
private val NON_LIVE_ENTRY = Regex("""\b(?:no event|ended|upcoming|off[- ]?air|offline)\b""", RegexOption.IGNORE_CASE)
private val NEXT_SLOT_MARKER = Regex("""[·•\-|]\s*next\b""", RegexOption.IGNORE_CASE)
private val STUDIO_WRAP_SHOW = Regex("""\b(?:saturday|sunday|matchday)\s+wrap\b|\bnhl on the fly\b""", RegexOption.IGNORE_CASE)
private val SCHEDULED_EVENT_AT_DATE = Regex("""@\s*(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)\b""", RegexOption.IGNORE_CASE)

private val MATCHUP_PATTERN = Regex("""([\p{L}\p{N}][\p{L}\p{N}.'&\- ]{1,40}?)\s+(?:vs\.?|v)\s+([\p{L}\p{N}][\p{L}\p{N}.'&\- ]{1,40})""", RegexOption.IGNORE_CASE)
private val LIVE_PREFIX = Regex("""^[^\p{L}\p{N}]*(?:live\s*:\s*)?""", RegexOption.IGNORE_CASE)
private val LEAGUE_PREFIX = Regex("""^[^\p{L}\p{N}]*(?:premier league|valioliiga|la liga|serie a|bundesliga|ligue 1|champions league|europa league|nba|nfl|nhl|mlb|ufc)\s*:\s*""", RegexOption.IGNORE_CASE)
private val SCHEDULE_SUFFIX = Regex("""\s*@.*$""")
private val MATCHWEEK_SUFFIX = Regex("""\s+(?:premier league|matchweek|round|week|season|20\d\d/\d\d\d\d|\(20\d\d-).*$""", RegexOption.IGNORE_CASE)
private val FEED_SUFFIX = Regex("""\s*[·•\-]\s*(?:feed\s*\d+|uk|us|nz|au|sg|de|fr|it|es|nl|no|se|dk|fi|pl|gr|tr|cz|be|at|ar|ph|sa|vip|hd|hevc|sat|raw)\b.*$""", RegexOption.IGNORE_CASE)
private val BRACKET_TAG = Regex("""\[[^\]]*]""")
private val CHANNEL_QUALITY_NOISE = Regex("""\b(?:4k|uhd|fhd|hd|sd|raw|hevc|h\.?26[45]|50\s*fps|60\s*fps|vip|sat|\d{3,4}[pi])\b""", RegexOption.IGNORE_CASE)
private val KNOWN_PROVIDERS = Regex("""^\s*[^\p{L}\p{N}]*(?:kaizu|vavoo|daddylive|moviebox\s*sports|direct\s*stream)\b""", RegexOption.IGNORE_CASE)
private val COUNTRY_CODE_ONLY = Regex("""^\s*[^\p{L}\p{N}]*[A-Z]{2}(?:\s*\([^)]*\))?\s*$""")
private val LEADING_DECORATION = Regex("""^[^\p{L}\p{N}]+""")
private val TRAILING_PARENS = Regex("""\s*\([^)]*\)\s*$""")
private val NON_ALNUM_SPACE = Regex("""[^\p{L}\p{N}]+""")
private val MULTI_SPACE = Regex("""\s+""")

private val BRACKETED_LANGUAGE = Regex("""\[(?:[A-Z]{2}\s*[•·\-]\s*)?([A-Za-z]+)]""")
private val BRACKETED_REGION = Regex("""\[([A-Z]{2})\s*[•·\-]\s*[A-Za-z]+]""")
private val REGION_PREFIX_LANGUAGE = Regex("""(?:^|[|\s]|📺)\s*([A-Z]{2})\s*┃""")
private val FINNISH_PROVIDER = Regex(""":(?:viaplay|telia)\s+fi\b""", RegexOption.IGNORE_CASE)

private val KNOWN_LANGUAGES = mapOf(
    "english" to "english",
    "arabic" to "arabic",
    "german" to "german",
    "french" to "french",
    "spanish" to "spanish",
    "italian" to "italian",
    "portuguese" to "portuguese",
    "dutch" to "dutch",
    "swedish" to "swedish",
    "norwegian" to "norwegian",
    "danish" to "danish",
    "finnish" to "finnish",
    "polish" to "polish",
    "turkish" to "turkish",
    "greek" to "greek",
    "czech" to "czech",
    "hebrew" to "hebrew",
    "serbian" to "serbian",
    "russian" to "russian",
    "ukrainian" to "ukrainian",
    "croatian" to "croatian",
    "romanian" to "romanian",
    "hungarian" to "hungarian",
)

private val REGION_DEFAULT_LANGUAGE = mapOf(
    "UK" to "english",
    "GB" to "english",
    "US" to "english",
    "CA" to "english",
    "AU" to "english",
    "NZ" to "english",
    "IE" to "english",
    "SG" to "english",
    "AR" to "arabic",
    "DE" to "german",
    "AT" to "german",
    "FR" to "french",
    "IT" to "italian",
    "ES" to "spanish",
    "PT" to "portuguese",
    "BR" to "portuguese",
    "NL" to "dutch",
    "SE" to "swedish",
    "NO" to "norwegian",
    "DK" to "danish",
    "FI" to "finnish",
    "PL" to "polish",
    "TR" to "turkish",
    "GR" to "greek",
    "CZ" to "czech",
    "IL" to "hebrew",
    "RS" to "serbian",
)

private val TEAM_ALIASES = mapOf(
    "man" to "manchester",
    "utd" to "united",
    "spurs" to "tottenham",
    "wolves" to "wolverhampton",
    "st" to "saint",
    "atletico" to "atletico",
    "psg" to "paris",
    "inter" to "internazionale",
)

private val TEAM_STOPWORDS = setOf(
    "fc", "cf", "sc", "ac", "afc", "cfc", "bc", "hc", "club", "the", "and", "of", "w", "women",
)
