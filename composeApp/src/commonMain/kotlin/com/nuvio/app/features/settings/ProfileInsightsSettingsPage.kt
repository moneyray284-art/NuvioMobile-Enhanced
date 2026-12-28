@file:OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.nuvio.app.features.settings

import com.nuvio.app.core.ui.background.LocalAppBackgroundActive
import com.nuvio.app.core.ui.background.appBackgroundCover
import com.nuvio.app.core.ui.background.appGlassBackdrop
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import com.nuvio.app.navigation.LocalUseNativeNavigation
import co.touchlab.kermit.Logger
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nuvio.app.core.format.resolveReleaseInfoForDisplay
import com.nuvio.app.core.ui.NuvioSurfaceCard
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.themePalette
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.calendar.CalendarEntry
import com.nuvio.app.features.calendar.CalendarRepository
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaLookupOutcome
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.HomeContinueWatchingRowHolder
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.downloads.DownloadNetworkGuard
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.LibraryUiState
import com.nuvio.app.features.profiles.AvatarRepository
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.profiles.parseHexColor
import com.nuvio.app.features.profiles.profileAvatarImageUrl
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.watched.WatchedClock
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.isEpisode
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.WatchedUiState
import com.nuvio.app.features.watched.watchedItemKey
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressPlaybackSession
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressUiState
import com.nuvio.app.features.watchprogress.isLiveTvEntry
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.datetime.TimeZone
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private val profileInsightsLog = Logger.withTag("ProfileInsights")

internal fun LazyListScope.profileInsightsContent(
    isTablet: Boolean,
    onSwitchProfile: (() -> Unit)?,
    onEditProfile: (() -> Unit)?,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onBack: (() -> Unit)? = null,
) {
    item {
        ProfileInsightsBody(
            isTablet = isTablet,
            onSwitchProfile = onSwitchProfile,
            onEditProfile = onEditProfile,
            onPosterClick = onPosterClick,
            onBack = onBack,
        )
    }
}

@Composable
private fun ProfileInsightsBody(
    isTablet: Boolean,
    onSwitchProfile: (() -> Unit)?,
    onEditProfile: (() -> Unit)?,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onBack: (() -> Unit)? = null,
) {
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val avatars by AvatarRepository.avatars.collectAsStateWithLifecycle()
    remember {
        WatchProgressRepository.ensureLoaded()
        WatchedRepository.ensureLoaded()
    }
    val todayIsoDate = remember { CurrentDateProvider.todayIsoDate() }
    // The shows of the calendar: the saved ones and those that are being watched without being saved.
    val calendarEpisodes by remember {
        CalendarRepository.ensureSourcesLoaded()
        CalendarRepository.upcoming
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(Unit) {
        CalendarRepository.refreshOnTargetChanges()
    }

    LaunchedEffect(Unit) {
        AvatarRepository.fetchAvatars()
    }

    val activeProfile = profileState.activeProfile
    val activeProfileIndex = activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    val avatarItem = remember(activeProfile?.avatarId, avatars) {
        activeProfile
            ?.avatarId
            ?.let { avatarId -> avatars.firstOrNull { avatar -> avatar.id == avatarId } }
    }
    val profileNameFallback = stringResource(Res.string.compose_nav_profile)
    val profileName = activeProfile
        ?.name
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: profileNameFallback
    val continueTitle = stringResource(Res.string.profile_insights_stat_continue)
    val watchedTitle = stringResource(Res.string.profile_insights_stat_watched)
    val completedTitle = stringResource(Res.string.profile_insights_stat_completed)
    val libraryTitle = stringResource(Res.string.profile_insights_stat_library)
    val upcomingTitle = stringResource(Res.string.profile_insights_stat_upcoming)
    val core by produceState(
        ProfileInsightsSnapshotCache.coreFor(activeProfileIndex),
        activeProfileIndex,
        todayIsoDate,
        continueTitle,
        watchedTitle,
        completedTitle,
        libraryTitle,
        upcomingTitle,
    ) {
        val profileIndex = activeProfileIndex
        TrackingSettingsRepository.ensureLoaded()
        combine(
            WatchProgressRepository.uiState.distinctUntilChanged { old, new ->
                old.entries === new.entries && old.hiddenContentIds == new.hiddenContentIds
            },
            WatchedRepository.uiState.map { it.items }.distinctUntilChanged { old, new -> old === new },
            WatchedRepository.fullyWatchedSeriesKeys.distinctUntilChanged { old, new -> old === new },
            LibraryRepository.uiState.map { it.items }.distinctUntilChanged { old, new -> old === new },
            TrackingSettingsRepository.uiState.map { it.continueWatchingDaysCap }.distinctUntilChanged(),
        ) { progress, watchedItems, fullyWatchedKeys, libraryItems, continueWatchingDaysCap ->
            ProfileInsightsCoreInputs(progress, watchedItems, fullyWatchedKeys, libraryItems, continueWatchingDaysCap)
        }
            .debounce(ProfileInsightsCoreDebounceMs)
            .mapLatest { inputs ->
                withContext(Dispatchers.Default) {
                    try {
                        buildProfileInsightsCore(
                            profileIndex = profileIndex,
                            watchProgressState = inputs.progress,
                            watchedState = WatchedUiState(items = inputs.watchedItems),
                            fullyWatchedSeriesKeys = inputs.fullyWatchedSeriesKeys,
                            libraryState = LibraryUiState(items = inputs.libraryItems),
                            continueWatchingCutoffEpochMs =
                                WatchProgressRepository.activeProviderContinueWatchingCutoffEpochMs(
                                    daysCap = inputs.continueWatchingDaysCap,
                                    nowEpochMs = WatchedClock.nowEpochMs(),
                                ),
                            todayIsoDate = todayIsoDate,
                            continueTitle = continueTitle,
                            watchedTitle = watchedTitle,
                            completedTitle = completedTitle,
                            libraryTitle = libraryTitle,
                            upcomingTitle = upcomingTitle,
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        profileInsightsLog.e(error) { "Failed to build profile insights profile=$profileIndex" }
                        null
                    }
                }
            }
            .collect { computed ->
                if (computed != null) {
                    ProfileInsightsSnapshotCache.rememberCore(computed)
                    value = computed
                }
            }
    }
    val activeCore = core?.takeIf { snapshot -> snapshot.profileIndex == activeProfileIndex }
    val homeRow by HomeContinueWatchingRowHolder.row.collectAsStateWithLifecycle()
    val watching = activeCore?.watching
    val watchingItems = remember(watching, homeRow, activeProfileIndex) {
        watching?.matching(homeRow?.takeIf { row -> row.profileId == activeProfileIndex }).orEmpty()
    }
    val upcomingEpisodes = remember(calendarEpisodes, watching) {
        calendarEpisodes.filterNot { entry -> watching?.isDropped(entry.contentType, entry.contentId) == true }
    }
    val titleFacts by ProfileTitleFactsStore.facts.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        ProfileTitleFactsStore.ensureLoaded()
    }
    val watchRecords by ProfileWatchRecordRepository.records.collectAsStateWithLifecycle()
    LaunchedEffect(activeProfileIndex) {
        ProfileWatchRecordRepository.ensureLoaded(activeProfileIndex)
        ProfilePlayedTimeRepository.ensureLoaded(activeProfileIndex)
    }
    val playedTimesByProfile by ProfilePlayedTimeRepository.times.collectAsStateWithLifecycle()
    val watchRecord = watchRecords[activeProfileIndex] ?: ProfileWatchRecord()
    val isPageVisible = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
        .isAtLeast(Lifecycle.State.STARTED)
    // A streak or a weekend can be over by the time the page is looked at again.
    val lookedAt = remember(isPageVisible) {
        profileWatchMoment(WatchedClock.nowEpochMs(), TimeZone.currentSystemDefault())
    }
    var statsSource by remember { mutableStateOf<ProfileInsightsCore?>(null) }
    var statsFacts by remember { mutableStateOf<Map<String, ProfileTitleFacts>?>(null) }
    // Null until it is loaded. Without it the history would count more than it should.
    val countedRecord = remember(watchRecords, activeProfileIndex) { watchRecords[activeProfileIndex]?.counted() }
    var statsRecord by remember { mutableStateOf<ProfileWatchRecord?>(null) }
    val playedTimes = playedTimesByProfile[activeProfileIndex]
    val resolvedStats by produceState(
        ProfileInsightsSnapshotCache.statsFor(activeCore),
        activeCore,
        titleFacts,
        countedRecord,
        playedTimes,
        lookedAt,
    ) {
        val source = activeCore
        if (source == null || countedRecord == null || playedTimes == null) {
            value = null
            return@produceState
        }
        val factsSnapshot = titleFacts
        val computed = withContext(Dispatchers.Default) {
            source.resolveStats(factsSnapshot, countedRecord, playedTimes)
        }
        ProfileInsightsSnapshotCache.rememberStats(source, computed)
        value = computed
        statsSource = source
        statsFacts = factsSnapshot
        statsRecord = countedRecord
    }
    val stats = remember(resolvedStats, watchingItems, upcomingEpisodes) {
        (resolvedStats ?: emptyProfileInsightsStats()).copy(
            continueCount = watchingItems.size,
            upcomingCount = upcomingEpisodes.size,
        )
    }
    val hydrationRequest = activeCore?.hydrationRequest
    var hydratedRequest by remember { mutableStateOf<ProfileTitleHydrationRequest?>(null) }
    LaunchedEffect(hydrationRequest) {
        hydrationRequest?.let { request ->
            ProfileTitleFactsStore.hydrate(request)
            hydratedRequest = request
        }
    }
    val refreshContext = ProfileInsightsRefreshContext(
        profileId = activeProfileIndex,
        hydrationRequest = hydrationRequest,
    )
    SideEffect {
        ProfileInsightsRefresher.bind(refreshContext)
    }
    DisposableEffect(Unit) {
        onDispose { ProfileInsightsRefresher.unbind() }
    }
    val isRefreshing by ProfileInsightsRefresher.isRefreshing.collectAsStateWithLifecycle()
    val refreshedAtByProfile by ProfileTitleFactsStore.refreshedAtByProfile.collectAsStateWithLifecycle()
    val failedFactKeys by ProfileTitleFactsStore.failedKeys.collectAsStateWithLifecycle()
    val failedGenreTitleCount = remember(hydrationRequest, failedFactKeys, titleFacts) {
        hydrationRequest?.genreTargetKeys?.count { key ->
            key in failedFactKeys && titleFacts[key]?.genres.isNullOrEmpty()
        } ?: 0
    }
    val isLoadingFacts by ProfileTitleFactsStore.isLoading.collectAsStateWithLifecycle(false)
    val factsProgress = remember(hydrationRequest, failedFactKeys, titleFacts, isLoadingFacts) {
        // Nothing can be found for some titles. Once nobody is looking any more, nothing is loading either.
        hydrationRequest
            ?.takeIf { isLoadingFacts }
            ?.let { request -> profileTitleFactsProgress(request, titleFacts, failedFactKeys) }
    }
    val emptyCollections = remember(
        continueTitle,
        watchedTitle,
        completedTitle,
        libraryTitle,
        upcomingTitle,
    ) {
        emptyProfileInsightCollections(
            continueTitle = continueTitle,
            watchedTitle = watchedTitle,
            completedTitle = completedTitle,
            libraryTitle = libraryTitle,
            upcomingTitle = upcomingTitle,
        )
    }
    val baseInsightCollections = activeCore?.collections ?: emptyCollections
    val insightCollections = remember(baseInsightCollections, watchingItems, continueTitle, upcomingEpisodes, upcomingTitle) {
        baseInsightCollections + (
            ProfileInsightCollectionKind.Continue to ProfileInsightCollection(
                title = continueTitle,
                subtitle = "",
                items = watchingItems.map(ContinueWatchingItem::toProfileInsightPosterItem),
            )
        ) + (
            ProfileInsightCollectionKind.Upcoming to ProfileInsightCollection(
                title = upcomingTitle,
                subtitle = "",
                items = upcomingEpisodes.map(CalendarEntry::toProfileInsightPosterItem),
            )
        )
    }
    val pinnedFavoritesByProfile by ProfilePinnedFavoritesRepository.favoritesByProfile.collectAsStateWithLifecycle()
    val pinnedFavorites = pinnedFavoritesByProfile[activeProfileIndex].orEmpty()
    LaunchedEffect(activeProfileIndex) {
        ProfilePinnedFavoritesRepository.ensureLoaded(activeProfileIndex)
    }
    val milestones = remember(stats.badgeCounts, watchRecord.badges) {
        buildProfileMilestones(counts = stats.badgeCounts, earned = watchRecord.badges)
    }
    // Two ids can turn out to be one title once its details are known, so nothing is earned before that.
    val badgeCountsSettled = activeCore != null &&
        statsSource === activeCore &&
        statsFacts === titleFacts &&
        statsRecord == countedRecord &&
        hydratedRequest === hydrationRequest &&
        !isLoadingFacts
    var newBadgeLevels by remember(activeProfileIndex) { mutableStateOf<Set<ProfileMilestoneKind>>(emptySet()) }
    // While the page is out of sight the levels are told by ProfileLevelUpHost.
    DisposableEffect(isPageVisible) {
        if (isPageVisible) ProfileLevelUps.pageOpened()
        onDispose { if (isPageVisible) ProfileLevelUps.pageClosed() }
    }
    LaunchedEffect(badgeCountsSettled, milestones, isPageVisible) {
        if (!badgeCountsSettled || !isPageVisible || ProfileTitleFactsStore.facts.value !== statsFacts) return@LaunchedEffect
        activeCore?.let { core -> ProfileWatchRecordRepository.keepHistory(activeProfileIndex, core.watchedAtMs) }
        newBadgeLevels += ProfileWatchRecordRepository.rememberBadges(activeProfileIndex, milestones)
    }
    var selectedMilestone by remember(activeProfileIndex) { mutableStateOf<ProfileMilestoneKind?>(null) }
    var showTopThree by remember { mutableStateOf(false) }
    var showFrames by remember(activeProfileIndex) { mutableStateOf(false) }
    var openedSecret by remember(activeProfileIndex) { mutableStateOf<ProfileSecretChoice?>(null) }
    val onWearFrame: (ProfileAvatarFrame?) -> Unit = { frame ->
        ProfileWatchRecordRepository.wearFrame(activeProfileIndex, frame)
    }
    val avatarLook = ProfileAvatarLook(
        name = profileName,
        imageUrl = remember(activeProfile, avatarItem) {
            activeProfile?.let { profile -> profileAvatarImageUrl(profile, avatarItem) }
        },
        color = activeProfile?.avatarColorHex?.let(::parseHexColor) ?: MaterialTheme.nuvio.colors.accent,
        backgroundColor = avatarItem?.bgColor?.let(::parseHexColor)
            ?: activeProfile?.avatarColorHex?.let(::parseHexColor)
            ?: MaterialTheme.nuvio.colors.accent,
    )
    var selectedInsightCollection by remember { mutableStateOf<ProfileInsightCollection?>(null) }
    LaunchedEffect(activeProfileIndex) {
        selectedInsightCollection = null
        showTopThree = false
    }
    val isCollectionAvailable: (ProfileInsightCollectionKind) -> Boolean = { kind ->
        insightCollections[kind]?.items?.isNotEmpty() == true
    }
    val onCollectionClick: (ProfileInsightCollectionKind) -> Unit = { kind ->
        selectedInsightCollection = insightCollections[kind]
            ?.takeIf { collection -> collection.items.isNotEmpty() }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        ProfileInsightsHero(
            profile = activeProfile,
            profileName = profileName,
            isTablet = isTablet,
            stats = stats,
            isCollectionAvailable = isCollectionAvailable,
            onCollectionClick = onCollectionClick,
            onEditProfile = onEditProfile,
            onSwitchProfile = onSwitchProfile,
            onBack = onBack.takeUnless { isTablet },
            avatar = {
                ProfileHeroAvatar(
                    look = avatarLook,
                    frame = watchRecord.frame,
                    shape = watchRecord.frameShape,
                    isTablet = isTablet,
                    streakDays = stats.streak.currentDays,
                    onClick = { showFrames = true },
                )
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (isTablet) 18.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 14.dp),
        ) {
            ProfileInsightsRefreshStatusRow(
                refreshedAtEpochMs = refreshedAtByProfile[activeProfileIndex],
                failedGenreTitleCount = failedGenreTitleCount,
                factsProgress = factsProgress,
                isRefreshing = isRefreshing,
                onRefresh = ProfileInsightsRefresher::refresh,
            )
            ProfileWatchTimeRow(stats = stats)
            SettingsSection(
                title = stringResource(Res.string.profile_insights_section_favorites),
                isTablet = isTablet,
                actions = {
                    if (pinnedFavorites.isNotEmpty()) {
                        TextButton(onClick = { showTopThree = true }) {
                            Text(
                                text = stringResource(Res.string.profile_insights_favorites_edit),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.nuvio.colors.accent,
                            )
                        }
                    }
                },
            ) {
                ProfilePinnedFavoritesCard(
                    favorites = pinnedFavorites,
                    onFavoriteClick = onPosterClick,
                )
            }
            SettingsSection(
                title = stringResource(Res.string.profile_insights_section_taste),
                isTablet = isTablet,
            ) {
                ProfileTasteCard(
                    stats = stats,
                    titlesByKey = activeCore?.tasteItemsByKey.orEmpty(),
                    factsProgress = factsProgress,
                    onGenreClick = { selectedInsightCollection = it },
                )
            }
            SettingsSection(
                title = stringResource(Res.string.profile_insights_section_milestones),
                isTablet = isTablet,
                actions = {
                    Text(
                        text = stringResource(
                            Res.string.profile_insights_milestones_count,
                            milestones.sumOf(ProfileMilestone::reachedLevels),
                            milestones.sumOf { milestone -> milestone.kind.levels.size },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.nuvio.colors.textMuted,
                    )
                },
            ) {
                ProfileMilestonesRow(
                    milestones = milestones,
                    onMilestoneClick = { milestone -> selectedMilestone = milestone.kind },
                    foundSecrets = watchRecord.secrets,
                    wornFrame = watchRecord.frame,
                    onSecretClick = { secret -> openedSecret = ProfileSecretChoice(secret) },
                )
            }
        }
    }

    if (showTopThree) {
        ProfileTopThreeEditSheet(
            favorites = pinnedFavorites,
            onRemove = { pin ->
                ProfilePinnedFavoritesRepository.saveFavorites(activeProfileIndex, pinnedFavorites - pin)
            },
            onDismiss = { showTopThree = false },
        )
    }

    milestones.firstOrNull { milestone -> milestone.kind == selectedMilestone }?.let { milestone ->
        ProfileMilestoneSheet(
            milestone = milestone,
            isTablet = isTablet,
            wornFrame = watchRecord.frame,
            onWearFrame = onWearFrame,
            onDismiss = { selectedMilestone = null },
        )
    }

    openedSecret?.let { choice ->
        ProfileSecretBadgeSheet(
            secret = choice.secret,
            isTablet = isTablet,
            wornFrame = watchRecord.frame,
            onWearFrame = onWearFrame,
            onDismiss = { openedSecret = null },
        )
    }

    if (showFrames) {
        ProfileFramesSheet(
            look = avatarLook,
            milestones = milestones,
            hasSecretFrame = watchRecord.secrets.isNotEmpty(),
            wornFrame = watchRecord.frame,
            shape = watchRecord.frameShape,
            isTablet = isTablet,
            onWearFrame = onWearFrame,
            onShapeChange = { shape -> ProfileWatchRecordRepository.shapeFrame(activeProfileIndex, shape) },
            onLockedClick = { milestone ->
                showFrames = false
                selectedMilestone = milestone.kind
            },
            onDismiss = { showFrames = false },
        )
    }

    val isPanelOpen = selectedMilestone != null || selectedInsightCollection != null || openedSecret != null ||
        showTopThree || showFrames || watchRecord.newSecrets.isNotEmpty()
    if (newBadgeLevels.isNotEmpty() && !isPanelOpen) {
        ProfileNewLevelsSheet(
            milestones = milestones.filter { milestone -> milestone.kind in newBadgeLevels },
            isTablet = isTablet,
            onDismiss = { newBadgeLevels = emptySet() },
        )
    }

    selectedInsightCollection?.let { collection ->
        ProfileInsightCollectionSheet(
            collection = collection,
            isTablet = isTablet,
            onDismiss = { selectedInsightCollection = null },
            onPosterClick = onPosterClick,
        )
    }

}

/** The hidden badges are all alike, so there is none to name when one of them is opened. */
private class ProfileSecretChoice(val secret: ProfileSecretBadge?)

@Composable
private fun ProfileHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ProfileInsightsHero(
    profile: NuvioProfile?,
    profileName: String,
    isTablet: Boolean,
    stats: ProfileInsightsStats,
    isCollectionAvailable: (ProfileInsightCollectionKind) -> Boolean,
    onCollectionClick: (ProfileInsightCollectionKind) -> Unit,
    onEditProfile: (() -> Unit)?,
    onSwitchProfile: (() -> Unit)?,
    avatar: @Composable () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    if (isTablet) {
        ProfileInsightsHeroBounded(
            profile = profile,
            profileName = profileName,
            stats = stats,
            isCollectionAvailable = isCollectionAvailable,
            onCollectionClick = onCollectionClick,
            onEditProfile = onEditProfile,
            onSwitchProfile = onSwitchProfile,
            avatar = avatar,
        )
    } else {
        ProfileInsightsHeroCinematic(
            profile = profile,
            profileName = profileName,
            stats = stats,
            isCollectionAvailable = isCollectionAvailable,
            onCollectionClick = onCollectionClick,
            onEditProfile = onEditProfile,
            onSwitchProfile = onSwitchProfile,
            avatar = avatar,
            onBack = onBack,
        )
    }
}

@Composable
private fun ProfileInsightsHeroBounded(
    profile: NuvioProfile?,
    profileName: String,
    stats: ProfileInsightsStats,
    isCollectionAvailable: (ProfileInsightCollectionKind) -> Boolean,
    onCollectionClick: (ProfileInsightCollectionKind) -> Unit,
    onEditProfile: (() -> Unit)?,
    onSwitchProfile: (() -> Unit)?,
    avatar: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val accent = profile?.avatarColorHex?.let(::parseHexColor) ?: tokens.colors.accent
    val shape = RoundedCornerShape(34.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 320.dp)
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
    ) {
        if (profile != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .appGlassBackdrop(shape)
                    .background(tokens.colors.surface, shape),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0E1727), accent.copy(alpha = 0.42f), tokens.colors.surface),
                        ),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f), Color.Black.copy(alpha = 0.88f)),
                        startY = 0f,
                        endY = Float.POSITIVE_INFINITY,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            avatar()
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onSwitchProfile != null) {
                    ProfileHeaderIconButton(
                        icon = Icons.Rounded.People,
                        contentDescription = stringResource(Res.string.profile_insights_switch_profile),
                        onClick = onSwitchProfile,
                    )
                }
                Text(
                    text = stringResource(Res.string.profile_insights_title, profileName),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onEditProfile != null) {
                    ProfileHeaderIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = stringResource(Res.string.profile_insights_edit_profile),
                        onClick = onEditProfile,
                    )
                }
            }
            ProfileMetricPillRow(
                stats = stats,
                isCollectionAvailable = isCollectionAvailable,
                onCollectionClick = onCollectionClick,
                centerWhenFits = true,
            )
        }
    }
}

@Composable
private fun ProfileInsightsHeroCinematic(
    profile: NuvioProfile?,
    profileName: String,
    stats: ProfileInsightsStats,
    isCollectionAvailable: (ProfileInsightCollectionKind) -> Boolean,
    onCollectionClick: (ProfileInsightCollectionKind) -> Unit,
    onEditProfile: (() -> Unit)?,
    onSwitchProfile: (() -> Unit)?,
    avatar: @Composable () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.nuvio
    val accent = profile?.avatarColorHex?.let(::parseHexColor) ?: tokens.colors.accent

    val bleedsUnderNativeNavBar = LocalUseNativeNavigation.current
    val floatingChromeTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        BoxWithConstraints(modifier = Modifier.matchParentSize()) {
            if (profile != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .appBackgroundCover(Color.Transparent),
                )
            }
            val leftInset = tokens.spacing.screenHorizontal + 40.dp
            val rightInset = tokens.spacing.screenHorizontal + 160.dp
            val bleedWidth = maxWidth + leftInset + rightInset
            val topExtension = if (bleedsUnderNativeNavBar) 56.dp else 0.dp
            val extendedHeight = maxHeight + topExtension

            Box(
                modifier = Modifier
                    .requiredWidth(bleedWidth)
                    .requiredHeight(extendedHeight)
                    .offset(x = -leftInset, y = -topExtension),
            ) {
                if (profile != null) {
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF0E1727),
                                        accent.copy(alpha = 0.42f),
                                        tokens.colors.surface,
                                    ),
                                ),
                            ),
                    )
                }
                if (!LocalAppBackgroundActive.current) Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.20f),
                                    Color.Black.copy(alpha = 0.88f),
                                ),
                                startY = 0f,
                                endY = Float.POSITIVE_INFINITY,
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 140.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                avatar()
                Text(
                    text = stringResource(Res.string.profile_insights_title, profileName),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            ProfileMetricPillRow(
                stats = stats,
                isCollectionAvailable = isCollectionAvailable,
                onCollectionClick = onCollectionClick,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 18.dp),
                edgeInset = 18.dp,
            )

            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = floatingChromeTop, start = 18.dp),
                ) {
                    ProfileHeaderIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(Res.string.action_back),
                        onClick = onBack,
                    )
                }
                Text(
                    text = stringResource(Res.string.compose_settings_page_profile),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = floatingChromeTop + 9.dp),
                )
            }

            if (onEditProfile != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 140.dp, end = 18.dp),
                ) {
                    ProfileHeaderIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = stringResource(Res.string.profile_insights_edit_profile),
                        onClick = onEditProfile,
                    )
                }
            }

            if (onSwitchProfile != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 140.dp, start = 18.dp),
                ) {
                    ProfileHeaderIconButton(
                        icon = Icons.Rounded.People,
                        contentDescription = stringResource(Res.string.profile_insights_switch_profile),
                        onClick = onSwitchProfile,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileHeroAvatar(
    look: ProfileAvatarLook,
    frame: ProfileAvatarFrame?,
    shape: ProfileFrameShape,
    isTablet: Boolean,
    streakDays: Int,
    onClick: () -> Unit,
) {
    Box(
        // The frame reaches out of the picture, and the name must stay clear of it.
        modifier = Modifier.padding(bottom = if (frame != null) 8.dp else 0.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        ProfileAvatarPicture(
            look = look,
            size = if (isTablet) 92.dp else 78.dp,
            frame = frame,
            shape = shape,
            modifier = Modifier.clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(Res.string.profile_insights_frame_change),
                role = Role.Button,
                onClick = onClick,
            ),
        )
        // Moved by an offset so it takes no room: the header is only as tall as the screen is wide.
        ProfileStreakPill(
            streakDays = streakDays,
            modifier = Modifier.offset(y = if (frame != null) 12.dp else 6.dp),
        )
    }
}

@Composable
private fun ProfileMetricPillRow(
    stats: ProfileInsightsStats,
    isCollectionAvailable: (ProfileInsightCollectionKind) -> Boolean,
    onCollectionClick: (ProfileInsightCollectionKind) -> Unit,
    modifier: Modifier = Modifier,
    edgeInset: Dp = 18.dp,
    centerWhenFits: Boolean = false,
) {
    val pills = listOf(
        ProfileMetricPillSpec(
            icon = Icons.Rounded.PlayArrow,
            value = stats.continueCount.toString(),
            label = stringResource(Res.string.profile_insights_hero_continue),
            collectionKind = ProfileInsightCollectionKind.Continue,
        ),
        ProfileMetricPillSpec(
            icon = Icons.Rounded.CollectionsBookmark,
            value = stats.libraryCount.toString(),
            label = stringResource(Res.string.profile_insights_hero_library),
            collectionKind = ProfileInsightCollectionKind.Library,
        ),
        ProfileMetricPillSpec(
            icon = Icons.Rounded.CalendarMonth,
            value = stats.upcomingCount.toString(),
            label = stringResource(Res.string.profile_insights_hero_upcoming),
            collectionKind = ProfileInsightCollectionKind.Upcoming,
        ),
        ProfileMetricPillSpec(
            icon = Icons.Rounded.Movie,
            value = stats.watchedMovieCount.toString(),
            label = stringResource(Res.string.profile_insights_hero_watched),
            collectionKind = ProfileInsightCollectionKind.Watched,
        ),
        ProfileMetricPillSpec(
            icon = Icons.Rounded.Favorite,
            value = stats.completedCount.toString(),
            label = stringResource(Res.string.profile_insights_stat_completed),
            collectionKind = ProfileInsightCollectionKind.Completed,
        ),
        ProfileMetricPillSpec(
            icon = Icons.Rounded.Tv,
            value = stats.episodesWatchedCount.toString(),
            label = stringResource(Res.string.profile_insights_hero_episodes),
            collectionKind = null,
        ),
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val pillCount = pills.size
        val contentWidth = ProfileMetricPillWidth * pillCount + ProfileMetricPillGap * (pillCount - 1)
        val fits = contentWidth + edgeInset * 2 <= maxWidth
        val pillContent: @Composable () -> Unit = {
            pills.forEach { pill ->
                ProfileMetricPill(
                    spec = pill,
                    onClick = pill.collectionKind
                        ?.takeIf(isCollectionAvailable)
                        ?.let { kind -> { onCollectionClick(kind) } },
                )
            }
        }
        if (fits && centerWhenFits) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ProfileMetricPillGap, Alignment.CenterHorizontally),
            ) { pillContent() }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .profileHorizontalEdgeFade(edgeInset)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(ProfileMetricPillGap),
            ) {
                Spacer(modifier = Modifier.width((edgeInset - ProfileMetricPillGap).coerceAtLeast(0.dp)))
                pillContent()
                Spacer(modifier = Modifier.width((edgeInset - ProfileMetricPillGap).coerceAtLeast(0.dp)))
            }
        }
    }
}

private val ProfileMetricPillWidth = 96.dp
private val ProfileMetricPillGap = 10.dp

private fun Modifier.profileHorizontalEdgeFade(fadeWidth: Dp): Modifier =
    if (fadeWidth <= 0.dp) this else this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = fadeWidth.toPx().coerceAtMost(size.width / 2f)
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    (fade / size.width) to Color.Black,
                    (1f - fade / size.width) to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

private data class ProfileMetricPillSpec(
    val icon: ImageVector,
    val value: String,
    val label: String,
    val collectionKind: ProfileInsightCollectionKind?,
)

@Composable
private fun ProfileMetricPill(
    spec: ProfileMetricPillSpec,
    onClick: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .width(ProfileMetricPillWidth)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = spec.icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Color.White,
        )
        Text(
            text = spec.value,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 14.sp,
                maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
            ),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            text = spec.label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileWatchTimeRow(stats: ProfileInsightsStats) {
    val tokens = MaterialTheme.nuvio
    Surface(
        modifier = Modifier.fillMaxWidth().appGlassBackdrop(tokens.shapes.card),
        color = tokens.colors.surface,
        shape = tokens.shapes.card,
        border = BorderStroke(1.dp, tokens.colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(Res.string.profile_insights_stat_time),
                style = MaterialTheme.typography.titleMedium,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = profileInsightDurationLabel(stats.trackedDurationMs),
                style = MaterialTheme.typography.displayMedium,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = stringResource(Res.string.profile_insights_stat_time_caption),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileInsightCollectionSheet(
    collection: ProfileInsightCollection,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    onPosterClick: ((MetaPreview) -> Unit)?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NuvioModalBottomSheet(
        scrollContent = false,
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        showCloseButton = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTablet) 24.dp else 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ProfileSheetHeader(
                title = collection.title,
                subtitle = stringResource(Res.string.profile_insights_collection_count, collection.items.size),
                sheetState = sheetState,
                onDismiss = onDismiss,
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (isTablet) 132.dp else 104.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(
                    items = collection.items,
                    key = { item -> item.id },
                ) { item ->
                    ProfileInsightPosterTile(
                        item = item,
                        onClick = onPosterClick?.let { callback ->
                            { preview ->
                                onDismiss()
                                callback(preview)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileInsightPosterTile(
    item: ProfileInsightPosterItem,
    onClick: ((MetaPreview) -> Unit)?,
) {
    val tokens = MaterialTheme.nuvio
    val unknownLabel = stringResource(Res.string.generic_unknown)
    val initialImageUrl = remember(item.id, item.imageUrl) {
        item.imageUrl?.trim()?.takeIf { it.isNotBlank() }
    }
    val initialReleaseInfo = remember(item.id, item.releaseInfo) {
        item.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
    }
    val cachedMeta = remember(item.id, item.lookupType, item.lookupId) {
        profileCachedMeta(item.lookupType, item.lookupId)
    }
    val cachedImageUrl = remember(item.id, initialImageUrl, cachedMeta) {
        initialImageUrl ?: cachedMeta.profileMetaArtworkUrl()
    }
    val cachedReleaseInfo = remember(item.id, initialReleaseInfo, cachedMeta) {
        initialReleaseInfo ?: cachedMeta?.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
    }
    var resolvedImageUrl by remember(item.id, cachedImageUrl) {
        mutableStateOf(cachedImageUrl)
    }
    var resolvedReleaseInfo by remember(item.id, cachedReleaseInfo) {
        mutableStateOf(cachedReleaseInfo)
    }
    val storedTitle = item.title.profileDisplayName(item.lookupId)
    val cachedTitle = remember(item.id, storedTitle, cachedMeta) {
        storedTitle ?: cachedMeta?.name.profileDisplayName(item.lookupId)
    }
    var resolvedTitle by remember(item.id, cachedTitle) { mutableStateOf(cachedTitle) }
    var imageFailed by remember(item.id) { mutableStateOf(false) }
    val metaArtwork = remember(item.id, cachedMeta) { cachedMeta.profileMetaArtworkUrl() }

    LaunchedEffect(item.id, item.lookupType, item.lookupId, cachedImageUrl, cachedReleaseInfo, cachedTitle, imageFailed) {
        if (!imageFailed) resolvedImageUrl = cachedImageUrl
        resolvedReleaseInfo = cachedReleaseInfo
        resolvedTitle = cachedTitle
        val needsArtwork = resolvedImageUrl == null || (imageFailed && metaArtwork == null)
        if (!needsArtwork && cachedReleaseInfo != null && cachedTitle != null) return@LaunchedEffect
        val fetched = profileFetchPosterMetadata(item.lookupType, item.lookupId)
        if (needsArtwork) {
            fetched.artwork?.takeIf { it != resolvedImageUrl }?.let { resolvedImageUrl = it }
        }
        resolvedReleaseInfo = cachedReleaseInfo ?: fetched.releaseInfo
        resolvedTitle = cachedTitle ?: fetched.title
    }
    val displayTitle = resolvedTitle ?: item.title

    val cleanType = item.lookupType?.trim()?.takeIf { it.isNotBlank() }
    val cleanId = item.lookupId?.trim()?.takeIf { it.isNotBlank() }
    val displayReleaseInfo = resolveReleaseInfoForDisplay(
        stored = initialReleaseInfo,
        hydrated = resolvedReleaseInfo,
        fallback = unknownLabel,
    )
    val detailLine = listOfNotNull(
        displayReleaseInfo,
        item.secondaryText?.trim()?.takeIf { it.isNotBlank() },
    ).joinToString(" • ")

    Column(
        modifier = if (onClick != null && cleanType != null && cleanId != null) {
            Modifier.clickable {
                onClick(
                    MetaPreview(
                        id = cleanId,
                        type = cleanType,
                        name = displayTitle,
                        poster = resolvedImageUrl,
                        releaseInfo = resolvedReleaseInfo,
                    ),
                )
            }
        } else {
            Modifier
        },
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(15.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (resolvedImageUrl != null) {
                AsyncImage(
                    model = resolvedImageUrl,
                    contentDescription = displayTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    onError = {
                        val fallback = metaArtwork?.takeIf { it != resolvedImageUrl }
                        if (fallback != null) resolvedImageUrl = fallback
                        imageFailed = true
                    },
                )
            } else {
                Text(
                    text = displayTitle.take(1).uppercase(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.colors.textMuted,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        Text(
            text = displayTitle,
            style = MaterialTheme.typography.labelLarge,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = detailLine,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProfileTasteCard(
    stats: ProfileInsightsStats,
    titlesByKey: Map<String, ProfileInsightPosterItem>,
    factsProgress: ProfileTitleFactsProgress? = null,
    onGenreClick: (ProfileInsightCollection) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val genres = stats.tasteGenres.take(PROFILE_TASTE_MAX_GENRES)
    val fallbackType = when (stats.topType) {
        "movie" -> stringResource(Res.string.profile_insights_type_movie)
        "series" -> stringResource(Res.string.profile_insights_type_series)
        null -> null
        else -> stats.topType.fallbackDisplayLabel()
    }
    val headline = when {
        genres.size > 1 -> stringResource(
            Res.string.profile_insights_taste_headline,
            genres[0].label,
            genres[1].label,
        )
        genres.size == 1 -> genres[0].label
        else -> fallbackType ?: stringResource(Res.string.profile_insights_taste_empty)
    }
    val basis = if (genres.isEmpty()) {
        stringResource(Res.string.profile_insights_taste_subtitle)
    } else {
        stringResource(
            Res.string.profile_insights_taste_basis,
            profileTitlesAndTimeLabel(stats.tasteTitleCount, stats.tasteWatchedMs),
        )
    }

    NuvioSurfaceCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = stringResource(Res.string.profile_insights_taste_dna_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.colors.textMuted,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = basis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.colors.textMuted,
                )
                if (genres.isNotEmpty() && factsProgress != null && factsProgress.genresPending) {
                    Text(
                        text = stringResource(
                            Res.string.profile_insights_genre_partial,
                            factsProgress.genreResolved,
                            factsProgress.genreTotal,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.colors.textMuted,
                    )
                }
            }
            if (genres.isNotEmpty()) {
                val cards = genres.map { genre ->
                    val titles = genre.titleKeys.mapNotNull(titlesByKey::get)
                    ProfileTasteSwipeCard(
                        genre = genre.label,
                        percent = genre.share.profilePercentLabel(),
                        summary = profileTitleCountLabel(genre.titleKeys.size),
                        reason = titles.firstOrNull()
                            ?.takeIf { genre.titleKeys.size > 1 }
                            ?.title
                            .profileDisplayName(titles.firstOrNull()?.lookupId)
                            ?.let { title -> stringResource(Res.string.profile_insights_taste_mostly, title) },
                        titles = titles,
                    )
                }
                ProfileTasteSwipeRow(
                    cards = cards,
                    edgePadding = tokens.spacing.cardPadding,
                    onCardClick = { card ->
                        if (card.titles.isNotEmpty()) {
                            onGenreClick(
                                ProfileInsightCollection(title = card.genre, subtitle = "", items = card.titles),
                            )
                        }
                    },
                )
            }
            ProfileTasteBalanceBar(stats = stats)
            ProfileTasteFacts(stats = stats)
        }
    }
}

private const val PROFILE_TASTE_MAX_GENRES = 6

private fun Float.profilePercentLabel(): String = "${(this * 100f).roundToInt().coerceIn(1, 100)}%"

@Composable
private fun profileTitleCountLabel(titleCount: Int): String =
    if (titleCount == 1) {
        stringResource(Res.string.profile_insights_collection_count_single)
    } else {
        stringResource(Res.string.profile_insights_collection_count, titleCount)
    }

@Composable
private fun profileTitlesAndTimeLabel(titleCount: Int, watchedMs: Long): String {
    val titles = profileTitleCountLabel(titleCount)
    return if (watchedMs >= ProfileInsightsMinuteMs) {
        "$titles · ${profileInsightDurationLabel(watchedMs)}"
    } else {
        titles
    }
}

@Composable
private fun ProfileTasteFacts(stats: ProfileInsightsStats) {
    val tokens = MaterialTheme.nuvio
    val facts = listOf(
        stats.recentActivityCount to stringResource(Res.string.profile_insights_taste_fact_week),
        stats.continueCount to stringResource(Res.string.profile_insights_taste_fact_progress),
        stats.libraryCount to stringResource(Res.string.profile_insights_taste_fact_saved),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        facts.forEach { (count, label) ->
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProfileTasteBalanceBar(stats: ProfileInsightsStats) {
    if (stats.typeBalanceLabel == ProfileTasteBalanceLabel.Learning) return
    val tokens = MaterialTheme.nuvio
    val moviePercent = (stats.movieShare * 100f).roundToInt().coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.profile_insights_taste_balance_title),
                style = MaterialTheme.typography.labelMedium,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stats.typeBalanceLabel.localizedLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(tokens.colors.borderSubtle),
        ) {
            val movieLeaning = stats.movieShare >= 0.5f
            val accentBrush = MaterialTheme.themePalette.accentBrush()
            val mutedBrush = SolidColor(tokens.colors.textMuted.copy(alpha = 0.42f))
            Box(
                modifier = Modifier
                    .weight(stats.movieShare.coerceIn(0.05f, 0.95f))
                    .fillMaxSize()
                    .background(if (movieLeaning) accentBrush else mutedBrush),
            )
            Box(
                modifier = Modifier
                    .weight((1f - stats.movieShare).coerceIn(0.05f, 0.95f))
                    .fillMaxSize()
                    .background(if (movieLeaning) mutedBrush else accentBrush),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${stringResource(Res.string.profile_insights_type_movie)} · $moviePercent%",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
            )
            Text(
                text = "${stringResource(Res.string.profile_insights_type_series)} · ${100 - moviePercent}%",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
            )
        }
        stats.movieTitleShare?.let { titleShare ->
            val titlePercent = (titleShare * 100f).roundToInt().coerceIn(0, 100)
            Text(
                text = stringResource(
                    Res.string.profile_insights_type_title_split,
                    titlePercent,
                    100 - titlePercent,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun profileInsightDurationLabel(durationMs: Long): String {
    val totalMinutes = (durationMs / ProfileInsightsMinuteMs).coerceAtLeast(0L)
    if (totalMinutes <= 0L) return stringResource(Res.string.profile_insights_minutes, 0)

    val formatted = if (totalMinutes < 60L) {
        stringResource(Res.string.profile_insights_minutes, totalMinutes.toInt())
    } else {
        val totalHours = (totalMinutes + 30L) / 60L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        when {
            days > 0L && hours > 0L ->
                stringResource(Res.string.profile_insights_days_hours, days.toInt(), hours.toInt())
            days > 0L -> stringResource(Res.string.profile_insights_days, days.toInt())
            else -> stringResource(Res.string.profile_insights_hours, totalHours.toInt())
        }
    }
    return "~$formatted"
}

private class ProfileInsightsCore(
    val profileIndex: Int,
    private val baseStats: ProfileInsightsStats,
    val watching: ProfileWatching,
    val collections: Map<ProfileInsightCollectionKind, ProfileInsightCollection>,
    private val typeBalance: ProfileTypeBalance,
    private val libraryGenresByKey: Map<String, List<String>>,
    private val progressDurationByKey: Map<String, Long>,
    private val watchedDurationRefs: List<ProfileWatchedDurationRef>,
    private val lastActivityByTitleKey: Map<String, Long>,
    private val titleIdentities: List<ProfileTasteIdentity>,
    private val recentActivityKeys: Set<String>,
    private val badgeSources: ProfileBadgeSources,
    val tasteItemsByKey: Map<String, ProfileInsightPosterItem>,
    val hydrationRequest: ProfileTitleHydrationRequest,
) {
    val watchedAtMs: List<Long>
        get() = badgeSources.watchedMoments.map { (_, watchedAt) -> watchedAt }

    suspend fun resolveStats(
        facts: Map<String, ProfileTitleFacts>,
        watchRecord: ProfileWatchRecord,
        playedTimes: Map<String, ProfilePlayedTime>,
    ): ProfileInsightsStats {
        val imdbIdentities = facts.mapNotNull { (key, title) ->
            val (kind, id) = key.profileSplitTitleKey() ?: return@mapNotNull null
            val imdbId = title.imdbId ?: return@mapNotNull null
            ProfileTasteIdentity(key, profileTasteIdAliases(kind = kind, id = id, imdbId = imdbId))
        }
        val canonicalKeys = profileTasteCanonicalKeys(
            (typeBalance.titleKeys + badgeSources.savedTitleKeys).map { key -> ProfileTasteIdentity(key, emptySet()) } +
                titleIdentities +
                imdbIdentities,
        )
        val durationByActivityKey = profileWatchedTimes(
            progressMs = progressDurationByKey,
            lengthMs = profileWatchedLengths(watchedDurationRefs, facts),
            playedTimes = playedTimes,
            canonicalKeys = canonicalKeys,
        )
        currentCoroutineContext().ensureActive()
        val watchedMsByTitle = HashMap<String, Long>()
        durationByActivityKey.forEach { (activityKey, durationMs) ->
            val titleKey = activityKey.profileTasteTitleKeyOfActivity()
            watchedMsByTitle[titleKey] = (watchedMsByTitle[titleKey] ?: 0L) + durationMs
        }
        val movieMs = watchedMsByTitle.filterKeys { key -> key.startsWith("movie:") }.values.sum()
        val totalMs = watchedMsByTitle.values.sum()

        val titles = typeBalance.titleKeys
            .groupBy { key -> canonicalKeys[key] ?: key }
            .map { (canonical, keys) ->
                ProfileTasteTitle(
                    // The key a poster is known for, which need not be the one the time is kept under.
                    key = keys.firstOrNull { key -> tasteItemsByKey[key]?.imageUrl != null } ?: keys.first(),
                    genres = keys
                        .mapNotNull { key -> libraryGenresByKey[key] ?: facts[key]?.genres }
                        .maxByOrNull { genres -> genres.size }
                        .orEmpty(),
                    watchedMs = watchedMsByTitle[canonical] ?: 0L,
                    lastWatchedEpochMs = keys.maxOf { key -> lastActivityByTitleKey[key] ?: 0L },
                    finishedSeries = keys.any(typeBalance.finishedSeriesKeys::contains),
                )
            }
        val counted = titles.filter { title -> title.genres.isNotEmpty() }
        val genres = buildProfileTasteGenres(titles = counted, nowEpochMs = WatchedClock.nowEpochMs())
        val movieTitleShare = titles.takeIf { it.isNotEmpty() }?.let { all ->
            all.count { title -> title.key.startsWith("movie:") }.toFloat() / all.size
        }
        val movieShare = if (totalMs > 0L) movieMs.toFloat() / totalMs else movieTitleShare ?: 0.5f
        val now = WatchedClock.nowEpochMs()
        val streak = computeProfileWatchStreak(
            activityTimestampsMs = watchedAtMs,
            nowEpochMs = now,
            recorded = watchRecord,
        )
        return baseStats.copy(
            streak = streak,
            canonicalTitleKeys = canonicalKeys,
            badgeCounts = badgeSources.count(
                streak = streak,
                canonicalKeys = canonicalKeys,
                genres = profileGenreTitleCounts(counted),
                watchedMs = totalMs,
                nowEpochMs = now,
                watchRecord = watchRecord,
            ),
            trackedDurationMs = totalMs,
            recentActivityCount = profileCanonicalActivityCount(recentActivityKeys, canonicalKeys),
            tasteGenres = genres,
            tasteTitleCount = counted.size,
            tasteWatchedMs = counted.sumOf(ProfileTasteTitle::watchedMs),
            movieShare = movieShare,
            movieTitleShare = movieTitleShare,
            typeBalanceLabel = when {
                titles.isEmpty() -> ProfileTasteBalanceLabel.Learning
                movieShare >= 0.62f -> ProfileTasteBalanceLabel.MovieLeaning
                movieShare <= 0.38f -> ProfileTasteBalanceLabel.SeriesLeaning
                else -> ProfileTasteBalanceLabel.Balanced
            },
        )
    }
}

/** What the badges are counted from, before the ids of one title are brought together. */
private class ProfileBadgeSources(
    /** Movies and episodes with the time they were watched, without the ones that were only marked together. */
    val watchedMoments: List<Pair<String, Long>>,
    private val episodeKeys: Set<String>,
    private val movies: List<ProfileCompletedContentItem>,
    private val completedSeries: List<ProfileCompletedContentItem>,
    val savedTitleKeys: List<String>,
) {
    fun count(
        streak: ProfileWatchStreak,
        canonicalKeys: Map<String, String>,
        genres: List<Pair<String, Int>>,
        watchedMs: Long,
        nowEpochMs: Long,
        watchRecord: ProfileWatchRecord,
    ): ProfileBadgeCounts {
        fun titleCount(keys: List<String>) = keys.mapTo(HashSet()) { key -> canonicalKeys[key] ?: key }.size
        fun List<ProfileCompletedContentItem>.titleKeys() = map { item -> "${item.kind}:${item.id.trim()}" }
        return ProfileBadgeCounts(
            streakDays = streak.currentDays,
            episodes = profileCanonicalActivityCount(episodeKeys, canonicalKeys),
            movies = titleCount(movies.titleKeys()),
            lateNights = streak.lateNights,
            completedSeries = titleCount(completedSeries.titleKeys()),
            savedTitles = titleCount(savedTitleKeys),
            topGenre = genres.firstOrNull()?.first,
            topGenreTitles = genres.firstOrNull()?.second ?: 0,
            genres = genres.size,
            movieDecades = profileDecadeCount(movies.map(ProfileCompletedContentItem::releaseInfo)),
            weekendEpisodes = computeProfileWeekendEpisodes(
                episodes = watchedMoments
                    .filter { (key, _) -> key.startsWith("series:") }
                    .map { (key, watchedAt) -> key.profileCanonicalActivityKey(canonicalKeys) to watchedAt },
                nowEpochMs = nowEpochMs,
                recorded = watchRecord.copy(
                    weekendEpisodes = watchRecord.weekendEpisodes.map { episode ->
                        episode.copy(key = episode.key.profileCanonicalActivityKey(canonicalKeys))
                    },
                ),
            ),
            watchedHours = (watchedMs / PROFILE_HOUR_MS).toInt(),
        )
    }
}

private const val PROFILE_HOUR_MS = 60L * 60_000L

private data class ProfileTitleHydrationRequest(
    val seedKeys: List<String>,
    val genreTitleKeys: List<String>,
    val genreTargetKeys: List<String>,
    val fetchTargetKeys: List<String>,
)

private object ProfileInsightsSnapshotCache {
    private var core: ProfileInsightsCore? = null
    private var statsSource: ProfileInsightsCore? = null
    private var stats: ProfileInsightsStats? = null

    fun coreFor(profileIndex: Int): ProfileInsightsCore? =
        core?.takeIf { snapshot -> snapshot.profileIndex == profileIndex }

    fun rememberCore(snapshot: ProfileInsightsCore) {
        core = snapshot
    }

    fun statsFor(source: ProfileInsightsCore?): ProfileInsightsStats? =
        stats?.takeIf { source != null && statsSource === source }

    fun rememberStats(source: ProfileInsightsCore, resolved: ProfileInsightsStats) {
        statsSource = source
        stats = resolved
    }

    fun clear() {
        core = null
        statsSource = null
        stats = null
    }
}

/** Forgets the numbers the page would open with. */
internal fun clearProfileInsightsSnapshot() = ProfileInsightsSnapshotCache.clear()

private class ProfileInsightsCoreInputs(
    val progress: WatchProgressUiState,
    val watchedItems: List<WatchedItem>,
    val fullyWatchedSeriesKeys: Set<String>,
    val libraryItems: List<LibraryItem>,
    val continueWatchingDaysCap: Int,
)

private const val ProfileInsightsCoreDebounceMs = 300L

private suspend fun buildProfileInsightsCore(
    profileIndex: Int,
    watchProgressState: WatchProgressUiState,
    watchedState: WatchedUiState,
    fullyWatchedSeriesKeys: Set<String>,
    libraryState: LibraryUiState,
    continueWatchingCutoffEpochMs: Long?,
    todayIsoDate: String,
    continueTitle: String,
    watchedTitle: String,
    completedTitle: String,
    libraryTitle: String,
    upcomingTitle: String,
): ProfileInsightsCore {
    val now = WatchedClock.nowEpochMs()
    val recentCutoff = now - ProfileInsightsRecentWindowMs
    val progressEntries = watchProgressState.entries
        .filter(WatchProgressEntry::isProfileInsightProgressEntry)
        .map(WatchProgressEntry::normalizedCompletion)
        .distinctBy { entry ->
            listOf(
                entry.parentMetaType,
                entry.parentMetaId,
                entry.videoId,
                entry.seasonNumber,
                entry.episodeNumber,
            ).joinToString("|")
        }
    currentCoroutineContext().ensureActive()
    val libraryItems = libraryState.items.filter(LibraryItem::isProfileInsightContent)
    val watchedItems = watchedState.items.filter(WatchedItem::isProfileInsightContent)
    val watching = buildProfileWatching(
        progressEntries = watchProgressState.entries,
        watchedItems = watchedItems,
        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
        libraryItems = libraryItems,
        idSiblings = WatchProgressRepository.showIdSiblings(),
        cutoffEpochMs = continueWatchingCutoffEpochMs,
        isHidden = { contentId ->
            contentId in watchProgressState.hiddenContentIds || WatchProgressRepository.isDroppedShow(contentId)
        },
    )
    val watchedBuckets = buildProfileWatchedContentBuckets(
        watchedItems = watchedItems,
        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
        libraryItems = libraryItems,
        progressEntries = progressEntries,
    )
    currentCoroutineContext().ensureActive()
    val completedContentItems = watchedBuckets.completedItems
    val watchedMovieItems = watchedBuckets.watchedMovieItems
    val normalizedTypes = libraryItems.map { item -> item.type } +
        progressEntries.map { entry -> entry.parentMetaType } +
        watchedItems.map { item -> item.type }
    val typeBalance = buildProfileTypeBalance(
        watchedItems = watchedItems,
        progressEntries = progressEntries,
        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
    )
    currentCoroutineContext().ensureActive()
    val libraryGenresByKey = profileLibraryGenresByKey(libraryItems)
    val lastActivityByTitleKey = profileLastActivityByTitleKey(watchedItems, progressEntries)
    val watchedDurationRefs = profileWatchedDurationRefs(watchedItems)
    val trackedTitleKeys = (typeBalance.titleKeys + watchedDurationRefs.map { ref -> ref.titleKey }).distinct()
    val watchedMoments = profileWatchedMoments(watchedItems, progressEntries)
    currentCoroutineContext().ensureActive()
    val upcomingLibraryCount = libraryItems.count { item ->
        item.profileReleaseIsoDate()?.let { releaseDate -> releaseDate >= todayIsoDate } == true
    }

    val baseStats = ProfileInsightsStats(
        continueCount = watching.entries.size,
        watchedMovieCount = watchedMovieItems.size,
        completedCount = completedContentItems.size,
        episodesWatchedCount = watchedItems.profileWatchedEpisodeCount(),
        libraryCount = libraryItems.size,
        trackedDurationMs = 0L,
        recentActivityCount = 0,
        upcomingCount = upcomingLibraryCount,
        topType = normalizedTypes
            .mapNotNull(String::profileNormalizedType)
            .profileMostCommonValue(),
    )

    return ProfileInsightsCore(
        profileIndex = profileIndex,
        baseStats = baseStats,
        watching = watching,
        collections = buildProfileInsightCollections(
            libraryState = libraryState,
            watchedBuckets = watchedBuckets,
            continueTitle = continueTitle,
            watchedTitle = watchedTitle,
            completedTitle = completedTitle,
            libraryTitle = libraryTitle,
            upcomingTitle = upcomingTitle,
        ),
        typeBalance = typeBalance,
        libraryGenresByKey = libraryGenresByKey,
        progressDurationByKey = profileProgressDurationByActivityKey(progressEntries),
        watchedDurationRefs = watchedDurationRefs,
        lastActivityByTitleKey = lastActivityByTitleKey,
        titleIdentities = profileTitleIdentities(libraryItems, watchedItems),
        recentActivityKeys = watchedMoments
            .filter { (_, watchedAt) -> watchedAt >= recentCutoff }
            .mapTo(HashSet()) { (key, _) -> key },
        badgeSources = ProfileBadgeSources(
            watchedMoments = watchedMoments,
            episodeKeys = watchedItems
                .filter { item -> item.type.profileCompletedContentKind() == "series" }
                .mapNotNullTo(HashSet(), WatchedItem::profileActivityKey),
            movies = watchedMovieItems,
            completedSeries = completedContentItems,
            savedTitleKeys = libraryItems.mapNotNull { item ->
                item.type.profileCompletedContentKind()?.let { kind -> "$kind:${item.id.trim()}" }
            },
        ),
        tasteItemsByKey = profileTasteItemsByKey(watchedBuckets, progressEntries),
        hydrationRequest = ProfileTitleHydrationRequest(
            seedKeys = trackedTitleKeys,
            genreTitleKeys = typeBalance.titleKeys,
            genreTargetKeys = typeBalance.titleKeys
                .filter { key -> key !in libraryGenresByKey }
                .sortedByDescending { key -> lastActivityByTitleKey[key] ?: 0L },
            fetchTargetKeys = trackedTitleKeys.sortedByDescending { key -> lastActivityByTitleKey[key] ?: 0L },
        ),
    )
}

private fun buildProfileInsightCollections(
    libraryState: LibraryUiState,
    watchedBuckets: ProfileWatchedContentBuckets,
    continueTitle: String,
    watchedTitle: String,
    completedTitle: String,
    libraryTitle: String,
    upcomingTitle: String,
): Map<ProfileInsightCollectionKind, ProfileInsightCollection> {
    val watchedMovieItems = watchedBuckets.watchedMovieItems
        .asSequence()
        .map { item ->
            ProfileInsightPosterItem(
                id = "watched:${item.kind}:${item.id}",
                title = item.title,
                releaseInfo = item.releaseInfo,
                imageUrl = item.imageUrl,
                lookupType = item.kind,
                lookupId = item.id,
            )
        }
        .toList()

    val completedItems = watchedBuckets.completedItems
        .asSequence()
        .map { item ->
            ProfileInsightPosterItem(
                id = "completed:${item.kind}:${item.id}",
                title = item.title,
                releaseInfo = item.releaseInfo,
                imageUrl = item.imageUrl,
                lookupType = item.kind,
                lookupId = item.id,
            )
        }
        .toList()

    val libraryItems = libraryState.items
        .asSequence()
        .filter(LibraryItem::isProfileInsightContent)
        .sortedByDescending { item -> item.savedAtEpochMs }
        .map { item ->
            ProfileInsightPosterItem(
                id = "library:${item.id}:${item.type}",
                title = item.name.trim().takeIf { it.isNotBlank() } ?: item.id,
                releaseInfo = item.releaseInfo?.trim()?.takeIf { it.isNotBlank() },
                imageUrl = item.poster ?: item.banner,
                lookupType = item.type,
                lookupId = item.id,
            )
        }
        .toList()


    return mapOf(
        ProfileInsightCollectionKind.Continue to ProfileInsightCollection(
            title = continueTitle,
            subtitle = "",
            items = emptyList(),
        ),
        ProfileInsightCollectionKind.Watched to ProfileInsightCollection(
            title = watchedTitle,
            subtitle = "",
            items = watchedMovieItems,
        ),
        ProfileInsightCollectionKind.Completed to ProfileInsightCollection(
            title = completedTitle,
            subtitle = "",
            items = completedItems,
        ),
        ProfileInsightCollectionKind.Library to ProfileInsightCollection(
            title = libraryTitle,
            subtitle = "",
            items = libraryItems,
        ),
        ProfileInsightCollectionKind.Upcoming to ProfileInsightCollection(
            title = upcomingTitle,
            subtitle = "",
            items = emptyList(),
        ),
    )
}

private fun emptyProfileInsightsStats(): ProfileInsightsStats =
    ProfileInsightsStats(
        continueCount = 0,
        watchedMovieCount = 0,
        completedCount = 0,
        episodesWatchedCount = 0,
        libraryCount = 0,
        trackedDurationMs = 0L,
        recentActivityCount = 0,
        upcomingCount = 0,
        topType = null,
    )

private fun emptyProfileInsightCollections(
    continueTitle: String,
    watchedTitle: String,
    completedTitle: String,
    libraryTitle: String,
    upcomingTitle: String,
): Map<ProfileInsightCollectionKind, ProfileInsightCollection> =
    mapOf(
        ProfileInsightCollectionKind.Continue to ProfileInsightCollection(
            title = continueTitle,
            subtitle = "",
            items = emptyList(),
        ),
        ProfileInsightCollectionKind.Watched to ProfileInsightCollection(
            title = watchedTitle,
            subtitle = "",
            items = emptyList(),
        ),
        ProfileInsightCollectionKind.Completed to ProfileInsightCollection(
            title = completedTitle,
            subtitle = "",
            items = emptyList(),
        ),
        ProfileInsightCollectionKind.Library to ProfileInsightCollection(
            title = libraryTitle,
            subtitle = "",
            items = emptyList(),
        ),
        ProfileInsightCollectionKind.Upcoming to ProfileInsightCollection(
            title = upcomingTitle,
            subtitle = "",
            items = emptyList(),
        ),
    )

private data class ProfileWatchedContentBuckets(
    val watchedMovieItems: List<ProfileCompletedContentItem>,
    val completedItems: List<ProfileCompletedContentItem>,
    val ongoingSeriesItems: List<ProfileCompletedContentItem>,
)

private fun buildProfileWatchedContentBuckets(
    watchedItems: List<WatchedItem>,
    fullyWatchedSeriesKeys: Set<String>,
    libraryItems: List<LibraryItem>,
    progressEntries: List<WatchProgressEntry> = emptyList(),
): ProfileWatchedContentBuckets {
    val libraryByContentKey = libraryItems
        .mapNotNull { item ->
            val kind = item.type.profileCompletedContentKind() ?: return@mapNotNull null
            if (!item.isProfileInsightContent()) return@mapNotNull null
            "${kind}:${item.id}" to item
        }
        .toMap()
    val progressByContentKey = progressEntries
        .filter(WatchProgressEntry::isProfileInsightProgressEntry)
        .map(WatchProgressEntry::normalizedCompletion)
        .mapNotNull { entry ->
            val kind = entry.parentMetaType.profileCompletedContentKind() ?: return@mapNotNull null
            if (entry.parentMetaId.isBlank()) return@mapNotNull null
            "${kind}:${entry.parentMetaId}" to entry
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, entries) -> entries.maxByOrNull(WatchProgressEntry::lastUpdatedEpochMs) }

    val eligibleItems = watchedItems
        .asSequence()
        .filter(WatchedItem::isProfileInsightContent)
        .toList()

    val movieItems = eligibleItems
        .asSequence()
        .filter { item -> item.type.profileCompletedContentKind() == "movie" }
        .filterNot { item -> item.season != null || item.episode != null }
        .groupBy { item -> "movie:${item.id}" }
        .mapNotNull { (key, group) ->
            val item = group.maxByOrNull(WatchedItem::markedAtEpochMs) ?: return@mapNotNull null
            val libraryItem = libraryByContentKey[key]
            val progressItem = progressByContentKey[key]
            ProfileCompletedContentItem(
                id = item.id,
                kind = "movie",
                title = item.name.profileDisplayName(item.id)
                    ?: libraryItem?.name.profileDisplayName(item.id)
                    ?: progressItem?.title.profileDisplayName(item.id)
                    ?: item.id,
                releaseInfo = item.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
                    ?: libraryItem?.releaseInfo?.trim()?.takeIf { it.isNotBlank() },
                imageUrl = item.poster
                    ?: libraryItem?.poster
                    ?: libraryItem?.banner
                    ?: progressItem?.profileArtworkUrl(),
                markedAtEpochMs = item.markedAtEpochMs,
            )
        }

    val completedSeriesItems = mutableListOf<ProfileCompletedContentItem>()
    val ongoingSeriesItems = mutableListOf<ProfileCompletedContentItem>()

    eligibleItems
        .asSequence()
        .filter { item -> item.type.profileCompletedContentKind() == "series" }
        .groupBy { item -> "series:${item.id}" }
        .forEach { (key, group) ->
            val topLevelMarker = group
                .filterNot { item -> item.season != null || item.episode != null }
                .maxByOrNull(WatchedItem::markedAtEpochMs)
            val hasTopLevelSeriesMarker = topLevelMarker != null &&
                !topLevelMarker.type.equals("tv", ignoreCase = true)
            val hasFullyWatchedMarker = hasTopLevelSeriesMarker ||
                group.any { item -> watchedItemKey(item.type, item.id) in fullyWatchedSeriesKeys }
            val libraryItem = libraryByContentKey[key]
            val progressItem = progressByContentKey[key]

            if (hasFullyWatchedMarker) {
                val representative = topLevelMarker ?: group.maxByOrNull(WatchedItem::markedAtEpochMs)
                    ?: return@forEach
                completedSeriesItems += ProfileCompletedContentItem(
                    id = representative.id,
                    kind = "series",
                    title = topLevelMarker?.name.profileDisplayName(representative.id)
                        ?: libraryItem?.name.profileDisplayName(representative.id)
                        ?: progressItem?.title.profileDisplayName(representative.id)
                        ?: representative.name.profileDisplayName(representative.id)
                        ?: representative.id,
                    releaseInfo = topLevelMarker?.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
                        ?: libraryItem?.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
                        ?: representative.releaseInfo?.trim()?.takeIf { it.isNotBlank() },
                    imageUrl = topLevelMarker?.poster
                        ?: libraryItem?.poster
                        ?: libraryItem?.banner
                        ?: progressItem?.profileArtworkUrl()
                        ?: representative.poster,
                    markedAtEpochMs = group.maxOf { item -> item.markedAtEpochMs },
                )
            } else {
                val hasEpisodeActivity = group.any { item -> item.season != null && item.episode != null }
                if (!hasEpisodeActivity) return@forEach
                val representative = group.maxByOrNull(WatchedItem::markedAtEpochMs) ?: return@forEach
                ongoingSeriesItems += ProfileCompletedContentItem(
                    id = representative.id,
                    kind = "series",
                    title = libraryItem?.name.profileDisplayName(representative.id)
                        ?: progressItem?.title.profileDisplayName(representative.id)
                        ?: representative.name.profileDisplayName(representative.id)
                        ?: representative.id,
                    releaseInfo = libraryItem?.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
                        ?: representative.releaseInfo?.trim()?.takeIf { it.isNotBlank() },
                    imageUrl = libraryItem?.poster
                        ?: libraryItem?.banner
                        ?: progressItem?.profileArtworkUrl()
                        ?: representative.poster,
                    markedAtEpochMs = group.maxOf { item -> item.markedAtEpochMs },
                )
            }
        }

    return ProfileWatchedContentBuckets(
        watchedMovieItems = movieItems.sortedByDescending(ProfileCompletedContentItem::markedAtEpochMs),
        completedItems = completedSeriesItems.sortedByDescending(ProfileCompletedContentItem::markedAtEpochMs),
        ongoingSeriesItems = ongoingSeriesItems.sortedByDescending(ProfileCompletedContentItem::markedAtEpochMs),
    )
}
private fun List<WatchedItem>.profileWatchedEpisodeCount(): Int =
    asSequence()
        .filter { item -> item.type.profileCompletedContentKind() == "series" }
        .filter { item -> item.season != null && item.episode != null }
        .map { item -> Triple(item.id, item.season, item.episode) }
        .distinct()
        .count()

internal fun WatchProgressEntry.isProfileInsightProgressEntry(): Boolean =
    parentMetaType.profileCompletedContentKind() != null &&
        !isLiveTvEntry() &&
        !isAddonChannel() &&
        !parentMetaId.isLikelyProfileLiveTvValue() &&
        !title.isLikelyProfileLiveTvValue()

/** Add-ons call a live channel "tv", which other places use for a series. A channel has no episode. */
private fun WatchProgressEntry.isAddonChannel(): Boolean =
    parentMetaType.profileCompletedContentKind() == "series" &&
        seasonNumber == null &&
        episodeNumber == null &&
        (
            contentType.equals("tv", ignoreCase = true) ||
                parentMetaType.equals("tv", ignoreCase = true) ||
                title.isBlank() ||
                title.trim().equals(parentMetaId.trim(), ignoreCase = true)
            )

internal fun WatchProgressEntry.profileTrackedDurationMs(): Long {
    val effectiveDurationMs = if (durationMs > 0L) {
        durationMs
    } else {
        profileFallbackDurationMs(
            kind = parentMetaType.profileCompletedContentKind(),
            isEpisode = isEpisode,
        )
    }
    if (effectiveDurationMs <= 0L) return lastPositionMs.coerceAtLeast(0L)
    if (isEffectivelyCompleted) return effectiveDurationMs
    if (lastPositionMs > 0L) return lastPositionMs.coerceIn(0L, effectiveDurationMs)
    val explicitPercent = normalizedProgressPercent ?: return 0L
    return (effectiveDurationMs * (explicitPercent / 100f)).toLong().coerceIn(0L, effectiveDurationMs)
}

internal fun profileProgressDurationByActivityKey(
    progressEntries: List<WatchProgressEntry>,
): Map<String, Long> {
    val durationByKey = HashMap<String, Long>()
    progressEntries.forEach { entry ->
        val key = entry.profileActivityKey() ?: return@forEach
        val durationMs = entry.profileTrackedDurationMs()
        if (durationMs > (durationByKey[key] ?: 0L)) durationByKey[key] = durationMs
    }
    return durationByKey
}

private class ProfileWatchedDurationRef(
    val activityKey: String,
    val titleKey: String,
    val isMovie: Boolean,
    val season: Int?,
    val episode: Int?,
)

private fun profileWatchedDurationRefs(watchedItems: List<WatchedItem>): List<ProfileWatchedDurationRef> {
    val seenKeys = HashSet<String>()
    return watchedItems.mapNotNull { item ->
        val activityKey = item.profileActivityKey() ?: return@mapNotNull null
        if (!seenKeys.add(activityKey)) return@mapNotNull null
        val kind = item.type.profileCompletedContentKind() ?: return@mapNotNull null
        ProfileWatchedDurationRef(
            activityKey = activityKey,
            titleKey = "$kind:${item.id.trim()}",
            isMovie = kind == "movie",
            season = item.season,
            episode = item.episode,
        )
    }
}

private fun ProfileWatchedDurationRef.estimatedDurationMs(facts: ProfileTitleFacts?): Long {
    val minutes = when {
        isMovie && season == null && episode == null ->
            facts?.runtimeMinutes?.toLong() ?: ProfileInsightsFallbackMovieMinutes
        !isMovie && season != null && episode != null ->
            facts?.episodeRuntimeMinutes?.get(profileEpisodeKey(season, episode))?.toLong()
                ?: profileUsualEpisodeMinutes(facts?.runtimeMinutes)
        else -> return 0L
    }
    return minutes * ProfileInsightsMinuteMs
}

/**
 * For an episode without a length of its own. A longer show says so itself, and more than this is the length of all
 * its episodes together. A shorter one keeps the estimate, since the time someone has must not shrink by itself.
 */
internal fun profileUsualEpisodeMinutes(showMinutes: Int?): Long =
    showMinutes?.toLong()
        ?.takeIf { minutes -> minutes in ProfileInsightsFallbackEpisodeMinutes..ProfileInsightsLongestEpisodeMinutes }
        ?: ProfileInsightsFallbackEpisodeMinutes

private fun profileWatchedLengths(
    watchedDurationRefs: List<ProfileWatchedDurationRef>,
    facts: Map<String, ProfileTitleFacts>,
): Map<String, Long> =
    watchedDurationRefs.associate { ref -> ref.activityKey to ref.estimatedDurationMs(facts[ref.titleKey]) }

private fun buildProfileTypeBalance(
    watchedItems: List<WatchedItem>,
    progressEntries: List<WatchProgressEntry>,
    fullyWatchedSeriesKeys: Set<String>,
): ProfileTypeBalance {
    val watchedMovieIds = mutableSetOf<String>()
    val completedSeriesIds = mutableSetOf<String>()
    val engagedEpisodesBySeries = mutableMapOf<String, MutableSet<String>>()

    watchedItems.forEach { item ->
        val id = item.id.trim().takeIf { it.isNotBlank() } ?: return@forEach
        when (item.type.profileCompletedContentKind()) {
            "movie" -> if (item.season == null && item.episode == null) watchedMovieIds += id
            "series" -> {
                if (item.season != null && item.episode != null) {
                    engagedEpisodesBySeries.getOrPut(id) { mutableSetOf() } += "${item.season}:${item.episode}"
                } else if (!item.type.equals("tv", ignoreCase = true)) {
                    completedSeriesIds += id
                }
                if (watchedItemKey(item.type, item.id) in fullyWatchedSeriesKeys) {
                    completedSeriesIds += id
                }
            }
        }
    }
    progressEntries.forEach { entry ->
        val id = entry.parentMetaId.trim().takeIf { it.isNotBlank() } ?: return@forEach
        when (entry.parentMetaType.profileCompletedContentKind()) {
            "movie" -> if (entry.isEffectivelyCompleted) watchedMovieIds += id
            "series" -> {
                val season = entry.seasonNumber
                val episode = entry.episodeNumber
                if (season != null && episode != null && entry.profileTrackedDurationMs() > 0L) {
                    engagedEpisodesBySeries.getOrPut(id) { mutableSetOf() } += "$season:$episode"
                }
            }
        }
    }

    val engagedSeriesIds = completedSeriesIds + engagedEpisodesBySeries
        .filterValues { episodes -> episodes.size >= PROFILE_SERIES_MIN_ENGAGED_EPISODES }
        .keys

    return ProfileTypeBalance(
        movieTitleIds = watchedMovieIds.toSet(),
        seriesTitleIds = engagedSeriesIds.toSet(),
        finishedSeriesIds = completedSeriesIds.toSet(),
    )
}

private const val PROFILE_SERIES_MIN_ENGAGED_EPISODES = 2

private data class ProfileTypeBalance(
    val movieTitleIds: Set<String>,
    val seriesTitleIds: Set<String>,
    val finishedSeriesIds: Set<String>,
) {
    val titleKeys: List<String> =
        movieTitleIds.map { id -> "movie:$id" } + seriesTitleIds.map { id -> "series:$id" }

    val finishedSeriesKeys: Set<String> = finishedSeriesIds.mapTo(HashSet()) { id -> "series:$id" }
}

private fun WatchProgressEntry.profileArtworkUrl(): String? =
    poster?.takeIf { it.isNotBlank() }
        ?: background?.takeIf { it.isNotBlank() }
        ?: episodeThumbnail?.takeIf { it.isNotBlank() }

internal data class ProfilePosterMetadata(
    val artwork: String?,
    val releaseInfo: String?,
    val title: String?,
)

private suspend fun profileMetaOf(type: String, id: String): MetaDetails? {
    profileCachedMeta(type, id)?.let { meta -> return meta }
    for ((lookupType, lookupId) in profileMetaLookupCandidates(type, id)) {
        try {
            MetaDetailsRepository.fetch(type = lookupType, id = lookupId)?.let { meta -> return meta }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            profileInsightsLog.w(error) { "Failed to look up a finished title" }
        }
    }
    return null
}

/** Every episode of a season, the ones that are still to come too. */
internal suspend fun profileSeasonEpisodes(type: String, id: String, season: Int): Set<Int> =
    profileMetaOf(type, id)
        ?.videos
        .orEmpty()
        .filter { video -> video.season == season }
        .mapNotNullTo(HashSet()) { video -> video.episode }

internal suspend fun profileReleaseInfo(type: String, id: String): String? = profileMetaOf(type, id)?.releaseInfo

/** More titles than this without details are left for the profile page to look up. */
private const val PROFILE_LEVEL_LOOKUPS_MAX = 25

/** The badges as the profile page would count them, or null while too little is known about the titles. */
internal suspend fun profileMilestonesNow(profileId: Int): List<ProfileMilestone>? {
    if (ProfileRepository.activeProfileId != profileId) return null
    TrackingSettingsRepository.ensureLoaded()
    val core = withContext(Dispatchers.Default) {
        buildProfileInsightsCore(
            profileIndex = profileId,
            watchProgressState = WatchProgressRepository.uiState.value,
            watchedState = WatchedRepository.uiState.value,
            fullyWatchedSeriesKeys = WatchedRepository.fullyWatchedSeriesKeys.value,
            libraryState = LibraryRepository.uiState.value,
            continueWatchingCutoffEpochMs = null,
            todayIsoDate = CurrentDateProvider.todayIsoDate(),
            continueTitle = "",
            watchedTitle = "",
            completedTitle = "",
            libraryTitle = "",
            upcomingTitle = "",
        )
    }
    ProfileTitleFactsStore.ensureLoaded()
    val request = core.hydrationRequest
    if (ProfileTitleFactsStore.missingCount(request.fetchTargetKeys) > PROFILE_LEVEL_LOOKUPS_MAX) return null
    ProfileTitleFactsStore.hydrate(request)
    if (ProfileTitleFactsStore.resumeAtEpochMs.value != null || ProfileRepository.activeProfileId != profileId) return null
    val facts = ProfileTitleFactsStore.facts.value
    ProfileWatchRecordRepository.keepHistory(profileId, core.watchedAtMs)
    val record = ProfileWatchRecordRepository.records.value[profileId] ?: ProfileWatchRecord()
    ProfilePlayedTimeRepository.ensureLoaded(profileId)
    val playedTimes = ProfilePlayedTimeRepository.times.value[profileId].orEmpty()
    val stats = withContext(Dispatchers.Default) { core.resolveStats(facts, record, playedTimes) }
    return buildProfileMilestones(counts = stats.badgeCounts, earned = record.badges)
}

internal suspend fun profileFetchPosterMetadata(type: String?, id: String?): ProfilePosterMetadata {
    var artwork: String? = null
    var releaseInfo: String? = null
    var title: String? = null

    for ((lookupType, lookupId) in profileMetaLookupCandidates(type, id)) {
        val meta = MetaDetailsRepository.peek(type = lookupType, id = lookupId)
            ?: runCatching {
                MetaDetailsRepository.fetch(type = lookupType, id = lookupId)
            }.onFailure { error ->
                profileInsightsLog.w(error) {
                    "Failed to hydrate profile metadata for $lookupType/$lookupId"
                }
            }.getOrNull()

        if (meta != null) {
            artwork = artwork ?: meta.profileMetaArtworkUrl()
            releaseInfo = releaseInfo ?: meta.releaseInfo?.trim()?.takeIf { it.isNotBlank() }
            title = title ?: meta.name.trim().takeIf { it.isNotBlank() && !it.looksLikeProfileContentId(id) }
            if (artwork != null && releaseInfo != null && title != null) {
                return ProfilePosterMetadata(artwork, releaseInfo, title)
            }
        }
    }

    return ProfilePosterMetadata(artwork, releaseInfo, title)
}

private val profileContentIdRegex = Regex("^(tt\\d+|(tmdb|tvdb|kitsu|mal|anilist|anidb|trakt)[:_-]\\S+)$", RegexOption.IGNORE_CASE)

private fun String.looksLikeProfileContentId(id: String?): Boolean {
    val value = trim()
    return value.equals(id?.trim(), ignoreCase = true) || profileContentIdRegex.matches(value)
}

private fun String?.profileDisplayName(id: String?): String? =
    this?.trim()?.takeIf { it.isNotBlank() && !it.looksLikeProfileContentId(id) }

internal fun MetaDetails?.profileMetaArtworkUrl(): String? =
    this?.poster?.trim()?.takeIf { it.isNotBlank() }
        ?: this?.background?.trim()?.takeIf { it.isNotBlank() }

private fun profileMetaLookupCandidates(type: String?, id: String?): List<Pair<String, String>> {
    val cleanId = id?.trim()?.takeIf { it.isNotBlank() } ?: return emptyList()
    val cleanType = type?.trim()?.takeIf { it.isNotBlank() } ?: return emptyList()
    val normalizedKind = cleanType.profileCompletedContentKind()

    val typeCandidates = buildList {
        add(cleanType)
        normalizedKind?.let(::add)
        when (normalizedKind) {
            "movie" -> add("film")
            "series" -> {
                add("tv")
                add("show")
                add("tvshow")
            }
        }
    }
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }

    return typeCandidates.map { candidateType -> candidateType to cleanId }
}

/** The movies and episodes finished, and when. One that was only started is not watched yet. */
private fun profileWatchedMoments(
    watchedItems: List<WatchedItem>,
    progressEntries: List<WatchProgressEntry>,
): List<Pair<String, Long>> =
    watchedItems
        // The mark a whole series gets is not one more thing watched.
        .filter { item -> item.isEpisode || item.type.profileCompletedContentKind() == "movie" }
        .mapNotNull { item -> item.profileActivityKey()?.let { key -> key to item.markedAtEpochMs } }
        .profileWatchedOneByOne() +
        progressEntries
            .filter(WatchProgressEntry::isEffectivelyCompleted)
            .mapNotNull { entry -> entry.profileActivityKey()?.let { key -> key to entry.lastUpdatedEpochMs } }

internal fun WatchedItem.profileActivityKey(): String? = profileActivityKey(type, id, season, episode)

internal fun WatchProgressEntry.profileActivityKey(): String? =
    profileActivityKey(parentMetaType, parentMetaId, seasonNumber, episodeNumber)

/** The episode of a playback as the badges count it. A movie is none. */
internal fun WatchProgressPlaybackSession.profilePlayingEpisode(durationMs: Long): ProfilePlayingEpisode? =
    profileActivityKey(parentMetaType, parentMetaId, seasonNumber, episodeNumber)
        ?.takeIf { key -> key.startsWith("series:") }
        ?.let { key -> ProfilePlayingEpisode(key, durationMs) }

/** One key for a movie or an episode, whether it was marked, played or synced. A series as a whole has none. */
private fun profileActivityKey(type: String, id: String, season: Int?, episode: Int?): String? {
    val kind = type.profileCompletedContentKind() ?: return null
    if (kind == "series" && (season == null || episode == null)) return null
    val contentId = id.trim().takeIf { it.isNotBlank() } ?: return null
    return "$kind:$contentId:${season ?: -1}:${episode ?: -1}"
}

private fun profileFallbackDurationMs(kind: String?, isEpisode: Boolean): Long = when {
    kind == null -> 0L
    kind == "movie" && !isEpisode -> ProfileInsightsFallbackMovieMinutes * ProfileInsightsMinuteMs
    kind == "series" && isEpisode -> ProfileInsightsFallbackEpisodeMinutes * ProfileInsightsMinuteMs
    else -> 0L
}

internal fun profileCachedMeta(type: String?, id: String?): MetaDetails? {
    for ((lookupType, lookupId) in profileMetaLookupCandidates(type, id)) {
        MetaDetailsRepository.peek(type = lookupType, id = lookupId)?.let { return it }
    }
    return null
}

private fun profileParseRuntimeMinutes(value: String?): Int? {
    val runtime = value?.trim()?.takeIf { it.isNotBlank() } ?: return null

    profileHourMinuteColonRegex.matchEntire(runtime)?.let { match ->
        val hours = match.groupValues[1].toIntOrNull() ?: return null
        val minutes = match.groupValues[2].toIntOrNull() ?: return null
        return ((hours * 60) + minutes).coerceAtLeast(0)
    }

    val hoursToken = profileHourTokenRegex.find(runtime)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val minutesToken = profileMinuteTokenRegex.find(runtime)?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (hoursToken != null || minutesToken != null) {
        return (((hoursToken ?: 0).coerceAtLeast(0) * 60) + (minutesToken ?: 0).coerceAtLeast(0))
    }

    return profileDigitsOnlyRegex.matchEntire(runtime)
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?.coerceAtLeast(0)
}

private fun profileLastActivityByTitleKey(
    watchedItems: List<WatchedItem>,
    progressEntries: List<WatchProgressEntry>,
): Map<String, Long> {
    val lastActivity = HashMap<String, Long>()
    fun record(kind: String?, id: String, epochMs: Long) {
        val cleanKind = kind ?: return
        val key = "$cleanKind:${id.trim()}"
        if (epochMs > (lastActivity[key] ?: Long.MIN_VALUE)) lastActivity[key] = epochMs
    }
    watchedItems.forEach { item -> record(item.type.profileCompletedContentKind(), item.id, item.markedAtEpochMs) }
    progressEntries.forEach { entry ->
        record(entry.parentMetaType.profileCompletedContentKind(), entry.parentMetaId, entry.lastUpdatedEpochMs)
    }
    return lastActivity
}

private fun profileLibraryGenresByKey(libraryItems: List<LibraryItem>): Map<String, List<String>> =
    libraryItems
        .mapNotNull { item ->
            val kind = item.type.profileCompletedContentKind() ?: return@mapNotNull null
            val genres = item.genres.profileCleanGenres()
            if (genres.isEmpty()) null else "$kind:${item.id.trim()}" to genres
        }
        .toMap()

private fun profileTitleIdentities(
    libraryItems: List<LibraryItem>,
    watchedItems: List<WatchedItem>,
): List<ProfileTasteIdentity> = buildList {
    watchedItems.forEach { item ->
        val kind = item.type.profileCompletedContentKind() ?: return@forEach
        if (kind != "movie" || item.season != null || item.episode != null) return@forEach
        val nameAlias = profileTasteMovieNameAlias(item.name, item.releaseInfo) ?: return@forEach
        add(ProfileTasteIdentity("$kind:${item.id.trim()}", setOf(nameAlias)))
    }
    libraryItems.forEach { item ->
        val kind = item.type.profileCompletedContentKind() ?: return@forEach
        val aliases = profileTasteIdAliases(
            kind = kind,
            id = item.id.trim(),
            imdbId = item.imdbId,
            tmdbId = item.tmdbId,
            traktId = item.traktId,
        )
        if (aliases.isNotEmpty()) add(ProfileTasteIdentity("$kind:${item.id.trim()}", aliases))
    }
}

/** The poster and name of every title that can stand behind a genre. */
private fun profileTasteItemsByKey(
    watchedBuckets: ProfileWatchedContentBuckets,
    progressEntries: List<WatchProgressEntry>,
): Map<String, ProfileInsightPosterItem> = buildMap {
    progressEntries.sortedBy(WatchProgressEntry::lastUpdatedEpochMs).forEach { entry ->
        val kind = entry.parentMetaType.profileCompletedContentKind() ?: return@forEach
        val id = entry.parentMetaId.trim().takeIf { it.isNotBlank() } ?: return@forEach
        put(
            "$kind:$id",
            ProfileInsightPosterItem(
                id = "taste:$kind:$id",
                title = entry.title.trim().takeIf { it.isNotBlank() } ?: id,
                imageUrl = entry.profileArtworkUrl(),
                lookupType = kind,
                lookupId = id,
            ),
        )
    }
    val watched = watchedBuckets.watchedMovieItems + watchedBuckets.completedItems + watchedBuckets.ongoingSeriesItems
    watched.forEach { item ->
        val id = item.id.trim()
        val key = "${item.kind}:$id"
        put(
            key,
            ProfileInsightPosterItem(
                id = "taste:$key",
                title = item.title,
                releaseInfo = item.releaseInfo,
                imageUrl = item.imageUrl ?: get(key)?.imageUrl,
                lookupType = item.kind,
                lookupId = id,
            ),
        )
    }
}

private class ProfileTitleFacts(
    val genres: List<String>,
    val runtimeMinutes: Int?,
    val episodeRuntimeMinutes: Map<Long, Int>,
    val resolvedAtEpochMs: Long,
    val partial: Boolean = false,
    val imdbId: String? = null,
)

private fun profileEpisodeKey(season: Int, episode: Int): Long =
    (season.toLong() shl 32) or (episode.toLong() and 0xFFFFFFFFL)

private fun profileEpisodeKeySeason(key: Long): Int = (key shr 32).toInt()

private fun profileEpisodeKeyEpisode(key: Long): Int = key.toInt()

private fun MetaDetails.toProfileTitleFacts(
    resolvedAtEpochMs: Long,
    partial: Boolean = false,
): ProfileTitleFacts =
    ProfileTitleFacts(
        genres = if (partial) emptyList() else genres.profileCleanGenres(),
        runtimeMinutes = profileParseRuntimeMinutes(runtime)?.takeIf { minutes -> minutes > 0 },
        episodeRuntimeMinutes = buildMap {
            videos.forEach { video ->
                val season = video.season ?: return@forEach
                val episode = video.episode ?: return@forEach
                val minutes = video.runtime?.takeIf { it > 0 } ?: return@forEach
                val key = profileEpisodeKey(season, episode)
                if (key !in this) put(key, minutes)
            }
        },
        resolvedAtEpochMs = resolvedAtEpochMs,
        partial = partial,
        imdbId = imdbId?.trim()?.takeIf { it.isNotBlank() },
    )

private fun String.profileSplitTitleKey(): Pair<String, String>? {
    val kind = substringBefore(':', missingDelimiterValue = "").takeIf { it.isNotBlank() } ?: return null
    val id = substringAfter(':', missingDelimiterValue = "").takeIf { it.isNotBlank() } ?: return null
    return kind to id
}

@Serializable
private data class StoredProfileTitleFacts(
    @SerialName("v") val version: Int = PROFILE_TITLE_FACTS_STORAGE_VERSION,
    @SerialName("t") val titles: Map<String, StoredProfileTitle> = emptyMap(),
    @SerialName("f") val failures: Map<String, Long> = emptyMap(),
    @SerialName("u") val refreshedAtByProfile: Map<String, Long> = emptyMap(),
    @SerialName("s") val fullSnapshotAtByProfile: Map<String, Long> = emptyMap(),
    @SerialName("b") val budgetWindowStartedAtEpochMs: Long = 0L,
    @SerialName("n") val fetchesInWindow: Int = 0,
)

@Serializable
private data class StoredProfileTitle(
    @SerialName("g") val genres: List<String> = emptyList(),
    @SerialName("r") val runtimeMinutes: Int? = null,
    @SerialName("e") val episodeRuntimes: List<Int> = emptyList(),
    @SerialName("a") val resolvedAtEpochMs: Long = 0L,
    @SerialName("p") val partial: Boolean = false,
    @SerialName("i") val imdbId: String? = null,
)

private const val PROFILE_TITLE_FACTS_STORAGE_VERSION = 1

private fun ProfileTitleFacts.toStored(): StoredProfileTitle =
    StoredProfileTitle(
        genres = genres,
        runtimeMinutes = runtimeMinutes,
        episodeRuntimes = buildList(episodeRuntimeMinutes.size * 3) {
            episodeRuntimeMinutes.forEach { (key, minutes) ->
                add(profileEpisodeKeySeason(key))
                add(profileEpisodeKeyEpisode(key))
                add(minutes)
            }
        },
        resolvedAtEpochMs = resolvedAtEpochMs,
        partial = partial,
        imdbId = imdbId?.trim()?.takeIf { it.isNotBlank() },
    )

private fun StoredProfileTitle.toFacts(): ProfileTitleFacts =
    ProfileTitleFacts(
        genres = genres.profileCleanGenres(),
        runtimeMinutes = runtimeMinutes,
        episodeRuntimeMinutes = buildMap {
            var index = 0
            while (index + 2 < episodeRuntimes.size) {
                put(profileEpisodeKey(episodeRuntimes[index], episodeRuntimes[index + 1]), episodeRuntimes[index + 2])
                index += 3
            }
        },
        resolvedAtEpochMs = resolvedAtEpochMs,
        partial = partial,
        imdbId = imdbId?.trim()?.takeIf { it.isNotBlank() },
    )

private object ProfileTitleFactsStore {
    private const val FETCH_CONCURRENCY = 4
    private const val PUBLISH_BATCH_SIZE = 8
    private const val SEED_YIELD_INTERVAL = 48
    private const val SAVE_DEBOUNCE_MS = 1_500L

    private const val FACTS_MAX_AGE_MS = 30L * 24L * 60L * 60L * 1000L

    private const val FAILURE_RETRY_AFTER_MS = 3L * 24L * 60L * 60L * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private const val FETCH_BUDGET_PER_WINDOW_WIFI = 500
    private const val FETCH_BUDGET_PER_WINDOW_CELLULAR = 150
    private const val FETCH_BUDGET_WINDOW_MS = 60L * 60_000L
    private var budgetWindowStartedAtEpochMs = 0L
    private var fetchesInWindow = 0
    private var pausedUntilEpochMs = 0L
    private var lastRequest: ProfileTitleHydrationRequest? = null
    private var resumeJob: Job? = null
    private val fullSnapshotAtByProfile = mutableMapOf<Int, Long>()

    private val _resumeAtEpochMs = MutableStateFlow<Long?>(null)
    val resumeAtEpochMs: StateFlow<Long?> = _resumeAtEpochMs.asStateFlow()

    private val activeHydrations = MutableStateFlow(0)

    /** Details are being fetched, or will be once a pause is over. */
    val isLoading: Flow<Boolean> = combine(activeHydrations, _resumeAtEpochMs) { active, resumeAt ->
        active > 0 || resumeAt != null
    }.distinctUntilChanged()

    private fun fetchBudgetPerWindow(): Int =
        if (DownloadNetworkGuard.isOnWifi()) FETCH_BUDGET_PER_WINDOW_WIFI else FETCH_BUDGET_PER_WINDOW_CELLULAR

    private val _facts = MutableStateFlow<Map<String, ProfileTitleFacts>>(emptyMap())
    val facts: StateFlow<Map<String, ProfileTitleFacts>> = _facts.asStateFlow()

    private val failures = mutableMapOf<String, Long>()
    private val _failedKeys = MutableStateFlow<Set<String>>(emptySet())
    val failedKeys: StateFlow<Set<String>> = _failedKeys.asStateFlow()

    private val _refreshedAtByProfile = MutableStateFlow<Map<Int, Long>>(emptyMap())
    val refreshedAtByProfile: StateFlow<Map<Int, Long>> = _refreshedAtByProfile.asStateFlow()

    private val attemptedFetchKeys = mutableSetOf<String>()

    private var loaded = false
    private var loading: Deferred<StoredProfileTitleFacts?>? = null
    private var saveJob: Job? = null

    suspend fun ensureLoaded() {
        if (loaded) return
        val job = loading ?: ioScope.async { readFromDisk() }.also { loading = it }
        val stored = job.await()
        if (loaded) return
        loaded = true
        loading = null
        if (stored == null) return
        val restored = stored.titles.mapValues { (_, title) -> title.toFacts() }
        _facts.value = restored + _facts.value
        stored.failures.forEach { (key, failedAt) ->
            if (key !in failures) failures[key] = failedAt
        }
        syncFailedKeys()
        val restoredRefreshes = stored.refreshedAtByProfile.mapNotNull { (profileId, refreshedAt) ->
            profileId.toIntOrNull()?.let { it to refreshedAt }
        }.toMap()
        _refreshedAtByProfile.value = restoredRefreshes + _refreshedAtByProfile.value
        stored.fullSnapshotAtByProfile.forEach { (profileId, snapshotAt) ->
            val index = profileId.toIntOrNull() ?: return@forEach
            if (index !in fullSnapshotAtByProfile) fullSnapshotAtByProfile[index] = snapshotAt
        }
        if (stored.budgetWindowStartedAtEpochMs > budgetWindowStartedAtEpochMs) {
            budgetWindowStartedAtEpochMs = stored.budgetWindowStartedAtEpochMs
            fetchesInWindow = maxOf(fetchesInWindow, stored.fetchesInWindow)
        }
    }

    fun onAppForegrounded() {
        val resumeAt = _resumeAtEpochMs.value ?: return
        resumeJob?.cancel()
        resumeJob = null
        scheduleResume(resumeAt)
    }

    fun missingCount(keys: List<String>): Int =
        keys.count { key -> _facts.value[key]?.partial != false && key !in failures }

    fun fullSnapshotAt(profileId: Int): Long? = fullSnapshotAtByProfile[profileId]

    fun markFullSnapshot(profileId: Int, snapshotAtEpochMs: Long) {
        fullSnapshotAtByProfile[profileId] = snapshotAtEpochMs
        scheduleSave()
    }

    suspend fun clearAll() {
        ensureLoaded()
        resumeJob?.cancel()
        resumeJob = null
        _resumeAtEpochMs.value = null
        _facts.value = emptyMap()
        failures.clear()
        attemptedFetchKeys.clear()
        budgetWindowStartedAtEpochMs = WatchedClock.nowEpochMs()
        fetchesInWindow = 0
        syncFailedKeys()
        scheduleSave()
        lastRequest?.let { request -> mainScope.launch { hydrate(request) } }
    }

    fun clearFailures() {
        if (failures.isEmpty()) return
        failures.keys.forEach(attemptedFetchKeys::remove)
        failures.clear()
        syncFailedKeys()
        scheduleSave()
    }

    fun markRefreshed(profileId: Int, refreshedAtEpochMs: Long) {
        _refreshedAtByProfile.value = _refreshedAtByProfile.value + (profileId to refreshedAtEpochMs)
        scheduleSave()
    }

    private fun syncFailedKeys() {
        _failedKeys.value = failures.keys.toSet()
    }

    suspend fun hydrate(request: ProfileTitleHydrationRequest) {
        lastRequest = request
        activeHydrations.update { it + 1 }
        try {
            ensureLoaded()
            seedFromMetaCache(request.seedKeys)
            fetchMissingFacts(request.fetchTargetKeys)
        } finally {
            activeHydrations.update { it - 1 }
        }
    }

    private fun ProfileTitleFacts?.isStale(now: Long): Boolean =
        this == null || now - resolvedAtEpochMs > FACTS_MAX_AGE_MS

    private fun ProfileTitleFacts?.needsFetch(now: Long): Boolean =
        this == null || partial || isStale(now)

    private suspend fun seedFromMetaCache(keys: List<String>) {
        val now = WatchedClock.nowEpochMs()
        val pending = mutableMapOf<String, ProfileTitleFacts>()
        keys.forEachIndexed { index, key ->
            if (index > 0 && index % SEED_YIELD_INTERVAL == 0) yield()
            val stored = _facts.value[key]
            if (stored != null && (!stored.partial || !stored.isStale(now))) return@forEachIndexed
            val (kind, id) = key.profileSplitTitleKey() ?: return@forEachIndexed
            profileCachedMeta(kind, id)?.let { meta -> pending[key] = meta.toProfileTitleFacts(now, partial = true) }
        }
        publish(pending)
    }

    private suspend fun fetchMissingFacts(keys: List<String>) {
        val now = WatchedClock.nowEpochMs()
        if (now < pausedUntilEpochMs) {
            scheduleResume(pausedUntilEpochMs)
            return
        }
        if (now - budgetWindowStartedAtEpochMs >= FETCH_BUDGET_WINDOW_MS) {
            budgetWindowStartedAtEpochMs = now
            fetchesInWindow = 0
        }
        val candidates = keys.filter { key ->
            key !in attemptedFetchKeys &&
                _facts.value[key].needsFetch(now) &&
                failures[key]?.let { failedAt -> now - failedAt < FAILURE_RETRY_AFTER_MS } != true
        }
        if (candidates.isEmpty()) {
            _resumeAtEpochMs.value = null
            return
        }
        val remainingBudget = fetchBudgetPerWindow() - fetchesInWindow
        if (remainingBudget <= 0) {
            scheduleResume(budgetWindowStartedAtEpochMs + FETCH_BUDGET_WINDOW_MS)
            return
        }
        val targets = candidates.take(remainingBudget)
        val pending = mutableMapOf<String, ProfileTitleFacts>()
        val permits = Semaphore(FETCH_CONCURRENCY)
        try {
            coroutineScope {
                targets.forEach { key ->
                    launch {
                        permits.withPermit {
                            if (WatchedClock.nowEpochMs() < pausedUntilEpochMs) return@withPermit
                            val (kind, id) = key.profileSplitTitleKey() ?: return@withPermit
                            if (!attemptedFetchKeys.add(key)) return@withPermit
                            fetchesInWindow += 1
                            var settled = false
                            try {
                                val outcome = MetaDetailsRepository.fetchLightweight(type = kind, id = id)
                                settled = true
                                when (outcome) {
                                    is MetaLookupOutcome.Loaded -> {
                                        if (failures.remove(key) != null) syncFailedKeys()
                                        pending[key] = outcome.meta.toProfileTitleFacts(WatchedClock.nowEpochMs())
                                        if (pending.size >= PUBLISH_BATCH_SIZE) publish(pending)
                                    }
                                    is MetaLookupOutcome.Throttled -> {
                                        attemptedFetchKeys.remove(key)
                                        pausedUntilEpochMs = maxOf(pausedUntilEpochMs, outcome.retryAtEpochMs)
                                    }
                                    MetaLookupOutcome.Unavailable -> attemptedFetchKeys.remove(key)
                                    MetaLookupOutcome.Failed -> recordFailure(key)
                                }
                            } catch (error: CancellationException) {
                                throw error
                            } catch (error: Throwable) {
                                settled = true
                                recordFailure(key)
                                profileInsightsLog.w(error) { "Failed to hydrate title facts for $kind/$id" }
                            } finally {
                                if (!settled) attemptedFetchKeys.remove(key)
                            }
                        }
                    }
                }
            }
        } finally {
            publish(pending)
        }
        scheduleSave()
        val afterRun = WatchedClock.nowEpochMs()
        when {
            pausedUntilEpochMs > afterRun -> scheduleResume(pausedUntilEpochMs)
            candidates.size > targets.size -> scheduleResume(budgetWindowStartedAtEpochMs + FETCH_BUDGET_WINDOW_MS)
            else -> _resumeAtEpochMs.value = null
        }
    }

    private fun scheduleResume(atEpochMs: Long) {
        if (resumeJob?.isActive == true) return
        _resumeAtEpochMs.value = atEpochMs
        resumeJob = mainScope.launch {
            delay((atEpochMs - WatchedClock.nowEpochMs()).coerceAtLeast(1_000L))
            _resumeAtEpochMs.value = null
            lastRequest?.let { request -> hydrate(request) }
        }
    }

    private fun recordFailure(key: String) {
        failures[key] = WatchedClock.nowEpochMs()
        syncFailedKeys()
        scheduleSave()
    }

    private fun publish(pending: MutableMap<String, ProfileTitleFacts>) {
        if (pending.isEmpty()) return
        _facts.value = _facts.value + pending
        pending.clear()
        scheduleSave()
    }

    private fun scheduleSave() {
        if (!loaded) return
        val factsSnapshot = _facts.value
        val failuresSnapshot = failures.toMap()
        val refreshedSnapshot = _refreshedAtByProfile.value
        val fullSnapshotTimes = fullSnapshotAtByProfile.toMap()
        val budgetStartedAt = budgetWindowStartedAtEpochMs
        val budgetUsed = fetchesInWindow
        saveJob?.cancel()
        saveJob = ioScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            writeToDisk(factsSnapshot, failuresSnapshot, refreshedSnapshot, fullSnapshotTimes, budgetStartedAt, budgetUsed)
        }
    }

    private fun readFromDisk(): StoredProfileTitleFacts? =
        try {
            ProfileTitleFactsStorage.load()
                ?.takeIf { it.isNotBlank() }
                ?.let { payload -> json.decodeFromString(StoredProfileTitleFacts.serializer(), payload) }
                ?.takeIf { stored -> stored.version == PROFILE_TITLE_FACTS_STORAGE_VERSION }
        } catch (error: Throwable) {
            profileInsightsLog.w(error) { "Discarding unreadable profile title facts cache" }
            null
        }

    private fun writeToDisk(
        factsSnapshot: Map<String, ProfileTitleFacts>,
        failuresSnapshot: Map<String, Long>,
        refreshedSnapshot: Map<Int, Long>,
        fullSnapshotTimes: Map<Int, Long>,
        budgetStartedAt: Long,
        budgetUsed: Int,
    ) {
        val now = WatchedClock.nowEpochMs()
        val stored = StoredProfileTitleFacts(
            titles = factsSnapshot.mapValues { (_, facts) -> facts.toStored() },
            failures = failuresSnapshot.filterValues { failedAt -> now - failedAt < FAILURE_RETRY_AFTER_MS },
            refreshedAtByProfile = refreshedSnapshot.mapKeys { (profileId, _) -> profileId.toString() },
            fullSnapshotAtByProfile = fullSnapshotTimes.mapKeys { (profileId, _) -> profileId.toString() },
            budgetWindowStartedAtEpochMs = budgetStartedAt,
            fetchesInWindow = budgetUsed,
        )
        try {
            ProfileTitleFactsStorage.save(json.encodeToString(StoredProfileTitleFacts.serializer(), stored))
        } catch (error: Throwable) {
            profileInsightsLog.w(error) { "Failed to persist profile title facts cache" }
        }
    }
}

private class ProfileTitleFactsProgress(
    val detailsResolved: Int,
    val detailsTotal: Int,
    val detailsPending: Boolean,
    val genreResolved: Int,
    val genreTotal: Int,
    val genresPending: Boolean,
)

private fun profileTitleFactsProgress(
    request: ProfileTitleHydrationRequest,
    facts: Map<String, ProfileTitleFacts>,
    failedKeys: Set<String>,
): ProfileTitleFactsProgress {
    fun isFetched(key: String) = facts[key]?.partial == false
    val detailsResolved = request.fetchTargetKeys.count(::isFetched)
    val detailsFailed = request.fetchTargetKeys.count { key -> !isFetched(key) && key in failedKeys }
    val genreTargets = request.genreTargetKeys.toHashSet()
    val genreResolved = request.genreTitleKeys.count { key -> key !in genreTargets || isFetched(key) }
    val genreFailed = request.genreTitleKeys.count { key -> key in genreTargets && !isFetched(key) && key in failedKeys }
    return ProfileTitleFactsProgress(
        detailsResolved = detailsResolved,
        detailsTotal = request.fetchTargetKeys.size,
        detailsPending = detailsResolved + detailsFailed < request.fetchTargetKeys.size,
        genreResolved = genreResolved,
        genreTotal = request.genreTitleKeys.size,
        genresPending = genreResolved + genreFailed < request.genreTitleKeys.size,
    )
}

internal suspend fun clearProfileInsightTitleFacts() {
    ProfileTitleFactsStore.clearAll()
}

internal fun resumeProfileInsightTitleFacts() {
    ProfileTitleFactsStore.onAppForegrounded()
}

private class ProfileInsightsRefreshContext(
    val profileId: Int,
    val hydrationRequest: ProfileTitleHydrationRequest?,
)

private object ProfileInsightsRefresher {
    private const val COOLDOWN_MS = 30_000L
    private const val FULL_SNAPSHOT_INTERVAL_MS = 24L * 60L * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var context: ProfileInsightsRefreshContext? = null
    private var job: Job? = null
    private var lastStartedAtEpochMs = 0L

    fun bind(context: ProfileInsightsRefreshContext) {
        this.context = context
    }

    fun unbind() {
        context = null
    }

    fun refresh() {
        val target = context ?: return
        if (job?.isActive == true) return
        val now = WatchedClock.nowEpochMs()
        if (now - lastStartedAtEpochMs < COOLDOWN_MS) return
        lastStartedAtEpochMs = now
        job = scope.launch {
            _isRefreshing.value = true
            try {
                ProfileTitleFactsStore.ensureLoaded()
                ProfileTitleFactsStore.clearFailures()
                val lastFullSnapshotAt = ProfileTitleFactsStore.fullSnapshotAt(target.profileId)
                val fullSnapshot = lastFullSnapshotAt == null || now - lastFullSnapshotAt >= FULL_SNAPSHOT_INTERVAL_MS
                coroutineScope {
                    launch {
                        runRefreshStep("watched") {
                            if (fullSnapshot) {
                                WatchedRepository.forceSnapshotRefreshFromServer(target.profileId)
                            } else {
                                WatchedRepository.pullFromServer(target.profileId)
                            }
                        }
                    }
                    launch {
                        runRefreshStep("progress") {
                            if (fullSnapshot) {
                                WatchProgressRepository.forceSnapshotRefreshFromServer(target.profileId)
                            } else {
                                WatchProgressRepository.pullFromServer(target.profileId)
                            }
                        }
                    }
                    launch {
                        runRefreshStep("calendar") {
                            CalendarRepository.expireAll()
                            CalendarRepository.refresh()
                        }
                    }
                    launch {
                        runRefreshStep("titles") { target.hydrationRequest?.let { ProfileTitleFactsStore.hydrate(it) } }
                    }
                }
                if (fullSnapshot) ProfileTitleFactsStore.markFullSnapshot(target.profileId, now)
                ProfileTitleFactsStore.markRefreshed(target.profileId, WatchedClock.nowEpochMs())
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    private suspend fun runRefreshStep(name: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            profileInsightsLog.w(error) { "Profile insights refresh step failed: $name" }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileInsightsPullToRefresh(
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    if (enabled) {
        val isRefreshing by ProfileInsightsRefresher.isRefreshing.collectAsStateWithLifecycle()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = ProfileInsightsRefresher::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            content()
        }
    } else {
        content()
    }
}

@Composable
private fun ProfileInsightsRefreshStatusRow(
    refreshedAtEpochMs: Long?,
    failedGenreTitleCount: Int,
    factsProgress: ProfileTitleFactsProgress?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val resumeAtEpochMs by ProfileTitleFactsStore.resumeAtEpochMs.collectAsStateWithLifecycle()
    val now by produceState(WatchedClock.nowEpochMs()) {
        while (true) {
            delay(60_000L)
            value = WatchedClock.nowEpochMs()
        }
    }
    val statusText = when {
        isRefreshing -> stringResource(Res.string.profile_insights_refreshing)
        refreshedAtEpochMs == null -> stringResource(Res.string.profile_insights_pull_to_refresh)
        else -> {
            val elapsedMinutes = ((now - refreshedAtEpochMs).coerceAtLeast(0L) / ProfileInsightsMinuteMs).toInt()
            when {
                elapsedMinutes < 1 -> stringResource(Res.string.profile_insights_updated_just_now)
                elapsedMinutes < 60 -> stringResource(Res.string.profile_insights_updated_minutes, elapsedMinutes)
                elapsedMinutes < 24 * 60 -> stringResource(Res.string.profile_insights_updated_hours, elapsedMinutes / 60)
                else -> stringResource(Res.string.profile_insights_updated_days, elapsedMinutes / (24 * 60))
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (factsProgress != null && factsProgress.detailsPending) {
                val resumeInMinutes = resumeAtEpochMs
                    ?.let { resumeAt -> ((resumeAt - now + ProfileInsightsMinuteMs - 1) / ProfileInsightsMinuteMs).toInt() }
                    ?.takeIf { minutes -> minutes > 0 }
                Text(
                    text = if (resumeInMinutes != null) {
                        stringResource(
                            Res.string.profile_insights_details_progress_paused,
                            factsProgress.detailsResolved,
                            factsProgress.detailsTotal,
                            resumeInMinutes,
                        )
                    } else {
                        stringResource(
                            Res.string.profile_insights_details_progress,
                            factsProgress.detailsResolved,
                            factsProgress.detailsTotal,
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (failedGenreTitleCount > 0 && !isRefreshing) {
                Text(
                    text = if (failedGenreTitleCount == 1) {
                        stringResource(Res.string.profile_insights_genre_failures_single)
                    } else {
                        stringResource(Res.string.profile_insights_genre_failures, failedGenreTitleCount)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = onRefresh,
            enabled = !isRefreshing,
            modifier = Modifier.size(36.dp),
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tokens.colors.textMuted,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(Res.string.profile_insights_refresh),
                    modifier = Modifier.size(20.dp),
                    tint = tokens.colors.textMuted,
                )
            }
        }
    }
}

private fun LibraryItem.profileReleaseIsoDate(): String? =
    releaseInfo.profileExtractIsoDate()

private fun String?.profileExtractIsoDate(): String? {
    val value = this?.trim().orEmpty()
    if (value.isBlank()) return null

    if (value.length >= 10) {
        for (start in 0..(value.length - 10)) {
            val candidate = value.substring(start, start + 10)
            if (candidate.isIsoDateCandidate()) return candidate
        }
    }

    val normalized = value
        .replace(',', ' ')
        .replace('.', ' ')
        .replace('/', ' ')
        .replace('-', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    val tokens = normalized.split(' ').filter(String::isNotBlank)
    val yearIndex = tokens.indexOfFirst { token ->
        token.length == 4 && token.all(Char::isDigit) && token.toIntOrNull() in 1000..9999
    }
    if (yearIndex < 0) return null

    val year = tokens[yearIndex].toInt()
    val monthBefore = tokens.getOrNull(yearIndex - 1)?.profileMonthNumber()
    val monthAfter = tokens.getOrNull(yearIndex + 1)?.profileMonthNumber()
    val month = monthBefore ?: monthAfter ?: 12
    val dayBefore = tokens.getOrNull(yearIndex - 1)?.toIntOrNull()?.takeIf { it in 1..31 }
    val dayAfterOne = tokens.getOrNull(yearIndex + 1)?.toIntOrNull()?.takeIf { it in 1..31 }
    val dayAfterTwo = tokens.getOrNull(yearIndex + 2)?.toIntOrNull()?.takeIf { it in 1..31 }
    val day = when {
        monthBefore != null -> dayBefore ?: 1
        monthAfter != null -> dayAfterTwo ?: 1
        else -> dayAfterOne ?: 31
    }.coerceAtMost(profileDaysInMonth(year, month))

    return "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

private fun String.isIsoDateCandidate(): Boolean =
    length == 10 &&
        this[4] == '-' &&
        this[7] == '-' &&
        take(4).all(Char::isDigit) &&
        substring(5, 7).all(Char::isDigit) &&
        substring(8, 10).all(Char::isDigit)

private fun String.profileMonthNumber(): Int? =
    when (trim().lowercase().take(3)) {
        "jan", "oca" -> 1
        "feb", "şub", "sub" -> 2
        "mar" -> 3
        "apr", "nis" -> 4
        "may", "mai" -> 5
        "jun", "haz" -> 6
        "jul", "tem" -> 7
        "aug", "ağu", "agu" -> 8
        "sep", "eyl" -> 9
        "oct", "eki" -> 10
        "nov", "kas" -> 11
        "dec", "ara" -> 12
        else -> null
    }

private fun profileDaysInMonth(year: Int, month: Int): Int =
    when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        else -> 31
    }

private fun String.profileNormalizedType(): String? =
    when (trim().lowercase()) {
        "movie", "film" -> "movie"
        "series", "show", "tv", "tvshow", "anime" -> "series"
        "" -> null
        else -> trim().lowercase()
    }

internal fun String.profileCompletedContentKind(): String? =
    when (trim().lowercase()) {
        "live-tv", "livetv", "live_tv", "channel", "tv-channel", "tv_channel", "iptv", "m3u", "stalker" -> null
        "movie", "film" -> "movie"
        "series", "show", "tv", "tvshow", "anime" -> "series"
        else -> null
    }

internal fun LibraryItem.isProfileInsightContent(): Boolean =
    type.profileCompletedContentKind() != null &&
        !id.isLikelyProfileLiveTvValue() &&
        !name.isLikelyProfileLiveTvValue()

private fun WatchedItem.isProfileInsightContent(): Boolean =
    type.profileCompletedContentKind() != null &&
        !id.isLikelyProfileLiveTvValue() &&
        !name.isLikelyProfileLiveTvValue()

private fun String.isLikelyProfileLiveTvValue(): Boolean {
    val value = trim().lowercase()
    return value.startsWith("http://") ||
        value.startsWith("https://") ||
        value.startsWith("rtmp://") ||
        value.startsWith("rtsp://") ||
        value.endsWith(".m3u") ||
        value.endsWith(".m3u8")
}

private fun List<String>.profileMostCommonValue(): String? =
    filter { value -> value.isNotBlank() }
        .groupingBy { value -> value }
        .eachCount()
        .maxByOrNull { (_, count) -> count }
        ?.key

private fun String.fallbackDisplayLabel(): String {
    val clean = trim()
    if (clean.isBlank()) return clean
    return clean.replaceFirstChar { char ->
        if (char.isLowerCase()) char.titlecase() else char.toString()
    }
}

private data class ProfileInsightsStats(
    val continueCount: Int,
    val completedCount: Int,
    val libraryCount: Int,
    val trackedDurationMs: Long,
    val recentActivityCount: Int,
    val upcomingCount: Int,
    val watchedMovieCount: Int = 0,
    val episodesWatchedCount: Int = 0,
    val topType: String?,
    val tasteGenres: List<ProfileTasteGenre> = emptyList(),
    val tasteTitleCount: Int = 0,
    val tasteWatchedMs: Long = 0L,
    /** The movies' part of the time watched, or of the titles while no time is known. */
    val movieShare: Float = 0.5f,
    val movieTitleShare: Float? = null,
    val typeBalanceLabel: ProfileTasteBalanceLabel = ProfileTasteBalanceLabel.Learning,
    val streak: ProfileWatchStreak = ProfileWatchStreak(),
    val badgeCounts: ProfileBadgeCounts = ProfileBadgeCounts(),
    /** One key per real title for every key it can be stored under. */
    val canonicalTitleKeys: Map<String, String> = emptyMap(),
)


private fun ContinueWatchingItem.toProfileInsightPosterItem(): ProfileInsightPosterItem =
    ProfileInsightPosterItem(
        id = "continue:$parentMetaId:$videoId",
        title = title.trim().takeIf { it.isNotBlank() } ?: parentMetaId,
        secondaryText = subtitle,
        imageUrl = poster ?: imageUrl ?: background,
        lookupType = parentMetaType,
        lookupId = parentMetaId,
    )

private fun CalendarEntry.toProfileInsightPosterItem(): ProfileInsightPosterItem =
    ProfileInsightPosterItem(
        id = "upcoming:$key",
        title = name,
        secondaryText = listOfNotNull("S${episode.season}E${episode.episode}", episode.title).joinToString(" - "),
        releaseInfo = episode.released,
        imageUrl = poster ?: episode.thumbnail ?: background,
        lookupType = contentType,
        lookupId = contentId,
    )

private enum class ProfileInsightCollectionKind {
    Continue,
    Watched,
    Completed,
    Library,
    Upcoming,
}

private data class ProfileInsightCollection(
    val title: String,
    val subtitle: String,
    val items: List<ProfileInsightPosterItem>,
)

internal data class ProfileInsightPosterItem(
    val id: String,
    val title: String,
    val secondaryText: String? = null,
    val releaseInfo: String? = null,
    val imageUrl: String?,
    val lookupType: String? = null,
    val lookupId: String? = null,
)

private data class ProfileCompletedContentItem(
    val id: String,
    val kind: String,
    val title: String,
    val releaseInfo: String?,
    val imageUrl: String?,
    val markedAtEpochMs: Long,
)

private enum class ProfileTasteBalanceLabel {
    Learning,
    MovieLeaning,
    SeriesLeaning,
    Balanced,
}

@Composable
private fun ProfileTasteBalanceLabel.localizedLabel(): String =
    when (this) {
        ProfileTasteBalanceLabel.Learning -> stringResource(Res.string.profile_insights_taste_balance_learning)
        ProfileTasteBalanceLabel.MovieLeaning -> stringResource(Res.string.profile_insights_taste_balance_movie)
        ProfileTasteBalanceLabel.SeriesLeaning -> stringResource(Res.string.profile_insights_taste_balance_series)
        ProfileTasteBalanceLabel.Balanced -> stringResource(Res.string.profile_insights_taste_balance_balanced)
    }

private const val ProfileInsightsMinuteMs = 60_000L
private const val ProfileInsightsRecentWindowMs = 7L * 24L * 60L * 60L * 1000L

private const val ProfileInsightsFallbackMovieMinutes = 115L
private const val ProfileInsightsFallbackEpisodeMinutes = 42L
private const val ProfileInsightsLongestEpisodeMinutes = 120L
private val profileHourTokenRegex = Regex("""(?i)(\d+)\s*h(?:ours?)?""")
private val profileMinuteTokenRegex = Regex("""(?i)(\d+)\s*m(?:in(?:ute)?s?)?""")
private val profileHourMinuteColonRegex = Regex("""^\s*(\d+)\s*:\s*(\d{1,2})\s*$""")
private val profileDigitsOnlyRegex = Regex("""^\s*(\d+)\s*$""")
