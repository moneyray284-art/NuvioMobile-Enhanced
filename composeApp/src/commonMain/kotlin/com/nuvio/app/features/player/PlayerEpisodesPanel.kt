package com.nuvio.app.features.player

import com.nuvio.app.features.details.seasonLabel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import coil3.size.Size
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.ui.NuvioAnimatedWatchedBadge
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.party.partyMediaKey
import com.nuvio.app.features.streams.SharedStream
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.buildPlaybackVideoId
import com.nuvio.app.features.watching.application.WatchingState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_back
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.compose_player_episode_code_episode_only
import nuvio.composeapp.generated.resources.compose_player_episode_code_full
import nuvio.composeapp.generated.resources.compose_player_no_episodes_available
import nuvio.composeapp.generated.resources.compose_player_panel_episodes
import nuvio.composeapp.generated.resources.compose_player_panel_streams
import nuvio.composeapp.generated.resources.compose_player_playing
import nuvio.composeapp.generated.resources.episodes_cd_watched
import nuvio.composeapp.generated.resources.episodes_season
import nuvio.composeapp.generated.resources.episodes_specials
import nuvio.composeapp.generated.resources.party_shared_by
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.i18n.localizedEpisodeTitle

@Composable
fun PlayerEpisodesPanel(
    visible: Boolean,
    episodes: List<MetaVideo>,
    parentMetaType: String,
    parentMetaId: String,
    currentSeason: Int?,
    currentEpisode: Int?,
    progressByVideoId: Map<String, WatchProgressEntry>,
    watchedKeys: Set<String>,
    blurUnwatchedEpisodes: Boolean,
    episodeStreamsState: EpisodeStreamsPanelState,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeSelected: (MetaVideo) -> Unit,
    onEpisodeStreamFilterSelected: (String?) -> Unit,
    onEpisodeStreamSelected: (StreamItem, MetaVideo) -> Unit,
    onBackToEpisodes: () -> Unit,
    onReloadEpisodeStreams: () -> Unit,
    onDismiss: () -> Unit,
    floating: Boolean = false,
    cinemaDenseSurface: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Closing forgets the chosen episode. The panel still shows its sources while it leaves.
    var lastStreamsState by remember { mutableStateOf(episodeStreamsState) }
    SideEffect { if (visible) lastStreamsState = episodeStreamsState }
    val shownStreamsState = if (visible) episodeStreamsState else lastStreamsState
    PlayerSidePanel(
        visible = visible,
        onDismiss = onDismiss,
        floating = floating,
        cinemaDenseSurface = cinemaDenseSurface,
        titleArtwork = true,
        modifier = modifier,
    ) {
        if (cinemaDenseSurface) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                if (shownStreamsState.showStreams) {
                    val selectedEp = shownStreamsState.selectedEpisode
                    val episodeSubtitle = selectedEp?.let { ep ->
                        buildString {
                            if (ep.season != null && ep.episode != null) {
                                append(stringResource(Res.string.compose_player_episode_code_full, ep.season, ep.episode))
                            }
                            if (ep.title.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(ep.title)
                            }
                        }.takeIf { it.isNotBlank() }
                    }
                    CinemaCompactPanelHeader(
                        title = stringResource(Res.string.compose_player_panel_streams),
                        subtitle = episodeSubtitle,
                        closeContentDescription = stringResource(Res.string.action_close),
                        onDismiss = onDismiss,
                        leadingContent = {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.11f))
                                    .clickable(onClick = onBackToEpisodes),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(Res.string.action_back),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    EpisodeStreamsPanelContent(
                        state = shownStreamsState,
                        parentMetaType = parentMetaType,
                        parentMetaId = parentMetaId,
                        onFilterSelected = onEpisodeStreamFilterSelected,
                        onStreamSelected = onEpisodeStreamSelected,
                        onBack = onBackToEpisodes,
                        onReload = onReloadEpisodeStreams,
                        cinemaCompact = true,
                        modifier = Modifier.weight(1f, fill = !floating),
                    )
                } else {
                    CinemaCompactPanelHeader(
                        title = stringResource(Res.string.compose_player_panel_episodes),
                        closeContentDescription = stringResource(Res.string.action_close),
                        onDismiss = onDismiss,
                    )
                    Spacer(Modifier.height(10.dp))
                    EpisodesListPanelContent(
                        episodes = episodes,
                        parentMetaType = parentMetaType,
                        parentMetaId = parentMetaId,
                        currentSeason = currentSeason,
                        currentEpisode = currentEpisode,
                        progressByVideoId = progressByVideoId,
                        watchedKeys = watchedKeys,
                        blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                        floating = floating,
                        cinemaAccordion = true,
                        onSeasonSelected = onSeasonSelected,
                        onEpisodeSelected = onEpisodeSelected,
                        modifier = Modifier.weight(1f, fill = !floating),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
            ) {
                PlayerPanelHeader(
                    title = if (shownStreamsState.showStreams) {
                        stringResource(Res.string.compose_player_panel_streams)
                    } else {
                        stringResource(Res.string.compose_player_panel_episodes)
                    },
                ) {
                    PlayerDialogButton(
                        label = stringResource(Res.string.action_close),
                        onClick = onDismiss,
                    )
                }

                Spacer(Modifier.height(16.dp))

                if (shownStreamsState.showStreams) {
                    EpisodeStreamsPanelContent(
                        state = shownStreamsState,
                        parentMetaType = parentMetaType,
                        parentMetaId = parentMetaId,
                        onFilterSelected = onEpisodeStreamFilterSelected,
                        onStreamSelected = onEpisodeStreamSelected,
                        onBack = onBackToEpisodes,
                        onReload = onReloadEpisodeStreams,
                        modifier = Modifier.weight(1f, fill = !floating),
                    )
                } else {
                    EpisodesListPanelContent(
                        episodes = episodes,
                        parentMetaType = parentMetaType,
                        parentMetaId = parentMetaId,
                        currentSeason = currentSeason,
                        currentEpisode = currentEpisode,
                        progressByVideoId = progressByVideoId,
                        watchedKeys = watchedKeys,
                        blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                        floating = floating,
                        onSeasonSelected = onSeasonSelected,
                        onEpisodeSelected = onEpisodeSelected,
                        modifier = Modifier.weight(1f, fill = !floating),
                    )
                }
            }
        }
    }
}

data class EpisodeStreamsPanelState(
    val showStreams: Boolean = false,
    val selectedEpisode: MetaVideo? = null,
    val streamsUiState: StreamsUiState = StreamsUiState(),
)

@Composable
private fun EpisodesListPanelContent(
    episodes: List<MetaVideo>,
    parentMetaType: String,
    parentMetaId: String,
    currentSeason: Int?,
    currentEpisode: Int?,
    progressByVideoId: Map<String, WatchProgressEntry>,
    watchedKeys: Set<String>,
    blurUnwatchedEpisodes: Boolean,
    floating: Boolean,
    cinemaAccordion: Boolean = false,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeSelected: (MetaVideo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    val groupedEpisodes = remember(episodes) {
        episodes
            .filter { it.season != null || it.episode != null }
            .groupBy { it.season?.coerceAtLeast(0) ?: 0 }
    }
    val availableSeasons = remember(groupedEpisodes) {
        groupedEpisodes.keys.filter { it > 0 }.sorted() + groupedEpisodes.keys.filter { it == 0 }
    }
    var selectedSeason by remember(currentSeason, availableSeasons) {
        mutableIntStateOf(
            when {
                currentSeason != null && currentSeason in availableSeasons -> currentSeason
                availableSeasons.isNotEmpty() -> availableSeasons.first()
                else -> 1
            },
        )
    }
    val seasonEpisodes = remember(groupedEpisodes, selectedSeason) {
        (groupedEpisodes[selectedSeason] ?: emptyList()).sortedBy { it.episode ?: 0 }
    }
    val seasonListState = rememberLazyListState()
    val episodeListState = rememberLazyListState()
    var positionedSeasonRow by remember(availableSeasons) { mutableStateOf(false) }
    var positionedEpisodeList by remember(selectedSeason) { mutableStateOf(false) }
    val currentEpisodeIndex = remember(seasonEpisodes, selectedSeason, currentSeason, currentEpisode) {
        if (selectedSeason == currentSeason && currentEpisode != null) {
            seasonEpisodes.indexOfFirst { it.season == currentSeason && it.episode == currentEpisode }
        } else {
            -1
        }
    }
    var expandedEpisodeKey by remember(selectedSeason, currentSeason, currentEpisode) {
        mutableStateOf(
            seasonEpisodes.getOrNull(currentEpisodeIndex)?.let { ep ->
                "${ep.season}:${ep.episode}:${ep.id}"
            },
        )
    }

    // The list key of the card just opened by a tap, scrolled up as it grows past the bottom edge.
    var openedItemKey by remember(selectedSeason) { mutableStateOf<String?>(null) }
    LaunchedEffect(openedItemKey) {
        openedItemKey?.let { episodeListState.keepOpeningItemInView(it) }
    }

    LaunchedEffect(selectedSeason, availableSeasons) {
        val index = availableSeasons.indexOf(selectedSeason)
        if (index >= 0) {
            if (positionedSeasonRow) seasonListState.animateScrollToItem(index)
            else {
                seasonListState.scrollToItem(index)
                positionedSeasonRow = true
            }
        }
    }

    LaunchedEffect(selectedSeason, seasonEpisodes, currentSeason, currentEpisode) {
        if (seasonEpisodes.isEmpty()) return@LaunchedEffect
        val targetIndex = currentEpisodeIndex.takeIf { it >= 0 } ?: 0
        if (positionedEpisodeList) {
            episodeListState.animateScrollToItem(targetIndex)
        } else {
            episodeListState.scrollToItem(targetIndex)
            positionedEpisodeList = true
        }
    }

    Column(modifier = modifier) {
        if (availableSeasons.isNotEmpty()) {
            LazyRow(
                state = seasonListState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (cinemaAccordion) 8.dp else 12.dp),
                contentPadding = PaddingValues(horizontal = if (cinemaAccordion) 2.dp else 4.dp, vertical = if (cinemaAccordion) 2.dp else 4.dp),
            ) {
                items(availableSeasons, key = { it }) { season ->
                    EpisodeSeasonChip(
                        label = seasonLabel(season),
                        isSelected = selectedSeason == season,
                        compact = cinemaAccordion,
                        onClick = {
                            selectedSeason = season
                            onSeasonSelected(season)
                        },
                    )
                }
            }
            Spacer(Modifier.height(if (cinemaAccordion) 8.dp else 12.dp))
        }

        if (seasonEpisodes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.compose_player_no_episodes_available),
                    color = tokens.colors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                state = episodeListState,
                modifier = Modifier.weight(1f, fill = !floating),
                verticalArrangement = Arrangement.spacedBy(if (cinemaAccordion) 8.dp else 12.dp),
                contentPadding = if (cinemaAccordion) PaddingValues(top = 4.dp, bottom = 12.dp) else PaddingValues(top = 4.dp, bottom = 8.dp),
            ) {
                itemsIndexed(
                    items = seasonEpisodes,
                    key = { index, episode -> episodeListItemKey(index, episode) },
                ) { index, episode ->
                    val isCurrent = episode.season == currentSeason && episode.episode == currentEpisode
                    val episodeVideoId = buildPlaybackVideoId(
                        parentMetaId = parentMetaId,
                        seasonNumber = episode.season,
                        episodeNumber = episode.episode,
                        fallbackVideoId = episode.id,
                    )
                    val progressEntry = progressByVideoId[episodeVideoId]
                    val isWatched = progressEntry?.isEffectivelyCompleted == true ||
                        WatchingState.isEpisodeWatched(
                            watchedKeys = watchedKeys,
                            metaType = parentMetaType,
                            metaId = parentMetaId,
                            episode = episode,
                        )
                    val normalizedPercent = progressEntry?.normalizedProgressPercent
                    val progressFraction = when {
                        isWatched -> 1f
                        normalizedPercent != null -> (normalizedPercent / 100f).coerceIn(0f, 1f)
                        progressEntry != null && progressEntry.durationMs > 0L ->
                            (progressEntry.lastPositionMs.toFloat() / progressEntry.durationMs.toFloat()).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    if (cinemaAccordion) {
                        val episodeKey = "${episode.season}:${episode.episode}:${episode.id}"
                        val isExpanded = expandedEpisodeKey == episodeKey
                        CinemaEpisodeAccordionCard(
                            episode = episode,
                            isExpanded = isExpanded,
                            isCurrent = isCurrent,
                            isWatched = isWatched,
                            progressFraction = progressFraction,
                            blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                            onToggleExpand = {
                                expandedEpisodeKey = if (isExpanded) null else episodeKey
                                openedItemKey = if (isExpanded) null else episodeListItemKey(index, episode)
                            },
                            onPlayClick = { onEpisodeSelected(episode) },
                        )
                    } else {
                        EpisodeRow(
                            episode = episode,
                            isCurrent = isCurrent,
                            isWatched = isWatched,
                            blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                            onClick = { onEpisodeSelected(episode) },
                        )
                    }
                }
            }
        }
    }
}

private fun episodeListItemKey(index: Int, episode: MetaVideo): String =
    "${episode.season}:${episode.episode}:${episode.id}#$index"

/**
 * Follows a card while it opens, so the play button at its end does not stay below the list. Never
 * scrolls the top of the card away. A touch on the list takes over.
 */
private suspend fun LazyListState.keepOpeningItemInView(key: String) {
    scroll {
        val start = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            val info = layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.key == key } ?: break
            val listEnd = info.viewportEndOffset - info.afterContentPadding
            val distance = minOf(item.offset + item.size - listEnd, item.offset)
            if (distance > 0) scrollBy(distance.toFloat())
        } while (now - start < EpisodeOpenFollowNanos)
    }
}

/** A little longer than the 170 ms the card takes to open. */
private const val EpisodeOpenFollowNanos = 260_000_000L

@Composable
private fun EpisodeSeasonChip(
    label: String,
    isSelected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val shape = if (compact) CircleShape else RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                when {
                    isSelected -> Color(0xFFF5F5F5)
                    compact -> Color.White.copy(alpha = 0.09f)
                    else -> tokens.colors.surfaceCard
                },
            )
            .then(
                if (compact) Modifier
                else Modifier.border(
                    1.dp,
                    if (isSelected) Color.Transparent else tokens.colors.borderDefault,
                    shape,
                ),
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 13.dp else 20.dp,
                vertical = if (compact) 6.dp else 10.dp,
            ),
    ) {
        Text(
            text = label,
            color = when {
                isSelected -> Color.Black
                compact -> Color.White.copy(alpha = 0.86f)
                else -> tokens.colors.textSecondary
            },
            style = MaterialTheme.typography.labelLarge,
            fontSize = if (compact) 12.sp else MaterialTheme.typography.labelLarge.fontSize,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun CinemaEpisodeAccordionCard(
    episode: MetaVideo,
    isExpanded: Boolean,
    isCurrent: Boolean,
    isWatched: Boolean,
    progressFraction: Float,
    blurUnwatchedEpisodes: Boolean,
    onToggleExpand: () -> Unit,
    onPlayClick: () -> Unit,
) {
    val cardShape = RoundedCornerShape(16.dp)
    val shouldBlurArtwork = blurUnwatchedEpisodes && !isWatched
    val playingDescription = stringResource(Res.string.compose_player_playing)
    val streamsLabel = stringResource(Res.string.compose_player_panel_streams)
    val episodeCode = when {
        episode.season != null && episode.episode != null -> stringResource(
            Res.string.compose_player_episode_code_full,
            episode.season,
            episode.episode,
        )
        episode.episode != null -> stringResource(
            Res.string.compose_player_episode_code_episode_only,
            episode.episode,
        )
        else -> null
    }
    val displayTitle = localizedEpisodeTitle(episode.title, episode.episode) ?: episode.title
    val ratingValue = (episode.rating ?: episode.imdbRating ?: episode.tmdbRating)?.takeIf { it > 0.0 }
    val formattedRating = ratingValue?.let { ((it * 10.0).roundToInt() / 10.0).toString() }
    val formattedRelease = episode.released?.takeIf { it.isNotBlank() }?.let { formatReleaseDateForDisplay(it) }
    val runtimeLabel = episode.runtime?.takeIf { it > 0 }?.let { "${it}m" }
    val metaLine = remember(formattedRelease, runtimeLabel) {
        listOfNotNull(formattedRelease, runtimeLabel).joinToString(" · ")
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "episodeAccordionChevron",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                when {
                    isExpanded -> Color.White.copy(alpha = 0.11f)
                    isCurrent -> Color.White.copy(alpha = 0.08f)
                    else -> Color.White.copy(alpha = 0.045f)
                },
            )
            .border(
                width = if (isExpanded || isCurrent) 1.dp else 0.75.dp,
                color = when {
                    isExpanded -> Color.White.copy(alpha = 0.24f)
                    isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = cardShape,
            )
            .semantics {
                if (isCurrent) stateDescription = playingDescription
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(49.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            ) {
                episode.thumbnail?.let { thumbnail ->
                    EpisodeThumbnail(
                        url = thumbnail,
                        contentDescription = episode.title,
                        hideDetails = shouldBlurArtwork,
                    )
                }
                if (episodeCode != null) {
                    Text(
                        text = episodeCode,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (progressFraction in 0.01f..0.99f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.24f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = displayTitle,
                    color = Color.White,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (isCurrent) {
                        Text(
                            text = playingDescription,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    } else if (isWatched) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = stringResource(Res.string.episodes_cd_watched),
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (isExpanded) 0.85f else 0.45f),
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(170, easing = FastOutSlowInEasing)) + fadeIn(tween(150)),
            exit = shrinkVertically(tween(130, easing = FastOutSlowInEasing)) + fadeOut(tween(100)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.22f)),
            ) {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = Color.White.copy(alpha = 0.10f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    episode.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                        Text(
                            text = overview,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (formattedRating != null) {
                                Text(
                                    text = "★ $formattedRating",
                                    color = Color(0xFFFCD34D),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (progressFraction in 0.01f..0.99f) {
                                Text(
                                    text = "${(progressFraction * 100f).roundToInt()}%",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .clickable(onClick = onPlayClick)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isCurrent) streamsLabel else (episodeCode ?: streamsLabel),
                                color = Color.Black,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: MetaVideo,
    isCurrent: Boolean,
    isWatched: Boolean,
    blurUnwatchedEpisodes: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val cardShape = RoundedCornerShape(16.dp)
    val shouldBlurArtwork = blurUnwatchedEpisodes && !isWatched
    val playingDescription = stringResource(Res.string.compose_player_playing)
    val episodeCode = when {
        episode.season != null && episode.episode != null -> stringResource(
            Res.string.compose_player_episode_code_full,
            episode.season,
            episode.episode,
        )
        episode.episode != null -> stringResource(
            Res.string.compose_player_episode_code_episode_only,
            episode.episode,
        )
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(tokens.colors.surfaceCard)
            .then(
                if (isCurrent) {
                    Modifier.border(width = 2.dp, color = tokens.colors.focusRing, shape = cardShape)
                } else {
                    Modifier
                },
            )
            .semantics {
                if (isCurrent) stateDescription = playingDescription
            }
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .width(130.dp)
                .height(90.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tokens.colors.surfacePopover),
        ) {
            episode.thumbnail?.let { thumbnail ->
                EpisodeThumbnail(
                    url = thumbnail,
                    contentDescription = episode.title,
                    hideDetails = shouldBlurArtwork,
                )
            }
            if (episodeCode != null) {
                Text(
                    text = episodeCode,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.75f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            NuvioAnimatedWatchedBadge(
                isVisible = isWatched,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = localizedEpisodeTitle(episode.title, episode.episode) ?: episode.title,
                color = tokens.colors.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            episode.released?.takeIf { it.isNotBlank() }?.let { released ->
                Text(
                    text = formatReleaseDateForDisplay(released),
                    color = tokens.colors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            episode.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                Text(
                    text = overview,
                    color = tokens.colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EpisodeStreamsPanelContent(
    state: EpisodeStreamsPanelState,
    parentMetaType: String,
    parentMetaId: String,
    onFilterSelected: (String?) -> Unit,
    onStreamSelected: (StreamItem, MetaVideo) -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    cinemaCompact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    val episode = state.selectedEpisode ?: return
    val streamsUiState = state.streamsUiState
    val partyState by PartyRepository.state.collectAsStateWithLifecycle()
    val partyStream by PartyRepository.sharedStream.collectAsStateWithLifecycle()
    val party = partyState.party
    val sharedLabel = stringResource(Res.string.party_shared_by, party?.member(party.hostMemberId)?.displayName.orEmpty())
    val episodeKey = partyMediaKey(parentMetaType, parentMetaId, episode.season, episode.episode)
    val sharedStream = remember(partyStream, sharedLabel, party?.isHost, episodeKey) {
        partyStream
            ?.takeIf { party != null && !party.isHost && it.mediaKey == episodeKey }
            ?.let { SharedStream(label = sharedLabel, stream = it.toStreamItem()) }
    }

    Column(modifier = modifier) {
        if (!cinemaCompact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayerDialogButton(
                    label = stringResource(Res.string.action_back),
                    onClick = onBack,
                )
                Text(
                    text = buildString {
                        if (episode.season != null && episode.episode != null) {
                            append(
                                stringResource(
                                    Res.string.compose_player_episode_code_full,
                                    episode.season,
                                    episode.episode,
                                ),
                            )
                        }
                        if (episode.title.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(episode.title)
                        }
                    },
                    color = tokens.colors.textSecondary,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(16.dp))
        }

        PlayerProviderFilterRow(
            streamsUiState = streamsUiState,
            onFilterSelected = onFilterSelected,
            onRefresh = onReload,
            compact = cinemaCompact,
        )

        Spacer(Modifier.height(if (cinemaCompact) 8.dp else 16.dp))

        PlayerStreamList(
            streamsUiState = streamsUiState,
            onStreamSelected = { stream -> onStreamSelected(stream, episode) },
            modifier = Modifier.weight(1f),
            contentPadding = if (cinemaCompact) PaddingValues(top = 4.dp, bottom = 16.dp) else PaddingValues(top = 4.dp, bottom = 8.dp),
            sharedStream = sharedStream,
            cinemaWheel = false,
        )
    }
}

/**
 * Unwatched stills are decoded at a few pixels and stretched instead of blurred: it hides just as
 * much, but costs nothing per frame while the panel scrolls over the playing video.
 */
@Composable
private fun EpisodeThumbnail(
    url: String,
    contentDescription: String?,
    hideDetails: Boolean,
) {
    val context = LocalPlatformContext.current
    val model: Any = remember(context, url, hideDetails) {
        if (hideDetails) {
            ImageRequest.Builder(context)
                .data(url)
                // Its own key, or the sharp picture could be served from memory.
                .memoryCacheKey("episode-hidden:$url")
                .size(Size(HiddenThumbnailWidthPx, HiddenThumbnailHeightPx))
                .scale(Scale.FILL)
                .precision(Precision.EXACT)
                .build()
        } else {
            url
        }
    }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
        filterQuality = if (hideDetails) FilterQuality.High else FilterQuality.Low,
    )
}

private const val HiddenThumbnailWidthPx = 12
private const val HiddenThumbnailHeightPx = 7
