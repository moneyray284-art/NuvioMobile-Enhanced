package com.nuvio.app.features.player

import com.nuvio.app.features.details.seasonLabel
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import com.nuvio.app.core.ui.NuvioAnimatedWatchedBadge
import com.nuvio.app.core.ui.NuvioTokens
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
    PlayerSidePanel(
        visible = visible,
        onDismiss = onDismiss,
        floating = floating,
        cinemaDenseSurface = cinemaDenseSurface,
        modifier = modifier,
    ) {
        if (cinemaDenseSurface) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                if (episodeStreamsState.showStreams) {
                    val selectedEp = episodeStreamsState.selectedEpisode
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
                        state = episodeStreamsState,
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
                        cinemaWheel = true,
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
                    title = if (episodeStreamsState.showStreams) {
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

                if (episodeStreamsState.showStreams) {
                    EpisodeStreamsPanelContent(
                        state = episodeStreamsState,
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
    cinemaWheel: Boolean = false,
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
    val coroutineScope = rememberCoroutineScope()
    val currentEpisodeIndex = remember(seasonEpisodes, selectedSeason, currentSeason, currentEpisode) {
        if (selectedSeason == currentSeason && currentEpisode != null) {
            seasonEpisodes.indexOfFirst { it.season == currentSeason && it.episode == currentEpisode }
        } else {
            -1
        }
    }
    val wheelController = if (cinemaWheel) {
        rememberCinemaFocalWheelController(
            listState = episodeListState,
            itemCount = seasonEpisodes.size,
            initialFocusIndex = currentEpisodeIndex.coerceAtLeast(0),
            scope = coroutineScope,
        )
    } else {
        null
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
        if (wheelController != null) {
            wheelController.programmaticScrollTo(targetIndex, seasonEpisodes.size, resetFocus = true)
            positionedEpisodeList = true
        } else if (positionedEpisodeList) {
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
                horizontalArrangement = Arrangement.spacedBy(if (cinemaWheel) 8.dp else 12.dp),
                contentPadding = PaddingValues(horizontal = if (cinemaWheel) 2.dp else 4.dp, vertical = if (cinemaWheel) 2.dp else 4.dp),
            ) {
                items(availableSeasons, key = { it }) { season ->
                    EpisodeSeasonChip(
                        label = seasonLabel(season),
                        isSelected = selectedSeason == season,
                        compact = cinemaWheel,
                        onClick = {
                            selectedSeason = season
                            onSeasonSelected(season)
                        },
                    )
                }
            }
            Spacer(Modifier.height(if (cinemaWheel) 8.dp else 12.dp))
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
                verticalArrangement = Arrangement.spacedBy(if (cinemaWheel) 2.dp else 12.dp),
                contentPadding = if (cinemaWheel) PaddingValues(top = 4.dp, bottom = 72.dp) else PaddingValues(top = 4.dp, bottom = 8.dp),
            ) {
                itemsIndexed(
                    items = seasonEpisodes,
                    key = { index, episode -> "${episode.season}:${episode.episode}:${episode.id}#$index" },
                ) { index, episode ->
                    val isCurrent = episode.season == currentSeason && episode.episode == currentEpisode
                    val episodeVideoId = buildPlaybackVideoId(
                        parentMetaId = parentMetaId,
                        seasonNumber = episode.season,
                        episodeNumber = episode.episode,
                        fallbackVideoId = episode.id,
                    )
                    val isWatched = progressByVideoId[episodeVideoId]?.isEffectivelyCompleted == true ||
                        WatchingState.isEpisodeWatched(
                            watchedKeys = watchedKeys,
                            metaType = parentMetaType,
                            metaId = parentMetaId,
                            episode = episode,
                        )
                    if (wheelController != null) {
                        val isFocused = wheelController.focusedIndex == index
                        CinemaFocalRowContainer(
                            isFocused = isFocused,
                            isCurrent = isCurrent,
                            modifier = Modifier.cinemaWheelItemMotion(episodeListState, index, isFocused),
                        ) {
                            CinemaEpisodeWheelRow(
                                episode = episode,
                                isFocused = isFocused,
                                isCurrent = isCurrent,
                                isWatched = isWatched,
                                blurUnwatchedEpisodes = blurUnwatchedEpisodes,
                                onClick = {
                                    if (isFocused) {
                                        onEpisodeSelected(episode)
                                    } else {
                                        wheelController.focusAndScrollTo(index, seasonEpisodes.size)
                                    }
                                },
                            )
                        }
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
private fun CinemaEpisodeWheelRow(
    episode: MetaVideo,
    isFocused: Boolean,
    isCurrent: Boolean,
    isWatched: Boolean,
    blurUnwatchedEpisodes: Boolean,
    onClick: () -> Unit,
) {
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
    val displayTitle = localizedEpisodeTitle(episode.title, episode.episode) ?: episode.title

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                if (isCurrent) stateDescription = playingDescription
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (isFocused) 11.dp else 9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!isFocused) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (episodeCode != null) {
                    Text(
                        text = episodeCode,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = displayTitle,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isCurrent) {
                    Text(
                        text = playingDescription,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else if (isWatched) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(14.dp),
                    )
                }
                episode.released?.takeIf { it.isNotBlank() }?.let { released ->
                    Text(
                        text = formatReleaseDateForDisplay(released),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .height(61.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    episode.thumbnail?.let { thumbnail ->
                        AsyncImage(
                            model = thumbnail,
                            contentDescription = episode.title,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (shouldBlurArtwork) Modifier.blur(NuvioTokens.Space.s18) else Modifier),
                            contentScale = ContentScale.Crop,
                        )
                    }
                    if (episodeCode != null) {
                        Text(
                            text = episodeCode,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    NuvioAnimatedWatchedBadge(
                        isVisible = isWatched,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = displayTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isCurrent) {
                            Text(
                                text = playingDescription,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    episode.released?.takeIf { it.isNotBlank() }?.let { released ->
                        Text(
                            text = formatReleaseDateForDisplay(released),
                            color = Color.White.copy(alpha = 0.56f),
                            fontSize = 11.5.sp,
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = isFocused && !episode.overview.isNullOrBlank(),
            enter = expandVertically(tween(150)) + fadeIn(tween(140)),
            exit = shrinkVertically(tween(120)) + fadeOut(tween(100)),
        ) {
            episode.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                Text(
                    text = overview,
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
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
                AsyncImage(
                    model = thumbnail,
                    contentDescription = episode.title,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (shouldBlurArtwork) Modifier.blur(NuvioTokens.Space.s18) else Modifier),
                    contentScale = ContentScale.Crop,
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
            contentPadding = if (cinemaCompact) PaddingValues(top = 4.dp, bottom = 72.dp) else PaddingValues(top = 4.dp, bottom = 8.dp),
            sharedStream = sharedStream,
            cinemaWheel = cinemaCompact,
        )
    }
}
