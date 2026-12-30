package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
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
            kineticRim = false,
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
    onSubtitleLongClick: (() -> Unit)? = null,
    onAudioClick: () -> Unit,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onChaptersClick: (() -> Unit)? = null,
    onNextEpisodeClick: (() -> Unit)?,
    onLiveChannelsClick: (() -> Unit)? = null,
    onMatchDetailsClick: (() -> Unit)? = null,
    onSpeedClick: () -> Unit,
    speedPickerVisible: Boolean = false,
    onSpeedSelected: (Float) -> Unit = {},
    onSpeedPickerDismiss: () -> Unit = {},
    onResizeModeClick: () -> Unit,
    onResizeModeSelected: (PlayerResizeMode) -> Unit = { onResizeModeClick() },
    speedAvailable: Boolean = true,
    chapters: List<PlayerChapter> = emptyList(),
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onSubmitIntroClick: (() -> Unit)?,
    qualityLabel: String? = null,
    onQualityClick: (() -> Unit)? = null,
    onSwitchEngineClick: (() -> Unit)? = null,
    onInfoClick: (() -> Unit)? = null,
    onRateClick: (() -> Unit)? = null,
    onCastListClick: (() -> Unit)? = null,
    userRating: Int? = null,
    sleepTimer: PlayerSleepTimerControl? = null,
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
    cinemaPopoverMaxWidth: Dp = 350.dp,
    cinemaPopoverMaxHeight: Dp = 600.dp,
    dockFit: CinemaDockFit? = null,
) {
    val availableActions = buildMap<PlayerToolbarButton, PlayerControlAction> {
        onNextEpisodeClick?.let {
            this[PlayerToolbarButton.NEXT_EPISODE] = PlayerControlAction(
                stringResource(Res.string.player_next_episode), it,
                icon = Icons.Rounded.SkipNext, iconSize = 40.dp,
            )
        }
        onLiveChannelsClick?.let {
            this[PlayerToolbarButton.LIVE_CHANNELS] = PlayerControlAction(
                stringResource(Res.string.compose_player_channels), it,
                icon = Icons.Rounded.Tv,
            )
        }
        onMatchDetailsClick?.let {
            this[PlayerToolbarButton.MATCH_DETAILS] = PlayerControlAction(
                stringResource(Res.string.player_match_details), it,
                icon = Icons.Rounded.Leaderboard,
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
                    cinemaMaxHeight = if (cinemaLayout && dockFit == null) cinemaPopoverMaxHeight else Dp.Unspecified,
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
            onLongClick = onSubtitleLongClick,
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
        onCastListClick?.let {
            this[PlayerToolbarButton.CAST] = PlayerControlAction(
                stringResource(Res.string.settings_meta_cast), it,
                icon = Icons.Rounded.People,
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
        sleepTimer?.let {
            this[PlayerToolbarButton.SLEEP_TIMER] = PlayerControlAction(
                sleepTimerLabel(it), it.onClick,
                icon = Icons.Rounded.Bedtime,
                tint = sleepTimerTint(it),
                popup = {
                    PlayerSleepTimerPopup(
                        control = it,
                        cinemaMaxHeight = if (cinemaLayout && dockFit == null) cinemaPopoverMaxHeight else Dp.Unspecified,
                    )
                },
            )
        }
        onSubmitIntroClick?.let {
            this[PlayerToolbarButton.SUBMIT_INTRO] = PlayerControlAction(
                stringResource(Res.string.submit_intro_action), it,
                icon = Icons.Rounded.Flag,
            )
        }
    }
    val playerSettings by PlayerSettingsRepository.uiState.collectAsState()
    val toolbarLayout = playerSettings.toolbarLayout.let { saved ->
        if (dockFit == null) saved else saved.fittedToDock(dockFit.maxWidth, dockFit.openButton) { it in availableActions }
    }
    val primaryActions = toolbarLayout.visibleButtons.mapNotNull(availableActions::get)
    val openAction = dockFit?.openButton?.let(availableActions::get)
    val overflowActions = toolbarLayout.overflowButtons.mapNotNull(availableActions::get)
    val hasOverflow = overflowActions.isNotEmpty()
    val scrollState = rememberScrollState()
    var expanded by remember(if (cinemaLayout) Unit else hasOverflow) { mutableStateOf(false) }
    if (cinemaLayout) {
        // Beside the small film these lists take the place of the menu there, as the film's own seek bar is at the strip.
        val stageMenus = if (dockFit == null) null else LocalStageMenuSlot.current
        var listInMenu by remember { mutableStateOf<PlayerToolbarButton?>(null) }
        val shownList = listInMenu.takeIf { expanded }
        val openBesideFilm: (PlayerToolbarButton) -> Unit = { button ->
            listInMenu = button
            expanded = true
            onMoreMenuOpenChange(true)
        }
        val overflowSet = toolbarLayout.overflowButtons.toSet()
        val showZoomBar = PlayerToolbarButton.RESIZE in overflowSet
        val showSpeedInDock = PlayerToolbarButton.SPEED in overflowSet && speedAvailable
        val qualityTitle = stringResource(Res.string.player_toolbar_button_quality)
        val rateTitle = stringResource(Res.string.user_rating_action_rate)
        val sleepTimerTitle = stringResource(Res.string.player_sleep_timer)
        val cinemaRows = buildList {
            cinemaListOverflowButtons(toolbarLayout.overflowButtons).forEach { button ->
                val action = availableActions[button] ?: return@forEach
                val title = when (button) {
                    PlayerToolbarButton.QUALITY -> qualityTitle
                    PlayerToolbarButton.RATE -> rateTitle
                    PlayerToolbarButton.SLEEP_TIMER -> sleepTimerTitle
                    else -> action.description
                }
                val subtitle = when (button) {
                    PlayerToolbarButton.CHAPTERS -> cinemaChapterSubtitle(chapters, displayedPositionMs)
                    PlayerToolbarButton.PLAYBACK_INFO -> cinemaPlaybackInfoSubtitle(playbackSnapshot)
                    PlayerToolbarButton.QUALITY -> qualityLabel?.takeIf {
                        it.isNotBlank() && !it.equals(qualityTitle, ignoreCase = true)
                    }
                    PlayerToolbarButton.RATE -> userRating?.let { "$it / 10" }
                    PlayerToolbarButton.SLEEP_TIMER ->
                        sleepTimer?.takeIf { it.timer != null }?.let { sleepTimerLabel(it) }
                    else -> null
                }
                add(
                    CinemaMoreMenuRow(
                        title = title,
                        subtitle = subtitle,
                        icon = action.icon,
                        painter = action.painter,
                        tint = action.tint,
                        showChevron = button.opensCinemaSubPanel(),
                        opensInMenu = button == PlayerToolbarButton.SLEEP_TIMER && stageMenus != null,
                        onClick = if (button == PlayerToolbarButton.SLEEP_TIMER && stageMenus != null) {
                            { openBesideFilm(button) }
                        } else {
                            action.onClick
                        },
                    ),
                )
            }
            onDiscTitlesClick?.let {
                add(
                    CinemaMoreMenuRow(
                        title = stringResource(Res.string.player_disc_titles),
                        subtitle = playbackSnapshot.discTitles.takeIf { titles -> titles.size > 1 }?.let { titles ->
                            "${titles.size}"
                        },
                        icon = Icons.Rounded.Album,
                        showChevron = true,
                        onClick = it,
                    ),
                )
            }
            onPartyClick?.let {
                add(
                    CinemaMoreMenuRow(
                        title = stringResource(Res.string.party_title),
                        icon = Icons.Rounded.Groups,
                        tint = if (partyActive) MaterialTheme.colorScheme.primary else Color.White,
                        showChevron = true,
                        onClick = it,
                    ),
                )
            }
            onContentAdvisoryClick?.let {
                add(
                    CinemaMoreMenuRow(
                        title = stringResource(Res.string.player_content_advisory),
                        icon = Icons.Rounded.Info,
                        showChevron = true,
                        onClick = it,
                    ),
                )
            }
        }
        val hasCinemaUtility = showSpeedInDock ||
            onOrientationToggleClick != null ||
            onPictureInPictureClick != null ||
            onCastClick != null
        val hasCinemaMenuContent = showZoomBar || cinemaRows.isNotEmpty() || hasCinemaUtility
        val besideFilm = if (stageMenus != null && hasCinemaMenuContent) {
            listOf(PlayerToolbarButton.SLEEP_TIMER, PlayerToolbarButton.SPEED)
        } else {
            emptyList()
        }

        val dismissMenu = {
            expanded = false
            onMoreMenuOpenChange(false)
        }
        LaunchedEffect(cinemaPopoverDismissTick) {
            expanded = false
            onMoreMenuOpenChange(false)
        }
        LaunchedEffect(hasCinemaMenuContent) {
            if (!hasCinemaMenuContent && expanded) {
                expanded = false
                onMoreMenuOpenChange(false)
            }
        }
        val openOverFilm = when {
            sleepTimer?.pickerVisible == true -> PlayerToolbarButton.SLEEP_TIMER
            speedPickerVisible -> PlayerToolbarButton.SPEED
            else -> null
        }
        if (openOverFilm != null && openOverFilm in besideFilm) {
            // Still open over the film when that moved aside, for the credits.
            LaunchedEffect(openOverFilm) {
                if (openOverFilm == PlayerToolbarButton.SPEED) onSpeedPickerDismiss() else sleepTimer?.onDismiss?.invoke()
                openBesideFilm(openOverFilm)
            }
        }
        Box(
            modifier = if (dockFit == null) modifier.fillMaxWidth() else modifier,
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (primaryActions.isNotEmpty() || hasCinemaMenuContent) {
                val soloSolidMoreButton = primaryActions.isEmpty() && hasCinemaMenuContent && expanded
                Row(
                    modifier = Modifier
                        .then(
                            if (soloSolidMoreButton) {
                                Modifier
                            } else {
                                Modifier.playerLiquidGlass(
                                    shape = if (primaryActions.isEmpty()) CircleShape else PlayerGlassCapsule,
                                    refractionHeight = 6.dp,
                                    refractionAmount = 8.dp,
                                )
                            },
                        )
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (primaryActions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(scrollState),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            primaryActions.forEach { action ->
                                val listButton = besideFilm.firstOrNull { availableActions[it] === action }
                                Box {
                                    CinemaDockAction(
                                        action = if (listButton != null) {
                                            action.copy(onClick = { if (shownList == listButton) dismissMenu() else openBesideFilm(listButton) })
                                        } else {
                                            action
                                        },
                                        selected = if (listButton != null) shownList == listButton else action === openAction && !expanded,
                                        onInteraction = onInteraction,
                                    )
                                    if (listButton == null) action.popup?.invoke()
                                }
                            }
                        }
                    }
                    if (primaryActions.isNotEmpty() && hasCinemaMenuContent) {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .width(1.dp)
                                .height(18.dp)
                                .background(Color.White.copy(alpha = 0.16f)),
                        )
                    }
                    if (hasCinemaMenuContent) {
                        Box {
                            IconButton(
                                onClick = {
                                    listInMenu = null
                                    expanded = !expanded
                                    onMoreMenuOpenChange(expanded)
                                    onInteraction()
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                CinemaDockIcon(
                                    description = stringResource(Res.string.compose_player_more_actions),
                                    icon = Icons.Rounded.MoreHoriz,
                                    selected = expanded && (shownList == null || primaryActions.none { it === availableActions[shownList] }),
                                )
                            }
                            // The menu goes away with the tap on its row, so the picker stands at the menu's button.
                            if (PlayerToolbarButton.SLEEP_TIMER in overflowSet && besideFilm.isEmpty()) {
                                availableActions[PlayerToolbarButton.SLEEP_TIMER]?.popup?.invoke()
                            }
                            if (stageMenus != null) {
                                val menu = if (shownList == PlayerToolbarButton.SLEEP_TIMER && sleepTimer != null) {
                                    StageMenu(dismissMenu, title = sleepTimerHeading(sleepTimer)) {
                                        SleepTimerOptions(
                                            control = sleepTimer.copy(
                                                onSelected = { choice ->
                                                    sleepTimer.onSelected(choice)
                                                    dismissMenu()
                                                },
                                            ),
                                            besideFilm = true,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                    }
                                } else if (shownList == PlayerToolbarButton.SPEED) {
                                    StageMenu(dismissMenu, title = stringResource(Res.string.compose_player_speed)) {
                                        PlayerSpeedOptions(
                                            currentSpeed = playbackSnapshot.playbackSpeed,
                                            onSpeedSelected = { speed ->
                                                onSpeedSelected(speed)
                                                dismissMenu()
                                            },
                                            besideFilm = true,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                    }
                                } else if (expanded) {
                                    StageMenu(dismissMenu) {
                                        CinemaMoreMenuContent(
                                            showZoomBar = showZoomBar,
                                            resizeMode = resizeMode,
                                            onResizeModeSelected = onResizeModeSelected,
                                            rows = cinemaRows,
                                            showSpeedInDock = showSpeedInDock,
                                            playbackSpeed = playbackSnapshot.playbackSpeed,
                                            onSpeedSelected = onSpeedSelected,
                                            onOrientationToggleClick = onOrientationToggleClick,
                                            isPortraitPlayback = isPortraitPlayback,
                                            onPictureInPictureClick = onPictureInPictureClick,
                                            onCastClick = onCastClick,
                                            isCasting = isCasting,
                                            onInteraction = onInteraction,
                                            onDismiss = dismissMenu,
                                        )
                                    }
                                } else {
                                    null
                                }
                                SideEffect { stageMenus.menu = menu }
                                DisposableEffect(stageMenus) { onDispose { stageMenus.menu = null } }
                            } else CinemaMoreMenuPopup(
                                expanded = expanded,
                                showZoomBar = showZoomBar,
                                resizeMode = resizeMode,
                                onResizeModeSelected = onResizeModeSelected,
                                rows = cinemaRows,
                                showSpeedInDock = showSpeedInDock,
                                playbackSpeed = playbackSnapshot.playbackSpeed,
                                onSpeedSelected = onSpeedSelected,
                                onOrientationToggleClick = onOrientationToggleClick,
                                isPortraitPlayback = isPortraitPlayback,
                                onPictureInPictureClick = onPictureInPictureClick,
                                onCastClick = onCastClick,
                                isCasting = isCasting,
                                maxWidth = cinemaPopoverMaxWidth,
                                maxHeight = cinemaPopoverMaxHeight,
                                onInteraction = onInteraction,
                                onDismiss = dismissMenu,
                            )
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
                                    onLongClick = action.onLongClick?.let { longClick ->
                                        {
                                            onInteraction()
                                            longClick()
                                        }
                                    },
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
    onLongClick: (() -> Unit)? = null,
) {
    val buttonModifier = if (circularGlass) {
        Modifier.size(44.dp).playerLiquidGlass(CircleShape, refractionHeight = 6.dp, refractionAmount = 8.dp)
    } else {
        Modifier.size(48.dp)
    }
    if (onLongClick != null) {
        Box(
            modifier = buttonModifier
                .clip(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            PlayerActionIcon(description, icon, painter, iconSize, tint)
        }
        return
    }
    IconButton(onClick = onClick, modifier = buttonModifier) {
        PlayerActionIcon(description, icon, painter, iconSize, tint)
    }
}

@Composable
private fun CinemaDockAction(
    action: PlayerControlAction,
    selected: Boolean,
    onInteraction: () -> Unit,
) {
    val icon: @Composable () -> Unit = {
        CinemaDockIcon(action.description, action.icon, action.painter, action.tint, selected)
    }
    val onClick = {
        onInteraction()
        action.onClick()
    }
    val onLongClick = action.onLongClick
    if (onLongClick != null) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = {
                        onInteraction()
                        onLongClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        return
    }
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        icon()
    }
}

/** The button whose panel is open stands on a white circle that stays inside the strip. */
@Composable
private fun CinemaDockIcon(
    description: String,
    icon: ImageVector?,
    painter: Painter? = null,
    tint: Color = Color.White,
    selected: Boolean = false,
) {
    if (selected) {
        Box(
            modifier = Modifier.requiredSize(34.dp).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            PlayerActionIcon(description, icon, painter, 20.dp, Color(0xFF090B10))
        }
    } else {
        PlayerActionIcon(description, icon, painter, 20.dp, tint)
    }
}

@Composable
private fun PlayerActionIcon(
    description: String,
    icon: ImageVector?,
    painter: Painter?,
    iconSize: Dp,
    tint: Color,
) {
    if (painter != null) {
        Icon(painter, description, tint = tint, modifier = Modifier.size(iconSize))
    } else if (icon != null) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(iconSize))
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
    speedPickerVisible: Boolean,
    onSpeedSelected: (Float) -> Unit,
    onSpeedPickerDismiss: () -> Unit,
    onResizeModeClick: () -> Unit,
    onResizeModeSelected: (PlayerResizeMode) -> Unit = { onResizeModeClick() },
    speedAvailable: Boolean = true,
    chapters: List<PlayerChapter> = emptyList(),
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onStreamInfoClick: () -> Unit,
    onSubmitIntroClick: (() -> Unit)?,
    onSubtitleLongClick: (() -> Unit)? = null,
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
            onLongClick = onSubtitleLongClick,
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
            popup = {
                PlayerSpeedPopup(
                    visible = speedPickerVisible,
                    currentSpeed = playbackSnapshot.playbackSpeed,
                    onSpeedSelected = onSpeedSelected,
                    onDismiss = onSpeedPickerDismiss,
                )
            },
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
    val onLongClick: (() -> Unit)? = null,
)
