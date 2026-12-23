package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.player.seekpreview.SeekPreviewController
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The file's chapters, from the right edge like the sources and episodes panels. The list opens
 * scrolled to the chapter playing; tapping a chapter seeks to its start.
 */
@Composable
internal fun PlayerChaptersPanel(
    visible: Boolean,
    chapters: List<PlayerChapter>,
    positionMs: Long,
    durationMs: Long,
    onChapterSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    cinemaDenseSurface: Boolean = false,
    seekPreview: SeekPreviewController? = null,
    modifier: Modifier = Modifier,
) {
    val currentIndex = PlayerChapters.indexAt(chapters, positionMs)
    val listState = rememberLazyListState()

    if (cinemaDenseSurface) {
        val besideFilm = LocalPlayerSideStage.current != null
        val overFilm = visible && !besideFilm
        PlayerSidePanel(visible = visible && besideFilm, onDismiss = onDismiss, modifier = modifier) {
            SideStageChaptersContent(
                chapters = chapters,
                currentIndex = currentIndex,
                seekPreview = seekPreview,
                onChapterSelected = onChapterSelected,
                onDismiss = onDismiss,
            )
        }

        val coroutineScope = rememberCoroutineScope()
        val wheelController = rememberCinemaFocalWheelController(
            listState = listState,
            itemCount = chapters.size,
            initialFocusIndex = currentIndex.coerceAtLeast(0),
            scope = coroutineScope,
        )
        LaunchedEffect(overFilm) {
            if (overFilm && chapters.isNotEmpty()) {
                val target = currentIndex.coerceAtLeast(0)
                wheelController.programmaticScrollTo(target, chapters.size, resetFocus = true)
            }
        }
        PlayerSidePanel(
            visible = overFilm,
            onDismiss = onDismiss,
            cinemaDenseSurface = true,
            titleArtwork = true,
            modifier = modifier,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                CinemaCompactPanelHeader(
                    title = stringResource(Res.string.compose_player_panel_chapters, chapters.size),
                    closeContentDescription = stringResource(Res.string.action_close),
                    onDismiss = onDismiss,
                )

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 72.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
                        val endMs = chapters.getOrNull(index + 1)?.startMs ?: durationMs
                        val isCurrent = index == currentIndex
                        val isFocused = wheelController.focusedIndex == index
                        CinemaFocalRowContainer(
                            isFocused = isFocused,
                            isCurrent = isCurrent,
                            modifier = Modifier.cinemaWheelItemMotion(listState, index, isFocused),
                        ) {
                            CinemaChapterWheelRow(
                                number = index + 1,
                                chapter = chapter,
                                isFocused = isFocused,
                                isCurrent = isCurrent,
                                progress = if (isCurrent && endMs > chapter.startMs) {
                                    ((positionMs - chapter.startMs).toFloat() / (endMs - chapter.startMs)).coerceIn(0f, 1f)
                                } else {
                                    null
                                },
                                remainingMs = if (isCurrent) (endMs - positionMs).coerceAtLeast(0L) else null,
                                onClick = {
                                    if (isFocused) {
                                        onChapterSelected(index)
                                    } else {
                                        wheelController.focusAndScrollTo(index, chapters.size)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        return
    }

    LaunchedEffect(visible) {
        if (visible) listState.scrollToItem((currentIndex - 1).coerceAtLeast(0))
    }

    val tokens = MaterialTheme.nuvio
    val density = LocalDensity.current
    val slideDirection = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val backgroundInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    PlatformBackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = playerPanelScrimEnter(),
        exit = playerPanelScrimExit(),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(
                    interactionSource = backgroundInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .animateEnterExit(
                        enter = playerSidePanelEnter(slideDirection, density),
                        exit = playerSidePanelExit(slideDirection, density),
                    )
                    .fillMaxWidth(0.38f)
                    .fillMaxHeight(0.68f)
                    .playerFrostedPanelSurface(
                        shape = shape,
                        blurRadius = 24.dp,
                        tint = PlayerGlassTint,
                        rim = true,
                        artwork = LocalPlayerPanelArtwork.current,
                    )
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    )
                    .windowInsetsPadding(playerSidePanelEndInsets())
                    .padding(16.dp),
            ) {
                CompositionLocalProvider(LocalNativeGlassSurfaceHost provides null) {
                    PlayerPanelHeader(
                        title = stringResource(Res.string.compose_player_panel_chapters, chapters.size),
                    ) {
                        PlayerDialogButton(
                            label = stringResource(Res.string.action_close),
                            onClick = onDismiss,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        itemsIndexed(chapters, key = { _, chapter -> chapter.startMs }) { index, chapter ->
                            val endMs = chapters.getOrNull(index + 1)?.startMs ?: durationMs
                            val isCurrent = index == currentIndex
                            ChapterRow(
                                number = index + 1,
                                chapter = chapter,
                                isCurrent = isCurrent,
                                progress = if (isCurrent && endMs > chapter.startMs) {
                                    ((positionMs - chapter.startMs).toFloat() / (endMs - chapter.startMs)).coerceIn(0f, 1f)
                                } else {
                                    null
                                },
                                remainingMs = if (isCurrent) (endMs - positionMs).coerceAtLeast(0L) else null,
                                onClick = { onChapterSelected(index) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaChapterWheelRow(
    number: Int,
    chapter: PlayerChapter,
    isFocused: Boolean,
    isCurrent: Boolean,
    progress: Float?,
    remainingMs: Long?,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (isFocused) 11.dp else 9.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                if (isCurrent) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = number.toString(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.56f),
                    )
                }
            }
            Text(
                text = chapter.title ?: stringResource(Res.string.compose_player_chapter_number, number),
                fontSize = if (isFocused) 14.sp else 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (isFocused || isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) accent else Color.White,
                maxLines = if (isFocused) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatPlaybackTime(chapter.startMs),
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.68f),
            )
        }
        if (progress != null && remainingMs != null) {
            Spacer(Modifier.height(7.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 34.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(accent),
                    )
                }
                Text(
                    text = stringResource(Res.string.compose_player_chapter_remaining, formatPlaybackTime(remainingMs)),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }
        }
    }
}

@Composable
private fun ChapterRow(
    number: Int,
    chapter: PlayerChapter,
    isCurrent: Boolean,
    progress: Float?,
    remainingMs: Long?,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .then(if (isCurrent) Modifier.border(2.dp, tokens.colors.focusRing, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                if (isCurrent) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.colors.textMuted,
                    )
                }
            }
            Text(
                text = chapter.title ?: stringResource(Res.string.compose_player_chapter_number, number),
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) accent else tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatPlaybackTime(chapter.startMs),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
            )
        }
        if (progress != null && remainingMs != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 40.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.2f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress)
                            .background(accent),
                    )
                }
                Text(
                    text = stringResource(Res.string.compose_player_chapter_remaining, formatPlaybackTime(remainingMs)),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                )
            }
        }
    }
}
