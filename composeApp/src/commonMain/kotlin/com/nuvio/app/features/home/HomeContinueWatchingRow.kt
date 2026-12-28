package com.nuvio.app.features.home

import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The Continue Watching row the way the home screen last showed it, for the screens that must agree with it. */
internal data class HomeContinueWatchingRow(
    val profileId: Int,
    val items: List<ContinueWatchingItem>,
    /** What was started when the row was made, also when it has no card of its own. */
    val startedContentIds: Set<String>,
)

internal object HomeContinueWatchingRowHolder {
    private val _row = MutableStateFlow<HomeContinueWatchingRow?>(null)
    val row: StateFlow<HomeContinueWatchingRow?> = _row.asStateFlow()

    fun show(profileId: Int, items: List<ContinueWatchingItem>, startedEntries: List<WatchProgressEntry>) {
        _row.value = HomeContinueWatchingRow(
            profileId = profileId,
            items = items,
            startedContentIds = startedEntries.mapTo(HashSet(), WatchProgressEntry::parentMetaId),
        )
    }

    fun clear() {
        _row.value = null
    }
}
