package com.nuvio.app.features.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.compose_player_more_actions
import nuvio.composeapp.generated.resources.compose_player_picture_in_picture
import nuvio.composeapp.generated.resources.compose_player_speed
import nuvio.composeapp.generated.resources.player_cast
import nuvio.composeapp.generated.resources.player_toolbar_button_orientation
import nuvio.composeapp.generated.resources.player_toolbar_button_resize
import org.jetbrains.compose.resources.stringResource

/**
 * Lift above the bottom-right overflow button (44dp button + 9dp gap + 28dp timeline + 11dp clearance)
 * so the Cinema overflow card never overlaps the seekbar or end timestamp.
 */
internal val CinemaMoreMenuLift = 92.dp
private val CinemaMoreMenuWidth = 256.dp

internal val CinemaMenuSpeedOptions: List<Float> = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

internal val CinemaInlineDockedButtons: Set<PlayerToolbarButton> = setOf(
    PlayerToolbarButton.RESIZE,
    PlayerToolbarButton.SPEED,
)

internal fun nextCinemaMenuSpeed(currentSpeed: Float): Float =
    CinemaMenuSpeedOptions.firstOrNull { it > currentSpeed + 0.01f } ?: CinemaMenuSpeedOptions.first()

internal fun nextCinemaResizeMode(currentMode: PlayerResizeMode): PlayerResizeMode {
    val entries = PlayerResizeMode.entries
    return entries[(entries.indexOf(currentMode) + 1) % entries.size]
}

internal fun cinemaListOverflowButtons(overflowButtons: List<PlayerToolbarButton>): List<PlayerToolbarButton> =
    overflowButtons.filterNot { it in CinemaInlineDockedButtons }

internal fun PlayerToolbarButton.opensCinemaSubPanel(): Boolean = when (this) {
    PlayerToolbarButton.LIVE_CHANNELS,
    PlayerToolbarButton.MATCH_DETAILS,
    PlayerToolbarButton.AUDIO,
    PlayerToolbarButton.SUBTITLES,
    PlayerToolbarButton.CHAPTERS,
    PlayerToolbarButton.SOURCES,
    PlayerToolbarButton.EPISODES,
    PlayerToolbarButton.QUALITY,
    PlayerToolbarButton.VIDEO_SETTINGS,
    PlayerToolbarButton.RATE,
    PlayerToolbarButton.CAST,
    PlayerToolbarButton.SWITCH_ENGINE,
    PlayerToolbarButton.SLEEP_TIMER,
    -> true
    PlayerToolbarButton.PLAYBACK_INFO,
    PlayerToolbarButton.NEXT_EPISODE,
    PlayerToolbarButton.EXTERNAL_PLAYER,
    PlayerToolbarButton.SUBMIT_INTRO,
    PlayerToolbarButton.SPEED,
    PlayerToolbarButton.RESIZE,
    -> false
}

internal fun cinemaChapterSubtitle(chapters: List<PlayerChapter>, positionMs: Long): String? {
    if (chapters.isEmpty()) return null
    val currentIndex = PlayerChapters.indexAt(chapters, positionMs)
    return if (currentIndex >= 0) "${currentIndex + 1} / ${chapters.size}" else "${chapters.size}"
}

internal fun cinemaPlaybackInfoSubtitle(snapshot: PlayerPlaybackSnapshot): String? {
    if (snapshot.videoWidth <= 0 || snapshot.videoHeight <= 0) return null
    return "${snapshot.videoWidth}×${snapshot.videoHeight}"
}

internal data class CinemaMoreMenuRow(
    val title: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
    val painter: Painter? = null,
    val tint: Color = Color.White,
    val showChevron: Boolean = true,
    /** What it opens takes the place of the menu, so the menu must not close. */
    val opensInMenu: Boolean = false,
    val onClick: () -> Unit,
)

internal data class CinemaMoreMenuUtilityIcon(
    val icon: ImageVector,
    val label: String,
    val contentDescription: String,
    val isActive: Boolean = false,
    val dismissOnClick: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
internal fun Modifier.cinemaMenuSurface(shape: Shape): Modifier =
    if (LocalPanelsGoBesideFilm.current) {
        sideStagePanelSurface(shape)
    } else {
        playerFrostedPanelSurface(
            shape = shape,
            blurRadius = 20.dp,
            rim = true,
            artwork = LocalPlayerPanelArtwork.current,
        )
    }

@Composable
internal fun CinemaMoreMenuPopup(
    expanded: Boolean,
    showZoomBar: Boolean,
    resizeMode: PlayerResizeMode,
    onResizeModeSelected: (PlayerResizeMode) -> Unit,
    rows: List<CinemaMoreMenuRow>,
    showSpeedInDock: Boolean,
    playbackSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onOrientationToggleClick: (() -> Unit)?,
    isPortraitPlayback: Boolean,
    onPictureInPictureClick: (() -> Unit)?,
    onCastClick: (() -> Unit)?,
    isCasting: Boolean,
    maxWidth: Dp,
    maxHeight: Dp,
    lift: Dp = CinemaMoreMenuLift,
    onInteraction: () -> Unit,
    onDismiss: () -> Unit,
) {
    var keepMounted by remember { mutableStateOf(expanded) }
    val reveal = remember { Animatable(if (expanded) 1f else 0f) }
    LaunchedEffect(expanded) {
        if (expanded) {
            keepMounted = true
            reveal.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
        } else if (keepMounted) {
            reveal.animateTo(0f, tween(durationMillis = 110, easing = FastOutSlowInEasing))
            keepMounted = false
        }
    }
    if (!expanded && !keepMounted) return
    val hasUtility = onOrientationToggleClick != null || onPictureInPictureClick != null || onCastClick != null
    if (!showZoomBar && rows.isEmpty() && !showSpeedInDock && !hasUtility) return

    val density = LocalDensity.current
    val liftPx = with(density) { lift.roundToPx() }
    val enterOffsetPx = with(density) { 8.dp.toPx() }

    Popup(
        alignment = Alignment.BottomEnd,
        offset = IntOffset(x = 0, y = -liftPx),
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = expanded,
            dismissOnBackPress = expanded,
            dismissOnClickOutside = expanded,
        ),
    ) {
        val cardShape = RoundedCornerShape(22.dp)
        // Keep the menu surface frosted and readable regardless of the control glass toggle;
        // that preference applies to HUD buttons, not this panel.
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val progress = reveal.value
                    alpha = progress
                    val scale = 0.96f + 0.04f * progress
                    scaleX = scale
                    scaleY = scale
                    translationY = (1f - progress) * enterOffsetPx
                    transformOrigin = TransformOrigin(1f, 1f)
                }
                .width(minOf(CinemaMoreMenuWidth, maxWidth))
                .heightIn(max = maxHeight)
                .shadow(16.dp, cardShape)
                .cinemaMenuSurface(cardShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompositionLocalProvider(LocalNativeGlassSurfaceHost provides null) {
                CinemaMoreMenuContent(
                    showZoomBar = showZoomBar,
                    resizeMode = resizeMode,
                    onResizeModeSelected = onResizeModeSelected,
                    rows = rows,
                    showSpeedInDock = showSpeedInDock,
                    playbackSpeed = playbackSpeed,
                    onSpeedSelected = onSpeedSelected,
                    onOrientationToggleClick = onOrientationToggleClick,
                    isPortraitPlayback = isPortraitPlayback,
                    onPictureInPictureClick = onPictureInPictureClick,
                    onCastClick = onCastClick,
                    isCasting = isCasting,
                    onInteraction = onInteraction,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

/** The menu itself, the same in the pop-up over the film and in the panel beside it. */
@Composable
internal fun ColumnScope.CinemaMoreMenuContent(
    showZoomBar: Boolean,
    resizeMode: PlayerResizeMode,
    onResizeModeSelected: (PlayerResizeMode) -> Unit,
    rows: List<CinemaMoreMenuRow>,
    showSpeedInDock: Boolean,
    playbackSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onOrientationToggleClick: (() -> Unit)?,
    isPortraitPlayback: Boolean,
    onPictureInPictureClick: (() -> Unit)?,
    onCastClick: (() -> Unit)?,
    isCasting: Boolean,
    onInteraction: () -> Unit,
    onDismiss: () -> Unit,
) {
    val utilityIcons = buildList {
        onOrientationToggleClick?.let { rotate ->
            add(
                CinemaMoreMenuUtilityIcon(
                    icon = playerOrientationToggleIcon(isPortraitPlayback),
                    label = stringResource(Res.string.player_toolbar_button_orientation),
                    contentDescription = stringResource(playerOrientationToggleLabel(isPortraitPlayback)),
                    dismissOnClick = true,
                    onClick = rotate,
                ),
            )
        }
        onPictureInPictureClick?.let { pip ->
            add(
                CinemaMoreMenuUtilityIcon(
                    icon = Icons.Rounded.PictureInPictureAlt,
                    label = "PiP",
                    contentDescription = stringResource(Res.string.compose_player_picture_in_picture),
                    dismissOnClick = true,
                    onClick = pip,
                ),
            )
        }
        onCastClick?.let { cast ->
            val castLabel = stringResource(Res.string.player_cast)
            add(
                CinemaMoreMenuUtilityIcon(
                    icon = if (isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    label = castLabel,
                    contentDescription = castLabel,
                    isActive = isCasting,
                    dismissOnClick = true,
                    onClick = cast,
                ),
            )
        }
    }
    if (showZoomBar || showSpeedInDock) {
        CinemaControlCenterHeroRow(
            showResizeCard = showZoomBar,
            resizeMode = resizeMode,
            onCycleResize = {
                onInteraction()
                onResizeModeSelected(nextCinemaResizeMode(resizeMode))
            },
            showSpeedCard = showSpeedInDock,
            playbackSpeed = playbackSpeed,
            onCycleSpeed = {
                onInteraction()
                onSpeedSelected(nextCinemaMenuSpeed(playbackSpeed))
            },
        )
    }

    if (rows.isNotEmpty()) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(rows) { row ->
                CinemaMoreMenuItemRow(
                    row = row,
                    onClick = {
                        if (!row.opensInMenu) onDismiss()
                        onInteraction()
                        row.onClick()
                    },
                )
            }
        }
    }

    if (utilityIcons.isNotEmpty()) {
        if (showZoomBar || showSpeedInDock || rows.isNotEmpty()) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = Color.White.copy(alpha = 0.10f),
            )
        }
        CinemaControlCenterUtilityStrip(
            utilityIcons = utilityIcons,
            onIconClick = { item ->
                if (item.dismissOnClick) onDismiss()
                onInteraction()
                item.onClick()
            },
        )
    }
}

/** A menu that stands beside the small film instead of over it. */
@Stable
internal class StageMenu(
    val onDismiss: () -> Unit,
    val title: String? = null,
    val content: @Composable ColumnScope.() -> Unit,
)

/** The strip below the small film hands its menu over here, and the stage shows it in place of the open panel. */
@Stable
internal class StageMenuSlot {
    var menu by mutableStateOf<StageMenu?>(null)
}

internal val LocalStageMenuSlot = staticCompositionLocalOf<StageMenuSlot?> { null }

@Composable
internal fun StageMenuPanel(slot: StageMenuSlot) {
    val menu = slot.menu
    // Kept while the panel fades out.
    var shown by remember { mutableStateOf(menu) }
    SideEffect { if (menu != null) shown = menu }
    PlayerSidePanel(
        visible = menu != null && LocalPlayerSideStage.current != null,
        onDismiss = { (slot.menu ?: shown)?.onDismiss?.invoke() },
    ) {
        (menu ?: shown)?.let { current ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CinemaCompactPanelHeader(
                    title = current.title ?: stringResource(Res.string.compose_player_more_actions),
                    closeContentDescription = stringResource(Res.string.action_close),
                    onDismiss = current.onDismiss,
                )
                current.content(this)
            }
        }
    }
}

/** What stays open below the menu, as the credits do, makes room for it and is there again when the menu goes. */
@Composable
internal fun Modifier.hiddenBehindStageMenu(slot: StageMenuSlot): Modifier {
    val alpha = animateFloatAsState(if (slot.menu != null) 0f else 1f, tween(durationMillis = 110), label = "behind_stage_menu")
    return graphicsLayer { this.alpha = alpha.value }
}

@Composable
private fun CinemaControlCenterHeroRow(
    showResizeCard: Boolean,
    resizeMode: PlayerResizeMode,
    onCycleResize: () -> Unit,
    showSpeedCard: Boolean,
    playbackSpeed: Float,
    onCycleSpeed: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showResizeCard) {
            CinemaControlCenterTile(
                label = stringResource(Res.string.player_toolbar_button_resize),
                value = stringResource(resizeMode.labelRes),
                isActive = false,
                onClick = onCycleResize,
                modifier = Modifier.weight(1f),
            )
        }
        if (showSpeedCard) {
            CinemaControlCenterTile(
                label = stringResource(Res.string.compose_player_speed),
                value = formatPlaybackSpeedLabel(playbackSpeed),
                isActive = abs(playbackSpeed - 1f) > 0.01f,
                onClick = onCycleSpeed,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CinemaControlCenterTile(
    label: String,
    value: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val containerColor = if (isActive) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.09f)
    val borderColor = if (isActive) Color.White.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.10f)
    val labelColor = if (isActive) Color(0xFF090B10).copy(alpha = 0.62f) else Color.White.copy(alpha = 0.56f)
    val valueColor = if (isActive) Color(0xFF090B10) else Color.White

    Column(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(0.75.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CinemaMoreMenuItemRow(
    row: CinemaMoreMenuRow,
    onClick: () -> Unit,
) {
    val hasSubtitle = !row.subtitle.isNullOrBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = if (hasSubtitle) 7.dp else 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            row.painter != null -> Icon(
                painter = row.painter,
                contentDescription = null,
                tint = row.tint,
                modifier = Modifier.size(18.dp),
            )
            row.icon != null -> Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = row.tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            row.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Text(
                    text = sub,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (row.showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CinemaControlCenterUtilityStrip(
    utilityIcons: List<CinemaMoreMenuUtilityIcon>,
    onIconClick: (CinemaMoreMenuUtilityIcon) -> Unit,
) {
    val activeAccent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        utilityIcons.forEach { item ->
            val shape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(shape)
                    .background(
                        if (item.isActive) activeAccent.copy(alpha = 0.22f)
                        else Color.White.copy(alpha = 0.07f),
                    )
                    .then(
                        if (item.isActive) {
                            Modifier.border(0.75.dp, activeAccent.copy(alpha = 0.55f), shape)
                        } else {
                            Modifier
                        },
                    )
                    .semantics { contentDescription = item.contentDescription }
                    .clickable(role = Role.Button) { onIconClick(item) }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (item.isActive) activeAccent else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = item.label,
                    color = if (item.isActive) activeAccent else Color.White.copy(alpha = 0.88f),
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
