package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerDiscTitlesPanel(
    visible: Boolean,
    titles: List<PlayerDiscTitle>,
    activeIndex: Int,
    onTitleSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(visible) {
        if (visible) listState.scrollToItem((activeIndex - 1).coerceAtLeast(0))
    }

    val besideFilm = LocalPlayerSideStage.current != null
    PlayerSidePanel(visible = visible && besideFilm, onDismiss = onDismiss, modifier = modifier) {
        SeeThroughPanelTheme {
            Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 14.dp)) {
                CinemaCompactPanelHeader(
                    title = stringResource(Res.string.player_disc_titles_count, titles.size),
                    closeContentDescription = stringResource(Res.string.action_close),
                    onDismiss = onDismiss,
                )
                Spacer(Modifier.height(10.dp))
                DiscTitleList(titles, activeIndex, onTitleSelected, listState, Modifier.weight(1f))
            }
        }
    }

    val overFilm = visible && !besideFilm
    val density = LocalDensity.current
    val slideDirection = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val backgroundInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }

    PlatformBackHandler(enabled = overFilm, onBack = onDismiss)

    AnimatedVisibility(
        visible = overFilm,
        enter = playerPanelScrimEnter(),
        exit = playerPanelScrimExit(),
        modifier = modifier,
    ) {
        val shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(
                    interactionSource = backgroundInteraction,
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            val panelWidth = if (maxWidth < 600.dp) maxWidth * 0.86f else maxWidth * 0.42f
            val panelHeight = maxHeight * 0.74f

            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .animateEnterExit(
                        enter = playerSidePanelEnter(slideDirection, density),
                        exit = playerSidePanelExit(slideDirection, density),
                    )
                    .width(panelWidth)
                    .height(panelHeight)
                    .playerFrostedPanelSurface(
                        shape = shape,
                        blurRadius = 24.dp,
                        tint = PlayerGlassTint,
                        rim = true,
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
                        title = stringResource(Res.string.player_disc_titles_count, titles.size),
                    ) {
                        PlayerDialogButton(
                            label = stringResource(Res.string.action_close),
                            onClick = onDismiss,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    DiscTitleList(titles, activeIndex, onTitleSelected, listState, Modifier.fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun DiscTitleList(
    titles: List<PlayerDiscTitle>,
    activeIndex: Int,
    onTitleSelected: (Int) -> Unit,
    listState: LazyListState,
    modifier: Modifier,
) {
    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 14.dp),
        modifier = modifier,
    ) {
        itemsIndexed(titles, key = { _, title -> title.name }) { index, title ->
            DiscTitleRow(
                title = title,
                isCurrent = index == activeIndex,
                onClick = { onTitleSelected(index) },
            )
        }
    }
}

@Composable
private fun DiscTitleRow(
    title: PlayerDiscTitle,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(12.dp)
    val length = formatPlaybackTime(title.durationMs)
    val kind = stringResource(
        if (title.isFeature) Res.string.player_disc_title_feature else Res.string.player_disc_title_extra,
        length,
    )
    val clips = stringResource(
        if (title.clipCount == 1) Res.string.player_disc_title_clip else Res.string.player_disc_title_clips,
        title.clipCount,
    )
    val audio = title.audioLanguages.takeIf { it.isNotEmpty() }
        ?.let { stringResource(Res.string.player_disc_title_audio, it.joinToString(", ") { lang -> lang.uppercase() }) }
    val subtitles = title.subtitleLanguages.takeIf { it.isNotEmpty() }
        ?.let { stringResource(Res.string.player_disc_title_subtitles, it.joinToString(", ") { lang -> lang.uppercase() }) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .then(if (isCurrent) Modifier.border(2.dp, tokens.colors.focusRing, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title.name.substringBeforeLast('.'),
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) accent else tokens.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$kind · $clips",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            listOfNotNull(audio, subtitles).forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
