@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package com.nuvio.app.features.settings

import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Badges that just reached a new level. */
internal data class ProfileLevelUp(
    val profileId: Int,
    val milestones: List<ProfileMilestone>,
)

/** What can bring a badge further. */
internal data class ProfileActivity(
    val progress: List<WatchProgressEntry> = emptyList(),
    val watchedItems: List<WatchedItem> = emptyList(),
    val fullyWatchedSeriesKeys: Set<String> = emptySet(),
    val libraryItems: List<LibraryItem> = emptyList(),
    val watchRecord: ProfileWatchRecord = ProfileWatchRecord(),
)

/** Something is often saved in several steps, and the screen that was just opened should be there first. */
private const val LEVEL_UP_DELAY_MS = 1_500L

/**
 * Finds new badge levels while the profile page is closed, so they can be told right away. The page shows
 * the ones it finds itself, and each level is only new to the first of the two that sees it.
 */
internal object ProfileLevelUps {
    private val _pending = MutableStateFlow<ProfileLevelUp?>(null)
    val pending: StateFlow<ProfileLevelUp?> = _pending.asStateFlow()

    private val openPages = MutableStateFlow(0)
    private var checked: Pair<Int, ProfileActivity>? = null

    fun pageOpened() = openPages.update { count -> count + 1 }

    fun pageClosed() = openPages.update { count -> (count - 1).coerceAtLeast(0) }

    fun shown(levelUp: ProfileLevelUp) {
        _pending.compareAndSet(levelUp, null)
    }

    fun clear() {
        _pending.value = null
        checked = null
    }

    suspend fun watch(
        profileId: Int,
        activity: Flow<ProfileActivity> = profileActivity(profileId),
        milestonesNow: suspend (Int) -> List<ProfileMilestone>? = ::profileMilestonesNow,
        wholeSeason: suspend (type: String, id: String, season: Int) -> Set<Int> = ::profileSeasonEpisodes,
        releaseInfo: suspend (type: String, id: String) -> String? = ::profileReleaseInfo,
    ) {
        ProfileWatchRecordRepository.ensureLoaded(profileId)
        combine(activity, openPages.map { count -> count > 0 }.distinctUntilChanged(), ::Pair)
            .debounce(LEVEL_UP_DELAY_MS)
            .collectLatest { (current, isPageOpen) ->
                if (checked == profileId to current) return@collectLatest
                findSecrets(profileId, wholeSeason, releaseInfo)
                if (isPageOpen) return@collectLatest
                findLevels(profileId, milestonesNow)
                checked = profileId to current
            }
    }

    private suspend fun findLevels(profileId: Int, milestonesNow: suspend (Int) -> List<ProfileMilestone>?) {
        // All the levels from before there were badges are shown together when the page is opened.
        if (recordOf(profileId).badges.isEmpty()) return
        val milestones = milestonesNow(profileId) ?: return
        val raised = ProfileWatchRecordRepository.rememberBadges(profileId, milestones)
        if (raised.isEmpty()) return
        _pending.update { waiting ->
            val kinds = raised + waiting
                ?.takeIf { levelUp -> levelUp.profileId == profileId }
                ?.milestones
                .orEmpty()
                .map(ProfileMilestone::kind)
            ProfileLevelUp(profileId, milestones.filter { milestone -> milestone.kind in kinds })
        }
    }

    private suspend fun findSecrets(
        profileId: Int,
        wholeSeason: suspend (type: String, id: String, season: Int) -> Set<Int>,
        releaseInfo: suspend (type: String, id: String) -> String?,
    ) {
        val record = recordOf(profileId)
        if (ProfileSecretBadge.OneSitting !in record.secrets) {
            val isFound = record.finishedLately.profileSeasonsToCheck().any { (key, finished) ->
                val (type, id, season) = key
                isProfileOneSitting(finished = finished, wholeSeason = wholeSeason(type, id, season))
            }
            if (isFound) ProfileWatchRecordRepository.findSecret(profileId, ProfileSecretBadge.OneSitting)
        }
        if (ProfileSecretBadge.TimeWarp !in record.secrets) {
            val movies = record.finishedLately.profileMoviesToCheck()
            if (isProfileTimeWarp(movies.map { movie -> releaseInfo(movie.type, movie.id) })) {
                ProfileWatchRecordRepository.findSecret(profileId, ProfileSecretBadge.TimeWarp)
            }
        }
    }

    private fun recordOf(profileId: Int): ProfileWatchRecord =
        ProfileWatchRecordRepository.records.value[profileId] ?: ProfileWatchRecord()
}

private fun profileActivity(profileId: Int): Flow<ProfileActivity> = combine(
    WatchProgressRepository.uiState.map { state -> state.entries }.distinctUntilChanged(),
    WatchedRepository.uiState.map { state -> state.items }.distinctUntilChanged(),
    WatchedRepository.fullyWatchedSeriesKeys,
    LibraryRepository.uiState.map { state -> state.items }.distinctUntilChanged(),
    ProfileWatchRecordRepository.records
        .map { records ->
            // What was earned or put on brings no badge further.
            records[profileId]?.run {
                ProfileWatchRecord(days = days, lateNights = lateNights, finishedLately = finishedLately)
            } ?: ProfileWatchRecord()
        }
        .distinctUntilChanged(),
    ::ProfileActivity,
)
