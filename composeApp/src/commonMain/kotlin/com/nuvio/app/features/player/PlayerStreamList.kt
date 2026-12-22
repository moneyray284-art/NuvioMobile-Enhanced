package com.nuvio.app.features.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.streams.CinemaWheelStreamRow
import com.nuvio.app.features.streams.LocalStreamSizeLabelFormat
import com.nuvio.app.features.streams.SharedStream
import com.nuvio.app.features.streams.StreamBadgeSettingsRepository
import com.nuvio.app.features.streams.StreamCard
import com.nuvio.app.features.streams.StreamCardSkeleton
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.isSelectableForPlayback
import com.nuvio.app.features.streams.rememberStreamSizeLabelFormat
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_no_streams_found
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerStreamList(
    streamsUiState: StreamsUiState,
    onStreamSelected: (StreamItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(
        start = 8.dp,
        top = 14.dp,
        end = 8.dp,
        bottom = 8.dp,
    ),
    currentStream: PlayerCurrentStream? = null,
    currentLabel: String? = null,
    sharedStream: SharedStream? = null,
    cinemaWheel: Boolean = false,
) {
    val debridSettings by remember {
        DebridSettingsRepository.ensureLoaded()
        DebridSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val streamBadgeSettings by remember {
        StreamBadgeSettingsRepository.ensureLoaded()
        StreamBadgeSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val streams = streamsUiState.allStreams
    val visibleGroups = streamsUiState.filteredGroups
    val listState = rememberLazyListState()
    var userScrolledList by remember { mutableStateOf(false) }
    var scrolledToCurrent by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) userScrolledList = true
        }
    }
    // As on TV, picking another addon filter starts at the top of its results.
    var shownFilter by remember { mutableStateOf(streamsUiState.selectedFilter) }
    val streamOffset = if (sharedStream != null) 1 else 0
    val totalWheelItems = streams.size + streamOffset
    val coroutineScope = rememberCoroutineScope()
    val wheelController = if (cinemaWheel) {
        rememberCinemaFocalWheelController(
            listState = listState,
            itemCount = totalWheelItems,
            initialFocusIndex = 0,
            scope = coroutineScope,
        )
    } else {
        null
    }
    LaunchedEffect(streamsUiState.selectedFilter) {
        if (streamsUiState.selectedFilter == shownFilter) return@LaunchedEffect
        shownFilter = streamsUiState.selectedFilter
        scrolledToCurrent = true
        if (wheelController != null && totalWheelItems > 0) {
            wheelController.programmaticScrollTo(0, totalWheelItems, resetFocus = true)
        } else {
            listState.scrollToItem(0)
        }
    }

    when {
        streams.isEmpty() && sharedStream == null && streamsUiState.isAnyLoading -> {
            Column(
                modifier = modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(4) {
                    StreamCardSkeleton()
                }
            }
        }

        streams.isEmpty() && sharedStream == null -> {
            val error = visibleGroups.firstOrNull { it.error != null }?.error
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = error ?: stringResource(Res.string.compose_player_no_streams_found),
                    color = Color.White.copy(alpha = if (error == null) 0.7f else 0.85f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        else -> {
            val streamKeys = remember(streams) { streams.stablePlayerKeys() }
            val currentStreamIndex = remember(streams, currentStream) {
                streams.currentPlayerStreamIndex(currentStream)
            }
            val initialWheelFocus = when {
                sharedStream != null -> 0
                currentStreamIndex >= 0 -> currentStreamIndex
                else -> 0
            }
            LaunchedEffect(initialWheelFocus, totalWheelItems) {
                wheelController?.syncInitialFocus(initialWheelFocus)
            }
            // The list opens on the stream playing now. Results keep arriving, so it may show up
            // after others; it is scrolled to then, unless the user has scrolled already.
            LaunchedEffect(currentStreamIndex) {
                if (currentStreamIndex < 0 || scrolledToCurrent || userScrolledList) return@LaunchedEffect
                scrolledToCurrent = true
                val target = currentStreamIndex + streamOffset
                if (wheelController != null) {
                    wheelController.programmaticScrollTo(target, totalWheelItems, resetFocus = true)
                } else {
                    listState.scrollToItem(target)
                }
            }
            val formatStreamSize = rememberStreamSizeLabelFormat()
            CompositionLocalProvider(LocalStreamSizeLabelFormat provides formatStreamSize) {
            LazyColumn(
                state = listState,
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (cinemaWheel) 2.dp else 8.dp),
                contentPadding = contentPadding,
            ) {
                sharedStream?.let { shared ->
                    item(key = "shared_stream") {
                        if (wheelController != null) {
                            val isFocused = wheelController.focusedIndex == 0
                            CinemaFocalRowContainer(
                                isFocused = isFocused,
                                isCurrent = true,
                                modifier = Modifier.cinemaWheelItemMotion(listState, 0, isFocused),
                            ) {
                                CinemaWheelStreamRow(
                                    stream = shared.stream,
                                    enabled = true,
                                    appendInstantServiceToDefaultName = false,
                                    showFileSizeBadges = streamBadgeSettings.showFileSizeBadges,
                                    showAddonLogo = streamBadgeSettings.showAddonLogo,
                                    badgePlacement = streamBadgeSettings.badgePlacement,
                                    isFocused = isFocused,
                                    isCurrent = true,
                                    currentLabel = shared.label,
                                    onClick = {
                                        if (isFocused) {
                                            onStreamSelected(shared.stream)
                                        } else {
                                            wheelController.focusAndScrollTo(0, totalWheelItems)
                                        }
                                    },
                                )
                            }
                        } else {
                            StreamCard(
                                stream = shared.stream,
                                enabled = true,
                                appendInstantServiceToDefaultName = false,
                                showFileSizeBadges = streamBadgeSettings.showFileSizeBadges,
                                showAddonLogo = streamBadgeSettings.showAddonLogo,
                                badgePlacement = streamBadgeSettings.badgePlacement,
                                isCurrent = true,
                                currentLabel = shared.label,
                                onClick = { onStreamSelected(shared.stream) },
                                sideBySide = true,
                            )
                        }
                    }
                }
                itemsIndexed(
                    items = streams,
                    key = { index, _ -> streamKeys[index] },
                ) { index, stream ->
                    if (wheelController != null) {
                        val wheelIdx = index + streamOffset
                        val isFocused = wheelController.focusedIndex == wheelIdx
                        val isCurrent = index == currentStreamIndex
                        CinemaFocalRowContainer(
                            isFocused = isFocused,
                            isCurrent = isCurrent,
                            modifier = Modifier.cinemaWheelItemMotion(listState, wheelIdx, isFocused),
                        ) {
                            CinemaWheelStreamRow(
                                stream = stream,
                                enabled = stream.isSelectableForPlayback(debridSettings.canResolvePlayableLinks),
                                appendInstantServiceToDefaultName = debridSettings.canResolvePlayableLinks &&
                                    !debridSettings.hasCustomStreamFormatting,
                                showFileSizeBadges = streamBadgeSettings.showFileSizeBadges,
                                showAddonLogo = streamBadgeSettings.showAddonLogo,
                                badgePlacement = streamBadgeSettings.badgePlacement,
                                isFocused = isFocused,
                                isCurrent = isCurrent,
                                currentLabel = currentLabel,
                                onClick = {
                                    if (isFocused) {
                                        onStreamSelected(stream)
                                    } else {
                                        wheelController.focusAndScrollTo(wheelIdx, totalWheelItems)
                                    }
                                },
                            )
                        }
                    } else {
                        StreamCard(
                            stream = stream,
                            enabled = stream.isSelectableForPlayback(debridSettings.canResolvePlayableLinks),
                            appendInstantServiceToDefaultName = debridSettings.canResolvePlayableLinks &&
                                !debridSettings.hasCustomStreamFormatting,
                            showFileSizeBadges = streamBadgeSettings.showFileSizeBadges,
                            showAddonLogo = streamBadgeSettings.showAddonLogo,
                            badgePlacement = streamBadgeSettings.badgePlacement,
                            isCurrent = index == currentStreamIndex,
                            currentLabel = currentLabel,
                            onClick = { onStreamSelected(stream) },
                            sideBySide = true,
                        )
                    }
                }
                if (streamsUiState.isAnyLoading) {
                    item {
                        StreamCardSkeleton()
                    }
                }
            }
            }
        }
    }
}
