package com.nuvio.app.features.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.AppIconResource
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.appIconPainter
import com.nuvio.app.core.ui.nuvioTypeScale
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

internal fun playerOrientationToggleIcon(isPortraitPlayback: Boolean): ImageVector =
    if (isPortraitPlayback) Icons.Rounded.StayCurrentLandscape else Icons.Rounded.StayCurrentPortrait

internal fun playerOrientationToggleLabel(isPortraitPlayback: Boolean): StringResource =
    if (isPortraitPlayback) Res.string.player_action_rotate_landscape else Res.string.player_action_rotate_portrait

@Composable
internal fun PlayerToolbar(
    isLocked: Boolean,
    onLockToggle: () -> Unit,
    onBack: () -> Unit,
    onCastClick: (() -> Unit)? = null,
    isCasting: Boolean = false,
    modifier: Modifier = Modifier,
    onPartyClick: (() -> Unit)? = null,
    partyActive: Boolean = false,
    onOrientationToggleClick: (() -> Unit)? = null,
    isPortraitPlayback: Boolean = false,
    onPictureInPictureClick: (() -> Unit)? = null,
    onDiscTitlesClick: (() -> Unit)? = null,
    onCustomizeToolbarClick: (() -> Unit)? = null,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        // Toolbar actions share one liquid-glass capsule; close sits in its own glass circle.
        Row(
            modifier = Modifier.playerLiquidGlass(
                shape = PlayerGlassCapsule,
                refractionHeight = 8.dp,
                refractionAmount = 12.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onDiscTitlesClick?.let {
                PlayerAction(
                    description = stringResource(Res.string.player_disc_titles),
                    icon = Icons.Rounded.Album,
                    onClick = it,
                )
            }
            onPictureInPictureClick?.let {
                PlayerAction(
                    description = stringResource(Res.string.compose_player_picture_in_picture),
                    icon = Icons.Rounded.PictureInPictureAlt,
                    onClick = it,
                )
            }
            onOrientationToggleClick?.let {
                PlayerAction(
                    description = stringResource(playerOrientationToggleLabel(isPortraitPlayback)),
                    icon = playerOrientationToggleIcon(isPortraitPlayback),
                    onClick = it,
                )
            }
            if (onPartyClick != null) {
                PlayerAction(
                    description = stringResource(Res.string.party_title),
                    icon = Icons.Rounded.Groups,
                    onClick = onPartyClick,
                    tint = if (partyActive) MaterialTheme.colorScheme.primary else Color.White,
                )
            }
            onCastClick?.let {
                PlayerAction(
                    description = stringResource(Res.string.player_cast),
                    icon = if (isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                    onClick = it,
                )
            }
            onCustomizeToolbarClick?.let { customize ->
                if (!isLocked) {
                    PlayerAction(
                        description = stringResource(Res.string.settings_playback_toolbar_layout),
                        icon = Icons.Rounded.Build,
                        onClick = customize,
                    )
                }
            }
            PlayerAction(
                description = stringResource(
                    if (isLocked) Res.string.compose_player_unlock_controls else Res.string.compose_player_lock_controls,
                ),
                icon = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                onClick = onLockToggle,
            )
        }
        Spacer(Modifier.width(8.dp))
        NuvioBackButton(
            onClick = onBack,
            modifier = Modifier.playerLiquidGlass(CircleShape, refractionHeight = 8.dp, refractionAmount = 12.dp),
            shape = CircleShape,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            buttonSize = 48.dp,
            iconSize = 24.dp,
            contentDescription = stringResource(Res.string.compose_player_close),
        )
    }
}

@Composable
internal fun PlayerControlActions(
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    showRemainingTime: Boolean,
    onRuntimeClick: () -> Unit,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    onSubtitleClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onChaptersClick: (() -> Unit)? = null,
    onNextEpisodeClick: (() -> Unit)?,
    onSpeedClick: () -> Unit,
    speedPickerVisible: Boolean = false,
    onSpeedSelected: (Float) -> Unit = {},
    onSpeedPickerDismiss: () -> Unit = {},
    nightModeEnabled: Boolean = false,
    onNightModeClick: (() -> Unit)? = null,
    onResizeModeClick: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onSubmitIntroClick: (() -> Unit)?,
    qualityLabel: String? = null,
    onQualityClick: (() -> Unit)? = null,
    onSwitchEngineClick: (() -> Unit)? = null,
    onInfoClick: (() -> Unit)? = null,
    onRateClick: (() -> Unit)? = null,
    userRating: Int? = null,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    cinemaLayout: Boolean = false,
    cinemaPopoverDismissTick: Int = 0,
    onMoreMenuOpenChange: (Boolean) -> Unit = {},
    onPictureInPictureClick: (() -> Unit)? = null,
    onOrientationToggleClick: (() -> Unit)? = null,
    isPortraitPlayback: Boolean = false,
    onCastClick: (() -> Unit)? = null,
    isCasting: Boolean = false,
    onPartyClick: (() -> Unit)? = null,
    partyActive: Boolean = false,
    onDiscTitlesClick: (() -> Unit)? = null,
    onContentAdvisoryClick: (() -> Unit)? = null,
    onCinemaInfoClick: (() -> Unit)? = null,
    cinemaPopoverMaxWidth: Dp = 350.dp,
    cinemaPopoverMaxHeight: Dp = 600.dp,
) {
    val availableActions = buildMap<PlayerToolbarButton, PlayerControlAction> {
        onNextEpisodeClick?.let {
            this[PlayerToolbarButton.NEXT_EPISODE] = PlayerControlAction(
                stringResource(Res.string.player_next_episode), it,
                icon = Icons.Rounded.SkipNext, iconSize = 40.dp,
            )
        }
        this[PlayerToolbarButton.SPEED] = PlayerControlAction(
            "${stringResource(Res.string.compose_player_speed)} ${formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed)}",
            onSpeedClick, icon = Icons.Rounded.Speed,
            popup = {
                PlayerSpeedPopup(
                    visible = speedPickerVisible,
                    currentSpeed = playbackSnapshot.playbackSpeed,
                    onSpeedSelected = onSpeedSelected,
                    onDismiss = onSpeedPickerDismiss,
                )
            },
        )
        this[PlayerToolbarButton.RESIZE] = PlayerControlAction(
            stringResource(resizeMode.labelRes), onResizeModeClick,
            painter = appIconPainter(AppIconResource.PlayerAspectRatio),
        )
        this[PlayerToolbarButton.SUBTITLES] = PlayerControlAction(
            stringResource(Res.string.compose_player_subtitles), onSubtitleClick,
            painter = appIconPainter(AppIconResource.PlayerSubtitles),
        )
        onChaptersClick?.let {
            this[PlayerToolbarButton.CHAPTERS] = PlayerControlAction(
                stringResource(Res.string.player_chapters), it,
                icon = Icons.AutoMirrored.Rounded.ListAlt,
            )
        }
        this[PlayerToolbarButton.AUDIO] = PlayerControlAction(
            stringResource(Res.string.compose_player_audio), onAudioClick,
            painter = appIconPainter(AppIconResource.PlayerAudioFilled),
        )
        onNightModeClick?.let {
            this[PlayerToolbarButton.NIGHT_MODE] = PlayerControlAction(
                "${stringResource(Res.string.player_night_mode)} ${
                    stringResource(if (nightModeEnabled) Res.string.player_night_mode_on else Res.string.player_night_mode_off)
                }",
                it,
                icon = Icons.Rounded.NightsStay,
                tint = if (nightModeEnabled) MaterialTheme.colorScheme.primary else Color.White,
            )
        }
        onQualityClick?.let {
            this[PlayerToolbarButton.QUALITY] = PlayerControlAction(
                qualityLabel?.takeIf { label -> label.isNotBlank() }
                    ?: stringResource(Res.string.player_toolbar_button_quality),
                it,
                icon = Icons.Rounded.HighQuality,
            )
        }
        onSourcesClick?.let {
            this[PlayerToolbarButton.SOURCES] = PlayerControlAction(
                stringResource(Res.string.compose_player_sources), it,
                painter = appIconPainter(AppIconResource.PlayerSource),
            )
        }
        onEpisodesClick?.let {
            this[PlayerToolbarButton.EPISODES] = PlayerControlAction(
                stringResource(Res.string.compose_player_episodes), it,
                painter = appIconPainter(AppIconResource.PlayerEpisodes),
            )
        }
        onRateClick?.let {
            this[PlayerToolbarButton.RATE] = PlayerControlAction(
                userRating?.let { rating -> stringResource(Res.string.user_rating_action_rated, rating) }
                    ?: stringResource(Res.string.user_rating_action_rate),
                it,
                icon = if (userRating != null) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            )
        }
        onOpenInExternalPlayer?.let {
            this[PlayerToolbarButton.EXTERNAL_PLAYER] = PlayerControlAction(
                stringResource(Res.string.streams_open_external_player), it,
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
            )
        }
        onInfoClick?.let {
            this[PlayerToolbarButton.PLAYBACK_INFO] = PlayerControlAction(
                stringResource(Res.string.compose_player_playback_info), it,
                icon = Icons.Rounded.Info,
            )
        }
        onSwitchEngineClick?.let {
            this[PlayerToolbarButton.SWITCH_ENGINE] = PlayerControlAction(
                stringResource(Res.string.cd_switch_player_engine), it,
                icon = Icons.Rounded.SwapHoriz,
            )
        }
        onVideoSettingsClick?.let {
            this[PlayerToolbarButton.VIDEO_SETTINGS] = PlayerControlAction(
                stringResource(Res.string.player_action_video_settings), it,
                icon = Icons.Rounded.Tune,
            )
        }
        onSubmitIntroClick?.let {
            this[PlayerToolbarButton.SUBMIT_INTRO] = PlayerControlAction(
                stringResource(Res.string.submit_intro_action), it,
                icon = Icons.Rounded.Flag,
            )
        }
    }
    val cinemaMoreMenuLift = 84.dp - metrics.sliderBottomOffset / 2
    val playerSettings by PlayerSettingsRepository.uiState.collectAsState()
    val toolbarLayout = playerSettings.toolbarLayout
    val primaryActions = toolbarLayout.visibleButtons.mapNotNull(availableActions::get)
    val overflowActions = toolbarLayout.overflowButtons.mapNotNull(availableActions::get)
    val hasOverflow = overflowActions.isNotEmpty()
    val scrollState = rememberScrollState()
    var expanded by remember(hasOverflow) { mutableStateOf(false) }
    val cinemaMenuActions = buildList {
        addAll(overflowActions)
        onPictureInPictureClick?.let {
            add(PlayerControlAction(stringResource(Res.string.compose_player_picture_in_picture), it, icon = Icons.Rounded.PictureInPictureAlt))
        }
        onOrientationToggleClick?.let {
            add(PlayerControlAction(stringResource(playerOrientationToggleLabel(isPortraitPlayback)), it, icon = playerOrientationToggleIcon(isPortraitPlayback)))
        }
        onCastClick?.let {
            add(PlayerControlAction(stringResource(Res.string.player_cast), it, icon = if (isCasting) Icons.Rounded.CastConnected else Icons.Rounded.Cast))
        }
        onDiscTitlesClick?.let {
            add(PlayerControlAction(stringResource(Res.string.player_disc_titles), it, icon = Icons.Rounded.Album))
        }
        onPartyClick?.let {
            add(PlayerControlAction(stringResource(Res.string.party_title), it, icon = Icons.Rounded.Groups, tint = if (partyActive) MaterialTheme.colorScheme.primary else Color.White))
        }
        onContentAdvisoryClick?.let {
            add(PlayerControlAction(stringResource(Res.string.player_content_advisory), it, icon = Icons.Rounded.Info))
        }
        onCinemaInfoClick?.let {
            add(PlayerControlAction(stringResource(Res.string.player_cast_episode_info), it, icon = Icons.Rounded.Info))
        }
    }
    if (cinemaLayout) {
        LaunchedEffect(cinemaPopoverDismissTick) {
            expanded = false
            onMoreMenuOpenChange(false)
        }
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(scrollState),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                primaryActions.forEach { action ->
                    Box {
                        PlayerAction(
                            description = action.description,
                            onClick = {
                                onInteraction()
                                action.onClick()
                            },
                            icon = action.icon,
                            painter = action.painter,
                            iconSize = 20.dp,
                            tint = action.tint,
                            circularGlass = true,
                        )
                        action.popup?.invoke()
                    }
                }
            }
            Box {
                PlayerAction(
                    description = stringResource(Res.string.compose_player_more_actions),
                    onClick = {
                        expanded = !expanded
                        onMoreMenuOpenChange(expanded)
                        onInteraction()
                    },
                    icon = Icons.Rounded.MoreVert,
                    circularGlass = true,
                )
                if (expanded) {
                    Popup(
                        alignment = Alignment.BottomEnd,
                        offset = IntOffset(
                            x = 0,
                            y = with(androidx.compose.ui.platform.LocalDensity.current) {
                                (-cinemaMoreMenuLift).roundToPx()
                            },
                        ),
                        onDismissRequest = {
                            expanded = false
                            onMoreMenuOpenChange(false)
                        },
                        properties = PopupProperties(
                            focusable = true,
                            dismissOnBackPress = true,
                            dismissOnClickOutside = true,
                        ),
                    ) {
                        val shape = RoundedCornerShape(20.dp)
                        val menuRowShape = RoundedCornerShape(12.dp)
                        // Keep the menu surface dense and readable regardless of the control
                        // glass toggle; that preference applies to HUD buttons, not this panel.
                        val menuSurface = Modifier
                            .shadow(16.dp, shape)
                            .cinemaDenseFrostedSurface(shape)
                            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                        Column(
                            modifier = Modifier
                                .width(minOf(208.dp, cinemaPopoverMaxWidth))
                                .heightIn(max = cinemaPopoverMaxHeight)
                                .then(menuSurface)
                                .padding(6.dp),
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                items(cinemaMenuActions) { action ->
                                    Box {
                                        DropdownMenuItem(
                                            modifier = Modifier.clip(menuRowShape),
                                            text = { Text(action.description, color = Color.White, maxLines = 1) },
                                            leadingIcon = {
                                                when {
                                                    action.painter != null -> Icon(
                                                        action.painter,
                                                        contentDescription = null,
                                                        tint = action.tint,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    action.icon != null -> Icon(
                                                        action.icon,
                                                        contentDescription = null,
                                                        tint = action.tint,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            },
                                            onClick = {
                                                expanded = false
                                                onMoreMenuOpenChange(false)
                                                onInteraction()
                                                action.onClick()
                                            },
                                            colors = MenuDefaults.itemColors(textColor = Color.White, leadingIconColor = Color.White),
                                        )
                                        action.popup?.invoke()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    LaunchedEffect(expanded, scrollState.maxValue) {
        if (expanded) scrollState.animateScrollTo(scrollState.maxValue) else scrollState.scrollTo(0)
    }
    val boxAlignment = when (toolbarLayout.alignment) {
        PlayerControlBarAlignment.LEFT -> Alignment.CenterStart
        PlayerControlBarAlignment.CENTER -> Alignment.Center
        PlayerControlBarAlignment.RIGHT -> Alignment.CenterEnd
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerTimelineContentInset),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = boxAlignment,
            ) {
                if (primaryActions.isNotEmpty() || hasOverflow) {
                    Row(
                        modifier = Modifier
                            .playerLiquidGlass(
                                shape = PlayerGlassCapsule,
                                refractionHeight = 8.dp,
                                refractionAmount = 12.dp,
                            )
                            .horizontalScroll(scrollState),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        (if (expanded && hasOverflow) primaryActions + overflowActions else primaryActions).forEach { action ->
                            Box {
                                PlayerAction(
                                    description = action.description,
                                    onClick = {
                                        onInteraction()
                                        action.onClick()
                                    },
                                    icon = action.icon,
                                    painter = action.painter,
                                    iconSize = action.iconSize,
                                    tint = action.tint,
                                )
                                action.popup?.invoke()
                            }
                        }
                        if (hasOverflow) {
                            PlayerAction(
                                description = stringResource(
                                    if (expanded) Res.string.compose_player_fewer_actions else Res.string.compose_player_more_actions,
                                ),
                                onClick = {
                                    expanded = !expanded
                                    onInteraction()
                                },
                                icon = if (expanded) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .widthIn(min = 48.dp)
                    .playerLiquidGlass(
                        shape = PlayerGlassCapsule,
                        refractionHeight = 6.dp,
                        refractionAmount = 8.dp,
                    )
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(
                            if (showRemainingTime) Res.string.compose_player_show_elapsed_time else Res.string.compose_player_show_remaining_time,
                        ),
                        onClick = {
                            onRuntimeClick()
                            onInteraction()
                        },
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatPlaybackRuntime(displayedPositionMs, playbackSnapshot.durationMs, showRemainingTime),
                    style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontSize = (metrics.timeSize.value + 2).sp),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayerAction(
    description: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    painter: Painter? = null,
    iconSize: Dp = 24.dp,
    tint: Color = Color.White,
    circularGlass: Boolean = false,
) {
    val buttonModifier = if (circularGlass) {
        Modifier.size(44.dp).playerLiquidGlass(CircleShape, refractionHeight = 6.dp, refractionAmount = 8.dp)
    } else {
        Modifier.size(48.dp)
    }
    IconButton(onClick = onClick, modifier = buttonModifier) {
        if (painter != null) {
            Icon(painter, description, tint = tint, modifier = Modifier.size(iconSize))
        } else if (icon != null) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

internal val PlayerGlassCapsule = RoundedCornerShape(percent = 50)

// Upstream's flat action list, used by the fold layout (FoldControls). The regular toolbar
// builds its actions from the fork's customizable toolbar layout above.
@Composable
internal fun playerControlActions(
    playbackSnapshot: PlayerPlaybackSnapshot,
    resizeMode: PlayerResizeMode,
    onSubtitleClick: () -> Unit,
    onAudioClick: () -> Unit,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onChaptersClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    onSpeedClick: () -> Unit,
    onResizeModeClick: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onSubmitIntroClick: (() -> Unit)?,
): List<PlayerControlAction> =
    listOfNotNull(
        onNextEpisodeClick?.let {
            PlayerControlAction(
                stringResource(Res.string.player_next_episode), it,
                icon = Icons.Rounded.SkipNext, iconSize = 40.dp,
            )
        },
        PlayerControlAction(
            stringResource(Res.string.compose_player_subtitles), onSubtitleClick,
            painter = appIconPainter(AppIconResource.PlayerSubtitles),
        ),
        PlayerControlAction(
            stringResource(Res.string.compose_player_audio), onAudioClick,
            painter = appIconPainter(AppIconResource.PlayerAudioFilled),
        ),
        onChaptersClick?.let {
            PlayerControlAction(
                stringResource(Res.string.compose_player_chapters), it,
                icon = Icons.AutoMirrored.Rounded.Toc,
            )
        },
        onSourcesClick?.let {
            PlayerControlAction(
                stringResource(Res.string.compose_player_sources), it,
                painter = appIconPainter(AppIconResource.PlayerSource),
            )
        },
        onEpisodesClick?.let {
            PlayerControlAction(
                stringResource(Res.string.compose_player_episodes), it,
                painter = appIconPainter(AppIconResource.PlayerEpisodes),
            )
        },
        PlayerControlAction(
            "${stringResource(Res.string.compose_player_speed)} ${formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed)}",
            onSpeedClick, icon = Icons.Rounded.Speed,
        ),
        PlayerControlAction(
            stringResource(resizeMode.labelRes), onResizeModeClick,
            painter = appIconPainter(AppIconResource.PlayerAspectRatio),
        ),
        onOpenInExternalPlayer?.let {
            PlayerControlAction(
                stringResource(Res.string.streams_open_external_player), it,
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
            )
        },
        PlayerControlAction(
            stringResource(Res.string.cd_stream_info), onStreamInfoClick,
            icon = Icons.Rounded.Info,
        ),
        onVideoSettingsClick?.let {
            PlayerControlAction(
                stringResource(Res.string.player_action_video_settings), it,
                icon = Icons.Rounded.Tune,
            )
        },
        onSubmitIntroClick?.let {
            PlayerControlAction(
                stringResource(Res.string.submit_intro_action), it,
                icon = Icons.Rounded.Flag,
            )
        },
    )

internal data class PlayerControlAction(
    val description: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val painter: Painter? = null,
    val iconSize: Dp = 24.dp,
    val popup: (@Composable () -> Unit)? = null,
    val tint: Color = Color.White,
)
