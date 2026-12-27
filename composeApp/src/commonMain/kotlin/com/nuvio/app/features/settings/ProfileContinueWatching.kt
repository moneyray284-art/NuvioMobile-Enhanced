package com.nuvio.app.features.settings

import com.nuvio.app.features.calendar.validSiblingIds
import com.nuvio.app.features.calendar.videoSeriesId
import com.nuvio.app.features.home.HomeContinueWatchingMaxRecentProgressItems
import com.nuvio.app.features.home.HomeContinueWatchingRow
import com.nuvio.app.features.home.filterEntriesForContinueWatchingWindow
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryUpcomingEpisode
import com.nuvio.app.features.tracking.TrackingListStatus
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.isEpisode
import com.nuvio.app.features.watched.watchedItemKeys
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.continueWatchingEntries
import com.nuvio.app.features.watchprogress.toContinueWatchingItem

/** A tracker can date the watch before the last position the app saved for it. */
private const val FINISHED_TOLERANCE_MS = 6L * 60L * 60L * 1_000L

private const val DROPPED_LIST_SUFFIX = ":status:dropped"
private const val COMPLETED_LIST_SUFFIX = ":status:completed"

/** What is being watched, and what was given up. */
internal class ProfileWatching(
    /** Started and neither finished nor given up, the latest first and each title once. */
    val entries: List<WatchProgressEntry>,
    /** Everything the home screen's rules count as started, finished since or not. */
    private val startedContentIds: Set<String>,
    private val droppedTitleKeys: Set<String>,
    private val isHidden: (contentId: String) -> Boolean,
) {
    fun isDropped(type: String, id: String): Boolean =
        isHidden(id) || profileTitleKey(type, id) in droppedTitleKeys

    /**
     * The home screen's [row] minus what is finished or given up. That screen stands still while another
     * tab is open, so what was started since comes first. Without a row it is what the progress says.
     */
    fun matching(row: HomeContinueWatchingRow?): List<ContinueWatchingItem> {
        if (row == null) return entries.map(WatchProgressEntry::toContinueWatchingItem)
        val currentIds = entries.mapTo(HashSet(), WatchProgressEntry::parentMetaId)
        val shown = row.items.filter { item ->
            when {
                isDropped(item.parentMetaType, item.parentMetaId) -> false
                item.isNextUp || item.parentMetaId in currentIds -> true
                item.parentMetaId in startedContentIds -> false
                // An episode was finished since. The home screen has the next one ready once it is opened.
                else -> item.parentMetaType.profileCompletedContentKind() == "series"
            }
        }
        val shownIds = shown.mapTo(HashSet(), ContinueWatchingItem::parentMetaId)
        val startedSince = entries.filter { entry ->
            entry.parentMetaId !in row.startedContentIds && entry.parentMetaId !in shownIds
        }
        return startedSince.map(WatchProgressEntry::toContinueWatchingItem) + shown
    }
}

/**
 * The position of an episode stays behind when a show is finished elsewhere, so the progress alone does not
 * tell what is still being watched. The watched history and the library decide, under any id of the title.
 */
internal fun buildProfileWatching(
    progressEntries: List<WatchProgressEntry>,
    watchedItems: List<WatchedItem> = emptyList(),
    fullyWatchedSeriesKeys: Set<String> = emptySet(),
    libraryItems: List<LibraryItem> = emptyList(),
    idSiblings: Map<String, Set<String>> = emptyMap(),
    cutoffEpochMs: Long? = null,
    isHidden: (contentId: String) -> Boolean = { false },
): ProfileWatching {
    val hidden = HashMap<String, Boolean>()
    val started = filterEntriesForContinueWatchingWindow(
        entries = progressEntries.filterNot { entry ->
            hidden.getOrPut(entry.parentMetaId) { isHidden(entry.parentMetaId) }
        },
        cutoffEpochMs = cutoffEpochMs,
    ).continueWatchingEntries(limit = HomeContinueWatchingMaxRecentProgressItems)
    val titles = ProfileKnownTitles(watchedItems, libraryItems, idSiblings)
    return ProfileWatching(
        entries = started.filter { entry ->
            if (!entry.isProfileInsightProgressEntry()) return@filter false
            val saved = titles.savedAs(entry)
            !saved.any(LibraryItem::isDropped) &&
                !saved.any { item -> item.isCompletedSince(entry) } &&
                !entry.isFinishedSince(titles.watchedAs(entry, saved), fullyWatchedSeriesKeys)
        },
        startedContentIds = started.mapTo(HashSet(), WatchProgressEntry::parentMetaId),
        droppedTitleKeys = libraryItems.filter(LibraryItem::isDropped).flatMapTo(HashSet(), LibraryItem::titleKeys),
        isHidden = isHidden,
    )
}

/** Release dates are looked up ahead, and the title can be dropped or taken out of the library after that. */
internal fun List<LibraryUpcomingEpisode>.stillFollowed(
    libraryItems: List<LibraryItem>,
    isDropped: (type: String, id: String) -> Boolean,
): List<LibraryUpcomingEpisode> {
    val savedKeys = libraryItems.mapTo(HashSet()) { item -> profileTitleKey(item.type, item.id) }
    return filter { episode ->
        val item = episode.item
        profileTitleKey(item.type, item.id) in savedKeys && !isDropped(item.type, item.id)
    }
}

/** Finds a title in the history and the library when those keep it under the id of another service. */
private class ProfileKnownTitles(
    watchedItems: List<WatchedItem>,
    libraryItems: List<LibraryItem>,
    private val idSiblings: Map<String, Set<String>>,
) {
    private val watchedByKey = watchedItems.groupBy { item -> profileTitleKey(item.type, item.id) }
    private val watchedByName = watchedItems
        .filter { item -> item.name.isNotBlank() }
        .groupBy { item -> profileNameKey(item.type, item.name) }
    private val savedByKey = buildMap<String, MutableList<LibraryItem>> {
        libraryItems.forEach { item ->
            item.titleKeys().forEach { key -> getOrPut(key) { mutableListOf() } += item }
        }
    }

    fun savedAs(entry: WatchProgressEntry): List<LibraryItem> =
        entry.titleKeys().flatMap { key -> savedByKey[key].orEmpty() }.distinct()

    fun watchedAs(entry: WatchProgressEntry, saved: List<LibraryItem>): List<WatchedItem> {
        val byId = (entry.titleKeys() + saved.flatMap(LibraryItem::titleKeys))
            .flatMap { key -> watchedByKey[key].orEmpty() }
        // One service has one id per title, so the same name there is another title. Between two it is this one.
        val namespace = entry.parentMetaId.idNamespace()
        val byName = if (namespace in tasteSeparateSeasonIds) {
            emptyList()
        } else {
            watchedByName[profileNameKey(entry.parentMetaType, entry.title)].orEmpty().filter { item ->
                item.id.idNamespace().let { other -> other != namespace && other !in tasteSeparateSeasonIds }
            }
        }
        return (byId + byName).distinct()
    }

    private fun WatchProgressEntry.titleKeys(): Set<String> =
        (idSiblings.validSiblingIds(parentMetaId) + listOfNotNull(videoSeriesId(videoId)))
            .mapTo(HashSet()) { id -> profileTitleKey(parentMetaType, id) }
}

private fun profileTitleKey(type: String, id: String): String =
    "${type.profileCompletedContentKind()}:${id.trim()}"

private fun profileNameKey(type: String, name: String): String =
    "${type.profileCompletedContentKind()}:${name.trim().lowercase()}"

private fun String.idNamespace(): String = substringBefore(':', missingDelimiterValue = "").trim().lowercase()

private fun LibraryItem.titleKeys(): Set<String> {
    val kind = type.profileCompletedContentKind() ?: return emptySet()
    return profileTasteIdAliases(kind = kind, id = id.trim(), imdbId = imdbId, tmdbId = tmdbId, traktId = traktId) +
        profileTitleKey(type, id)
}

// Playing a dropped title takes it off that list again, so what is still on it was not resumed.
private fun LibraryItem.isDropped(): Boolean =
    status == TrackingListStatus.DROPPED || listKeys.any { key -> key.endsWith(DROPPED_LIST_SUFFIX) }

private fun LibraryItem.isCompletedSince(entry: WatchProgressEntry): Boolean {
    val isCompleted = status == TrackingListStatus.COMPLETED ||
        listKeys.any { key -> key.endsWith(COMPLETED_LIST_SUFFIX) }
    return isCompleted && (statusUpdatedAt <= 0L || entry.isOver(statusUpdatedAt))
}

private fun WatchProgressEntry.isFinishedSince(
    watched: List<WatchedItem>,
    fullyWatchedSeriesKeys: Set<String>,
): Boolean {
    if (parentMetaType.profileCompletedContentKind() == "movie") {
        return watched.any { item -> isOver(item.markedAtEpochMs) }
    }
    val isFullyWatched = watchedItemKeys(type = parentMetaType, id = parentMetaId).any(fullyWatchedSeriesKeys::contains) ||
        watched.any { item ->
            item.isWholeSeries() || watchedItemKeys(type = item.type, id = item.id).any(fullyWatchedSeriesKeys::contains)
        }
    if (isFullyWatched) {
        // Playing on after the last mark is watching it again.
        val lastMark = watched.maxOfOrNull(WatchedItem::markedAtEpochMs)
        return lastMark == null || isOver(lastMark)
    }
    val season = seasonNumber ?: return false
    val episode = episodeNumber ?: return false
    return watched.any { item ->
        if (!item.isEpisode) return@any false
        val position = compareValuesBy(item.season to item.episode, season to episode, { it.first }, { it.second })
        when {
            position == 0 -> isOver(item.markedAtEpochMs)
            position > 0 -> item.markedAtEpochMs > lastUpdatedEpochMs
            else -> false
        }
    }
}

/** Marked as a whole. Under "tv" that can also be a live channel. */
private fun WatchedItem.isWholeSeries(): Boolean =
    season == null && episode == null && !type.equals("tv", ignoreCase = true)

private fun WatchProgressEntry.isOver(finishedAtEpochMs: Long): Boolean =
    finishedAtEpochMs >= lastUpdatedEpochMs - FINISHED_TOLERANCE_MS
