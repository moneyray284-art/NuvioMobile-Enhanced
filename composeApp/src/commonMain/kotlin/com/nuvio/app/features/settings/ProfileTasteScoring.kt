package com.nuvio.app.features.settings

import kotlin.math.pow

/** One watched movie or series, as Taste DNA counts it. */
internal data class ProfileTasteTitle(
    val key: String,
    val genres: List<String>,
    val watchedMs: Long,
    val lastWatchedEpochMs: Long,
    /** Marked as watched to the end, which counts fully even when no single episode was tracked. */
    val finishedSeries: Boolean = false,
)

internal data class ProfileTasteGenre(
    val label: String,
    val share: Float,
    /** The titles behind this genre, the ones that shaped it most first. */
    val titleKeys: List<String>,
)

/** The names one title is known by. Two identities that share any of them are the same title. */
internal data class ProfileTasteIdentity(
    val key: String,
    val aliases: Set<String>,
)

private const val TASTE_HOUR_MS = 60L * 60L * 1000L
private const val TASTE_DAY_MS = 24L * TASTE_HOUR_MS

/** A long series says more than a movie, but it must not drown everything else. */
private const val TASTE_TITLE_CAP_MS = 8L * TASTE_HOUR_MS
private const val TASTE_TITLE_MIN_MS = TASTE_HOUR_MS / 2L

private const val TASTE_HALF_LIFE_DAYS = 365.0
private const val TASTE_OLDEST_WEIGHT = 0.25

/** What a catch-all genre is worth next to a genre that says more. */
private const val TASTE_CATCH_ALL_WEIGHT = 0.4

/**
 * Services add "Drama" to most titles next to the genre that describes them. The names are the ones
 * TMDB returns, because it answers in the language chosen in the app.
 */
private val tasteCatchAllGenres = setOf(
    "drama", "drame", "dramat", "dram", "dráma", "драма", "δράμα", "剧情", "劇情",
    "ドラマ", "드라마", "دراما", "דרמה", "chính kịch", "நாடகம்", "ড্রামা", "ڈرامہ",
)

private val tasteGenreAliases = mapOf(
    "sci fi" to "science fiction",
    "scifi" to "science fiction",
)

internal val tasteSeparateSeasonIds = setOf("kitsu", "mal", "anilist", "anidb")

private fun String.tasteGenreKey(): String {
    val key = trim().lowercase().replace('-', ' ').replace('_', ' ').replace(tasteSpaces, " ")
    return tasteGenreAliases[key] ?: key
}

private val tasteSpaces = Regex("\\s+")

private fun String.tasteTitleCase(): String =
    split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }

/** Splits combined genres and gives every service's spelling of a genre the same name. */
internal fun List<String>.profileCleanGenres(): List<String> =
    flatMap { genre -> genre.split('&') }
        .map { genre -> genre.trim() }
        .filter { genre -> genre.isNotBlank() }
        .map { genre ->
            val key = genre.tasteGenreKey()
            val spelledOut = genre.any(Char::isUpperCase) && key == genre.lowercase().replace('-', ' ')
            if (spelledOut) genre else key.tasteTitleCase()
        }
        .distinctBy { genre -> genre.tasteGenreKey() }

/**
 * Shares out the viewer's taste. A title is worth the time spent on it, up to a cap, fading slowly as
 * it gets older, and that worth is divided between its genres, so the shares add up to one.
 */
internal fun buildProfileTasteGenres(
    titles: List<ProfileTasteTitle>,
    nowEpochMs: Long,
): List<ProfileTasteGenre> {
    class Tally(val label: String) {
        var score = 0.0
        val titles = mutableListOf<Pair<String, Double>>()
    }

    val tallies = LinkedHashMap<String, Tally>()
    titles.forEach { title ->
        val genres = title.genres.profileCleanGenres().associateBy { genre -> genre.tasteGenreKey() }
        if (genres.isEmpty()) return@forEach
        val fade = tasteFade(title.lastWatchedEpochMs, nowEpochMs)
        val worth = tasteWorthMs(title) * fade
        val weights = genres.mapValues { (key, _) ->
            if (genres.size > 1 && key in tasteCatchAllGenres) TASTE_CATCH_ALL_WEIGHT else 1.0
        }
        val totalWeight = weights.values.sum()
        val reason = maxOf(title.watchedMs, tasteWorthMs(title)) * fade
        genres.forEach { (key, label) ->
            val tally = tallies.getOrPut(key) { Tally(label) }
            tally.score += worth * weights.getValue(key) / totalWeight
            tally.titles += title.key to reason
        }
    }

    val total = tallies.values.sumOf { it.score }
    if (total <= 0.0) return emptyList()
    return tallies.values
        .map { tally ->
            ProfileTasteGenre(
                label = tally.label,
                share = (tally.score / total).toFloat(),
                titleKeys = tally.titles.sortedByDescending { it.second }.map { it.first },
            )
        }
        .sortedWith(compareByDescending<ProfileTasteGenre> { it.share }.thenBy { it.label })
}

/**
 * How many of [titles] each genre has, the most first. "Drama" and the like come last whatever their
 * number, because services add them to almost everything.
 */
internal fun profileGenreTitleCounts(titles: List<ProfileTasteTitle>): List<Pair<String, Int>> =
    titles
        .flatMap { title -> title.genres.profileCleanGenres() }
        .groupBy { genre -> genre.tasteGenreKey() }
        .entries
        .sortedWith(
            compareBy<Map.Entry<String, List<String>>> { (key, _) -> key in tasteCatchAllGenres }
                .thenByDescending { (_, labels) -> labels.size }
                .thenBy { (key, _) -> key },
        )
        .map { (_, labels) -> labels.first() to labels.size }

private fun tasteWorthMs(title: ProfileTasteTitle): Long = when {
    title.watchedMs <= 0L && title.finishedSeries -> TASTE_TITLE_CAP_MS
    else -> title.watchedMs.coerceIn(TASTE_TITLE_MIN_MS, TASTE_TITLE_CAP_MS)
}

private fun tasteFade(lastWatchedEpochMs: Long, nowEpochMs: Long): Double {
    val days = (nowEpochMs - lastWatchedEpochMs).coerceAtLeast(0L).toDouble() / TASTE_DAY_MS
    return 0.5.pow(days / TASTE_HALF_LIFE_DAYS).coerceAtLeast(TASTE_OLDEST_WEIGHT)
}

/**
 * Maps every title key to one key per real title. A key that is on its own maps to itself.
 */
internal fun profileTasteCanonicalKeys(identities: List<ProfileTasteIdentity>): Map<String, String> {
    val parents = HashMap<String, String>()
    fun rootOf(key: String): String {
        var current = key
        while (true) {
            val parent = parents[current] ?: return current
            current = parent
        }
    }

    val ownerByAlias = HashMap<String, String>()
    identities.forEach { identity ->
        (identity.aliases + identity.key).forEach { alias ->
            val owner = ownerByAlias.getOrPut(alias) { identity.key }
            val ownerRoot = rootOf(owner)
            val identityRoot = rootOf(identity.key)
            if (ownerRoot != identityRoot) parents[identityRoot] = ownerRoot
        }
    }
    return identities.associate { identity -> identity.key to rootOf(identity.key) }
}

/**
 * The other keys a title can be saved under. Anime databases give every season its own id while
 * IMDb and TMDB share one, so a series from those is never merged: its seasons would overwrite each other.
 */
internal fun profileTasteIdAliases(
    kind: String,
    id: String,
    imdbId: String? = null,
    tmdbId: Int? = null,
    traktId: Int? = null,
): Set<String> {
    if (kind == "series" && id.substringBefore(':').lowercase() in tasteSeparateSeasonIds) return emptySet()
    return buildSet {
        imdbId?.trim()?.takeIf { it.isNotBlank() }?.let { add("$kind:$it") }
        tmdbId?.takeIf { it > 0 }?.let { add("$kind:tmdb:$it") }
        traktId?.takeIf { it > 0 }?.let { add("$kind:trakt:$it") }
    }
}

/** Two movies with the same name and year are the same movie. Without a year that is only a guess. */
internal fun profileTasteMovieNameAlias(name: String?, releaseInfo: String?): String? {
    val cleanName = name?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
    val year = releaseInfo?.profileReleaseYear() ?: return null
    return "movie-name:$cleanName:$year"
}

internal fun String.profileReleaseYear(): Int? = tasteYear.find(this)?.value?.toInt()

private val tasteYear = Regex("\\b(?:19|20)\\d{2}\\b")

/** Activity keys end in `:season:episode`; what comes before is the title they belong to. */
internal fun String.profileTasteTitleKeyOfActivity(): String =
    substringBeforeLast(':').substringBeforeLast(':')

/**
 * Leaves out the episodes that were marked together. Marking a season gives all of its episodes the
 * same time, and so does a service that only knows when the show was last watched. Episodes that were
 * played never end at the same moment.
 */
internal fun List<Pair<String, Long>>.profileWatchedOneByOne(): List<Pair<String, Long>> =
    groupBy { (key, watchedAt) -> key.profileTasteTitleKeyOfActivity() to watchedAt }
        .values
        .mapNotNull { together -> together.distinct().singleOrNull() }

/** How many movies and episodes [activityKeys] stand for, when each may be stored under several ids of its title. */
internal fun profileCanonicalActivityCount(
    activityKeys: Set<String>,
    canonicalKeys: Map<String, String>,
): Int = activityKeys.mapTo(HashSet()) { key -> key.profileCanonicalActivityKey(canonicalKeys) }.size

internal fun String.profileCanonicalActivityKey(canonicalKeys: Map<String, String>): String {
    val titleKey = profileTasteTitleKeyOfActivity()
    return (canonicalKeys[titleKey] ?: titleKey) + removePrefix(titleKey)
}

/** Moves the time watched onto one key per real title, without counting the same episode twice. */
internal fun mergeProfileTasteDurations(
    durationByActivityKey: Map<String, Long>,
    canonicalKeys: Map<String, String>,
): Map<String, Long> {
    val merged = HashMap<String, Long>()
    durationByActivityKey.forEach { (activityKey, durationMs) ->
        val key = activityKey.profileCanonicalActivityKey(canonicalKeys)
        merged[key] = maxOf(merged[key] ?: 0L, durationMs)
    }
    return merged
}
