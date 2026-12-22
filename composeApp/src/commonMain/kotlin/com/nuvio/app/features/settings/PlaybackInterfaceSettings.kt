package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogOption
import com.nuvio.app.core.ui.DialogSurface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.player.LegacyPlayerButtonLayouts
import com.nuvio.app.features.player.PlayerSkipSecondsOptions
import com.nuvio.app.features.player.MaxSeekPreviewMakers
import com.nuvio.app.features.player.MinSeekPreviewMakers
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.formatPlaybackSpeedLabel
import com.nuvio.app.features.player.isNativePanelGlassSupported
import com.nuvio.app.features.player.seekpreview.SeekPreviewDisk
import com.nuvio.app.features.player.seekpreview.SeekPreviewFullSet
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.features.player.PlayerSettingsUiState
import com.nuvio.app.features.player.CinemaBadgeLimit
import com.nuvio.app.features.player.CinemaBadgeMode
import com.nuvio.app.features.player.PlayerLayoutMode
import com.nuvio.app.core.ui.nuvio

@Composable
internal fun PlaybackInterfaceSettings(
    isTablet: Boolean,
    settings: PlayerSettingsUiState,
) {
    var showHoldToSpeedValueDialog by remember { mutableStateOf(false) }
    var skipDirectionDialog by remember { mutableStateOf<Boolean?>(null) } // true = forward
    var showToolbarLayoutDialog by remember { mutableStateOf(false) }
    var showLegacyBottomButtonsDialog by remember { mutableStateOf(false) }
    var showLegacyTopButtonsDialog by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 12.dp)) {
        SettingsSection(
            title = stringResource(Res.string.settings_playback_page_interface),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsChipRow(
                    title = stringResource(Res.string.settings_playback_player_layout),
                    description = stringResource(Res.string.settings_playback_player_layout_description),
                    isTablet = isTablet,
                ) {
                    val tokens = MaterialTheme.nuvio
                    val options = listOf(
                        PlayerLayoutMode.LEGACY to stringResource(Res.string.settings_playback_layout_legacy),
                        PlayerLayoutMode.MODERN to stringResource(Res.string.settings_playback_layout_modern),
                        PlayerLayoutMode.CINEMA to stringResource(Res.string.settings_playback_layout_cinema),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(tokens.colors.surfaceCard.copy(alpha = 0.72f))
                            .border(1.dp, tokens.colors.textPrimary.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        options.forEach { (mode, label) ->
                            val selected = settings.playerLayoutMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { PlayerSettingsRepository.setPlayerLayoutMode(mode) }
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.colors.textSecondary,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                if (settings.playerLayoutMode == PlayerLayoutMode.CINEMA) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsChipRow(
                        title = stringResource(Res.string.settings_playback_cinema_badges),
                        description = cinemaBadgeModeDescription(settings.cinemaBadgeMode),
                        isTablet = isTablet,
                    ) {
                        val tokens = MaterialTheme.nuvio
                        val badgeModeOptions = listOf(
                            CinemaBadgeMode.AUTO to stringResource(Res.string.settings_playback_cinema_badges_auto),
                            CinemaBadgeMode.TEXT_PILLS to stringResource(Res.string.settings_playback_cinema_badges_text),
                            CinemaBadgeMode.FUSION to stringResource(Res.string.settings_playback_cinema_badges_fusion),
                            CinemaBadgeMode.OFF to stringResource(Res.string.settings_playback_cinema_badges_off),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(tokens.colors.surfaceCard.copy(alpha = 0.72f))
                                .border(1.dp, tokens.colors.textPrimary.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                .padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            badgeModeOptions.forEach { (mode, label) ->
                                val selected = settings.cinemaBadgeMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { PlayerSettingsRepository.setCinemaBadgeMode(mode) }
                                        .padding(horizontal = 6.dp, vertical = 9.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.colors.textSecondary,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    if (settings.cinemaBadgeMode != CinemaBadgeMode.OFF) {
                        SettingsGroupDivider(isTablet = isTablet)
                        SettingsChipRow(
                            title = stringResource(Res.string.settings_playback_cinema_badges_max),
                            description = stringResource(Res.string.settings_playback_cinema_badges_max_description),
                            isTablet = isTablet,
                        ) {
                            val tokens = MaterialTheme.nuvio
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tokens.colors.surfaceCard.copy(alpha = 0.72f))
                                    .border(1.dp, tokens.colors.textPrimary.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                                    .padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CinemaBadgeLimit.entries.forEach { limit ->
                                    val selected = settings.cinemaBadgeLimit == limit
                                    val label = if (limit == CinemaBadgeLimit.ALL) {
                                        stringResource(Res.string.settings_playback_cinema_badges_max_all)
                                    } else {
                                        limit.storageId
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { PlayerSettingsRepository.setCinemaBadgeLimit(limit) }
                                            .padding(horizontal = 4.dp, vertical = 9.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.colors.textSecondary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_show_title_logo),
                    description = stringResource(Res.string.settings_playback_show_title_logo_description),
                    checked = settings.showPlayerTitleLogo,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowPlayerTitleLogo,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_control_glass),
                    description = stringResource(Res.string.settings_playback_control_glass_description),
                    checked = settings.playerControlGlassEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setPlayerControlGlassEnabled,
                )
                if (isNativePanelGlassSupported()) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_playback_panel_glass),
                        description = stringResource(Res.string.settings_playback_panel_glass_description),
                        checked = settings.playerPanelGlassEnabled,
                        isTablet = isTablet,
                        onCheckedChange = PlayerSettingsRepository::setPlayerPanelGlassEnabled,
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_avoid_display_cutout),
                    description = stringResource(Res.string.settings_playback_avoid_display_cutout_description),
                    checked = settings.avoidDisplayCutout,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setAvoidDisplayCutout,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_show_skip_buttons),
                    description = stringResource(Res.string.settings_playback_show_skip_buttons_description),
                    checked = settings.showSkipButtons,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowSkipButtons,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_show_end_time),
                    description = stringResource(Res.string.settings_playback_show_end_time_description),
                    checked = settings.showEndTime,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowEndTime,
                )
                if (settings.playerLayoutMode != PlayerLayoutMode.LEGACY) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_toolbar_layout),
                        description = stringResource(Res.string.settings_playback_toolbar_layout_description),
                        isTablet = isTablet,
                        onClick = { showToolbarLayoutDialog = true },
                    )
                } else {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_legacy_top_buttons),
                        description = stringResource(Res.string.settings_playback_legacy_top_buttons_description),
                        isTablet = isTablet,
                        onClick = { showLegacyTopButtonsDialog = true },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_legacy_bottom_buttons),
                        description = stringResource(Res.string.settings_playback_legacy_bottom_buttons_description),
                        isTablet = isTablet,
                        onClick = { showLegacyBottomButtonsDialog = true },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_show_loading_overlay),
                    description = stringResource(Res.string.settings_playback_show_loading_overlay_description),
                    checked = settings.showLoadingOverlay,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowLoadingOverlay,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_exo_chapters),
                    description = stringResource(Res.string.settings_playback_exo_chapters_description),
                    checked = settings.androidExoChaptersEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setAndroidExoChaptersEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_chapter_title),
                    description = stringResource(Res.string.settings_playback_chapter_title_description),
                    checked = settings.chapterTitleEnabled,
                    enabled = settings.androidExoChaptersEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setChapterTitleEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.playback_show_loading_status),
                    description = stringResource(Res.string.playback_show_loading_status_sub),
                    checked = settings.showPlayerLoadingStatus,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowPlayerLoadingStatus,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_pause_overlay),
                    description = stringResource(Res.string.settings_playback_pause_overlay_description),
                    checked = settings.pauseOverlayEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setPauseOverlayEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_parental_guide),
                    description = stringResource(Res.string.settings_playback_parental_guide_description),
                    checked = settings.showParentalGuide,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowParentalGuide,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_movie_recommendations),
                    description = stringResource(Res.string.settings_playback_movie_recommendations_description),
                    checked = settings.movieRecommendationsEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setMovieRecommendationsEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_mini_player),
                    description = stringResource(Res.string.settings_playback_mini_player_description),
                    checked = settings.miniPlayerEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setMiniPlayerEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_seek_preview),
                    description = stringResource(Res.string.settings_playback_seek_preview_description),
                    checked = settings.seekPreviewEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setSeekPreviewEnabled,
                )
                if (settings.seekPreviewEnabled && !settings.externalPlayerEnabled && SeekPreviewDisk.supported) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_playback_seek_preview_mobile_data),
                        description = stringResource(Res.string.settings_playback_seek_preview_mobile_data_description),
                        checked = settings.seekPreviewMobileDataEnabled,
                        isTablet = isTablet,
                        onCheckedChange = PlayerSettingsRepository::setSeekPreviewMobileDataEnabled,
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSliderRow(
                        title = stringResource(Res.string.settings_playback_seek_preview_makers),
                        description = stringResource(Res.string.settings_playback_seek_preview_makers_description),
                        value = settings.seekPreviewMakers,
                        valueRange = MinSeekPreviewMakers..MaxSeekPreviewMakers,
                        step = 1,
                        isTablet = isTablet,
                        onValueChange = PlayerSettingsRepository::setSeekPreviewMakers,
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_playback_seek_preview_detailed_logs),
                        description = stringResource(Res.string.settings_playback_seek_preview_detailed_logs_description),
                        checked = settings.seekPreviewDetailedLogsEnabled,
                        isTablet = isTablet,
                        onCheckedChange = PlayerSettingsRepository::setSeekPreviewDetailedLogsEnabled,
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    var clearedSets by remember { mutableStateOf<Int?>(null) }
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_seek_preview_clear),
                        description = clearedSets?.let {
                            stringResource(Res.string.settings_playback_seek_preview_cleared, it)
                        } ?: stringResource(Res.string.settings_playback_seek_preview_clear_description),
                        isTablet = isTablet,
                        onClick = { clearedSets = SeekPreviewFullSet.clearAll() },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_touch_gestures),
                    description = stringResource(Res.string.settings_playback_touch_gestures_description),
                    checked = settings.touchGesturesEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setTouchGesturesEnabled,
                )
                if (settings.touchGesturesEnabled && !settings.externalPlayerEnabled) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_playback_swipe_to_seek),
                        description = stringResource(Res.string.settings_playback_swipe_to_seek_description),
                        checked = settings.swipeToSeekEnabled,
                        isTablet = isTablet,
                        onCheckedChange = PlayerSettingsRepository::setSwipeToSeekEnabled,
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_remember_brightness),
                    description = stringResource(Res.string.settings_playback_remember_brightness_description),
                    checked = settings.rememberBrightness,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setRememberBrightness,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_hold_to_speed),
                    description = stringResource(Res.string.settings_playback_hold_to_speed_description),
                    checked = settings.holdToSpeedEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setHoldToSpeedEnabled,
                )
                if (settings.holdToSpeedEnabled && !settings.externalPlayerEnabled) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_hold_speed),
                        description = formatPlaybackSpeedLabel(settings.holdToSpeedValue),
                        isTablet = isTablet,
                        onClick = { showHoldToSpeedValueDialog = true },
                    )
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_playback_skip_backward),
                    description = stringResource(
                        Res.string.settings_playback_skip_seconds_value,
                        settings.skipBackwardSeconds,
                    ),
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onClick = { skipDirectionDialog = false },
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.settings_playback_skip_forward),
                    description = stringResource(
                        Res.string.settings_playback_skip_seconds_value,
                        settings.skipForwardSeconds,
                    ),
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onClick = { skipDirectionDialog = true },
                )
            }
        }
    }

    if (showToolbarLayoutDialog) {
        PlayerToolbarSettingsDialog(
            layout = settings.toolbarLayout,
            onLayoutChange = PlayerSettingsRepository::setToolbarLayout,
            onDismiss = { showToolbarLayoutDialog = false },
        )
    }

    if (showLegacyTopButtonsDialog) {
        LegacyPlayerButtonsSettingsDialog(
            title = stringResource(Res.string.settings_playback_legacy_top_buttons),
            layout = settings.legacyTopButtons,
            defaultLayout = LegacyPlayerButtonLayouts.DefaultTop,
            label = { it.labelRes },
            onLayoutChange = PlayerSettingsRepository::setLegacyTopButtons,
            onDismiss = { showLegacyTopButtonsDialog = false },
        )
    }

    if (showLegacyBottomButtonsDialog) {
        LegacyPlayerButtonsSettingsDialog(
            title = stringResource(Res.string.settings_playback_legacy_bottom_buttons),
            layout = settings.legacyBottomButtons,
            defaultLayout = LegacyPlayerButtonLayouts.DefaultBottom,
            label = { it.labelRes },
            onLayoutChange = PlayerSettingsRepository::setLegacyBottomButtons,
            onDismiss = { showLegacyBottomButtonsDialog = false },
        )
    }

    skipDirectionDialog?.let { forward ->
        SkipSecondsDialog(
            title = stringResource(
                if (forward) Res.string.settings_playback_skip_forward else Res.string.settings_playback_skip_backward,
            ),
            selectedSeconds = if (forward) settings.skipForwardSeconds else settings.skipBackwardSeconds,
            onSelected = { seconds ->
                if (forward) {
                    PlayerSettingsRepository.setSkipForwardSeconds(seconds)
                } else {
                    PlayerSettingsRepository.setSkipBackwardSeconds(seconds)
                }
                skipDirectionDialog = null
            },
            onDismiss = { skipDirectionDialog = null },
        )
    }

    if (showHoldToSpeedValueDialog) {
        HoldToSpeedValueDialog(
            selectedSpeed = settings.holdToSpeedValue,
            onSpeedSelected = { speed ->
                PlayerSettingsRepository.setHoldToSpeedValue(speed)
                showHoldToSpeedValueDialog = false
            },
            onDismiss = { showHoldToSpeedValueDialog = false },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun HoldToSpeedValueDialog(
    selectedSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

    DialogSurface(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.settings_playback_hold_speed),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { speed ->
                val isSelected = speed == selectedSpeed
                DialogOption(
                    text = formatPlaybackSpeedLabel(speed),
                    selected = isSelected,
                    onClick = { onSpeedSelected(speed) },
                )
            }
        }

        DialogButtons {
            DialogButton(
                text = stringResource(Res.string.action_done),
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun SkipSecondsDialog(
    title: String,
    selectedSeconds: Int,
    onSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    DialogSurface(
        onDismissRequest = onDismiss,
        title = title,
        message = stringResource(Res.string.settings_playback_skip_description),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlayerSkipSecondsOptions.forEach { seconds ->
                DialogOption(
                    text = stringResource(Res.string.settings_playback_skip_seconds_value, seconds),
                    selected = seconds == selectedSeconds,
                    onClick = { onSelected(seconds) },
                )
            }
        }
        DialogButtons {
            DialogButton(
                text = stringResource(Res.string.action_cancel),
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun cinemaBadgeModeDescription(mode: CinemaBadgeMode): String = when (mode) {
    CinemaBadgeMode.AUTO -> stringResource(Res.string.settings_playback_cinema_badges_auto_description)
    CinemaBadgeMode.TEXT_PILLS -> stringResource(Res.string.settings_playback_cinema_badges_text_description)
    CinemaBadgeMode.FUSION -> stringResource(Res.string.settings_playback_cinema_badges_fusion_description)
    CinemaBadgeMode.OFF -> stringResource(Res.string.settings_playback_cinema_badges_off_description)
}
