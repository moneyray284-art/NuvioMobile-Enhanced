package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.Slider
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import nuvio.composeapp.generated.resources.player_anime4k_status_active
import nuvio.composeapp.generated.resources.player_anime4k_status_inactive
import nuvio.composeapp.generated.resources.player_anime4k_status_off
import nuvio.composeapp.generated.resources.player_anime4k_title
import nuvio.composeapp.generated.resources.player_anime_motion_desc
import nuvio.composeapp.generated.resources.player_anime_motion_scope_all_media_desc
import nuvio.composeapp.generated.resources.player_anime_motion_title
import nuvio.composeapp.generated.resources.player_anime_preset_fast
import nuvio.composeapp.generated.resources.player_anime_preset_fast_desc
import nuvio.composeapp.generated.resources.player_anime_preset_off
import nuvio.composeapp.generated.resources.player_anime_preset_off_desc
import nuvio.composeapp.generated.resources.player_anime_preset_sharp
import nuvio.composeapp.generated.resources.player_anime_preset_sharp_desc
import nuvio.composeapp.generated.resources.player_anime_preset_soft
import nuvio.composeapp.generated.resources.player_anime_preset_soft_desc
import nuvio.composeapp.generated.resources.player_anime_preset_title
import nuvio.composeapp.generated.resources.player_anime_scope_all_media
import nuvio.composeapp.generated.resources.player_anime_scope_all_media_desc
import nuvio.composeapp.generated.resources.player_video_settings_brightness
import nuvio.composeapp.generated.resources.player_video_settings_contrast
import nuvio.composeapp.generated.resources.player_video_settings_deband
import nuvio.composeapp.generated.resources.player_video_settings_deband_desc
import nuvio.composeapp.generated.resources.player_video_settings_gamma
import nuvio.composeapp.generated.resources.player_video_settings_hdr_peak_detection
import nuvio.composeapp.generated.resources.player_video_settings_hdr_peak_detection_desc
import nuvio.composeapp.generated.resources.player_video_settings_interpolation
import nuvio.composeapp.generated.resources.player_video_settings_interpolation_desc
import nuvio.composeapp.generated.resources.player_video_settings_output_preset
import nuvio.composeapp.generated.resources.player_video_settings_reset_tuning
import nuvio.composeapp.generated.resources.player_video_settings_saturation
import nuvio.composeapp.generated.resources.player_video_settings_title
import nuvio.composeapp.generated.resources.player_video_settings_tone_mapping
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

@Composable
internal fun IosVideoSettingsModal(
    visible: Boolean,
    settings: PlayerSettingsUiState,
    animeStatus: AnimeEnhancementStatus? = null,
    onSettingsChanged: () -> Unit,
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
        titleArtwork = true,
        modifier = modifier,
    ) {
        SeeThroughPanelTheme(enabled = LocalPlayerSideStage.current != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (cinemaDenseSurface) 18.dp else 24.dp,
                    vertical = if (cinemaDenseSurface) 14.dp else 24.dp,
                ),
        ) {
            if (cinemaDenseSurface) {
                CinemaCompactPanelHeader(
                    title = stringResource(Res.string.player_video_settings_title),
                    closeContentDescription = stringResource(Res.string.action_close),
                    onDismiss = onDismiss,
                    trailingActions = {
                        Text(
                            text = stringResource(Res.string.player_video_settings_reset_tuning),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable {
                                    PlayerSettingsRepository.resetIosVideoOutputTuning()
                                    onSettingsChanged()
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        )
                    },
                )
            } else {
                PlayerPanelHeader(
                    title = stringResource(Res.string.player_video_settings_title),
                ) {
                    PlayerDialogButton(
                        label = stringResource(Res.string.player_video_settings_reset_tuning),
                        onClick = {
                            PlayerSettingsRepository.resetIosVideoOutputTuning()
                            onSettingsChanged()
                        },
                    )
                    PlayerDialogButton(
                        label = stringResource(Res.string.action_close),
                        onClick = onDismiss,
                    )
                }
            }

            Spacer(Modifier.height(if (cinemaDenseSurface) 10.dp else 16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val effectivePreset = when {
                    settings.animePresetIndex in 1..3 ->
                        AnimeUpscalerPreset.entries[settings.animePresetIndex]
                    settings.androidAnimeUpscaleEnabled || settings.androidAnimeLineSharpenEnabled ->
                        AnimeUpscalerPreset.Fast
                    else -> AnimeUpscalerPreset.Off
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(Res.string.player_anime4k_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when {
                            animeStatus != null -> stringResource(
                                Res.string.player_anime4k_status_active,
                                animeEnhancementSummary(animeStatus),
                            )
                            effectivePreset != AnimeUpscalerPreset.Off ->
                                stringResource(Res.string.player_anime4k_status_inactive)
                            else -> stringResource(Res.string.player_anime4k_status_off)
                        },
                        color = if (animeStatus != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 13.sp,
                    )
                }

                OptionGroup(
                    title = stringResource(Res.string.player_anime_preset_title),
                    options = AnimeUpscalerPreset.entries,
                    selected = effectivePreset,
                    borderless = cinemaDenseSurface,
                    label = { it.localizedLabel() },
                    description = { it.localizedDescription() },
                    onSelect = {
                        PlayerSettingsRepository.setAnimePresetIndex(it.ordinal)
                        onSettingsChanged()
                    },
                )

                ToggleRow(
                    title = stringResource(Res.string.player_anime_scope_all_media),
                    description = stringResource(Res.string.player_anime_scope_all_media_desc),
                    checked = settings.animeAllMedia,
                    onCheckedChange = {
                        PlayerSettingsRepository.setAnimeAllMedia(it)
                        onSettingsChanged()
                    },
                )

                ToggleRow(
                    title = stringResource(Res.string.player_anime_motion_title),
                    description = stringResource(Res.string.player_anime_motion_desc),
                    checked = settings.iosInterpolationEnabled,
                    onCheckedChange = {
                        PlayerSettingsRepository.setIosInterpolationEnabled(it)
                        onSettingsChanged()
                    },
                )

                ToggleRow(
                    title = stringResource(Res.string.player_anime_scope_all_media),
                    description = stringResource(Res.string.player_anime_motion_scope_all_media_desc),
                    checked = settings.iosInterpolationAllMedia,
                    onCheckedChange = {
                        PlayerSettingsRepository.setIosInterpolationAllMedia(it)
                        onSettingsChanged()
                    },
                )

                OptionGroup(
                    title = stringResource(Res.string.player_video_settings_output_preset),
                    options = IosVideoOutputPreset.entries,
                    selected = settings.iosVideoOutputPreset,
                    borderless = cinemaDenseSurface,
                    label = { it.localizedLabel() },
                    description = { it.localizedDescription() },
                    onSelect = {
                        PlayerSettingsRepository.setIosVideoOutputPreset(it)
                        onSettingsChanged()
                    },
                )

                ToggleRow(
                    title = stringResource(Res.string.player_video_settings_hdr_peak_detection),
                    description = stringResource(Res.string.player_video_settings_hdr_peak_detection_desc),
                    checked = settings.iosHdrComputePeakEnabled,
                    onCheckedChange = {
                        PlayerSettingsRepository.setIosHdrComputePeakEnabled(it)
                        onSettingsChanged()
                    },
                )

                OptionGroup(
                    title = stringResource(Res.string.player_video_settings_tone_mapping),
                    options = IosToneMappingMode.entries,
                    selected = settings.iosToneMappingMode,
                    borderless = cinemaDenseSurface,
                    label = { it.label },
                    onSelect = {
                        PlayerSettingsRepository.setIosToneMappingMode(it)
                        onSettingsChanged()
                    },
                )

                ToggleRow(
                    title = stringResource(Res.string.player_video_settings_deband),
                    description = stringResource(Res.string.player_video_settings_deband_desc),
                    checked = settings.iosDebandEnabled,
                    onCheckedChange = {
                        PlayerSettingsRepository.setIosDebandEnabled(it)
                        onSettingsChanged()
                    },
                )
                PictureSlider(
                    title = stringResource(Res.string.player_video_settings_brightness),
                    value = settings.iosBrightness,
                    onValueChanged = {
                        PlayerSettingsRepository.setIosBrightness(it)
                        onSettingsChanged()
                    },
                )
                PictureSlider(
                    title = stringResource(Res.string.player_video_settings_contrast),
                    value = settings.iosContrast,
                    onValueChanged = {
                        PlayerSettingsRepository.setIosContrast(it)
                        onSettingsChanged()
                    },
                )
                PictureSlider(
                    title = stringResource(Res.string.player_video_settings_saturation),
                    value = settings.iosSaturation,
                    onValueChanged = {
                        PlayerSettingsRepository.setIosSaturation(it)
                        onSettingsChanged()
                    },
                )
                PictureSlider(
                    title = stringResource(Res.string.player_video_settings_gamma),
                    value = settings.iosGamma,
                    onValueChanged = {
                        PlayerSettingsRepository.setIosGamma(it)
                        onSettingsChanged()
                    },
                )
            }
        }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Text(text = description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PictureSlider(
    title: String,
    value: Int,
    onValueChanged: (Int) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(text = value.toString(), color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChanged(it.roundToInt().coerceIn(-50, 50)) },
            valueRange = -50f..50f,
            steps = 99,
        )
    }
}

@Composable
private fun <T> OptionGroup(
    title: String,
    options: List<T>,
    selected: T,
    borderless: Boolean = false,
    label: @Composable (T) -> String,
    description: @Composable ((T) -> String)? = null,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (borderless) 6.dp else 8.dp)) {
        Text(
            text = title,
            color = if (borderless) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurface,
            fontSize = if (borderless) 12.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(if (borderless) 2.dp else 6.dp)) {
            options.forEachIndexed { index, option ->
                val isSelected = option == selected
                if (borderless) {
                    CinemaFocalRowContainer(isFocused = isSelected) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(option) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label(option),
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.88f),
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                                val subtitle = description?.invoke(option)
                                if (!subtitle.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        color = Color.White.copy(alpha = 0.58f),
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    if (!isSelected && index < options.lastIndex && options[index + 1] != selected) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            color = Color.White.copy(alpha = 0.06f),
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.let { it.copy(alpha = it.alpha * 0.35f) }
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = label(option), color = MaterialTheme.colorScheme.onSurface)
                                val subtitle = description?.invoke(option)
                                if (!subtitle.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimeUpscalerPreset.localizedLabel(): String = stringResource(
    when (this) {
        AnimeUpscalerPreset.Off -> Res.string.player_anime_preset_off
        AnimeUpscalerPreset.Fast -> Res.string.player_anime_preset_fast
        AnimeUpscalerPreset.SoftClear -> Res.string.player_anime_preset_soft
        AnimeUpscalerPreset.SharpDetailed -> Res.string.player_anime_preset_sharp
    },
)

@Composable
private fun AnimeUpscalerPreset.localizedDescription(): String = stringResource(
    when (this) {
        AnimeUpscalerPreset.Off -> Res.string.player_anime_preset_off_desc
        AnimeUpscalerPreset.Fast -> Res.string.player_anime_preset_fast_desc
        AnimeUpscalerPreset.SoftClear -> Res.string.player_anime_preset_soft_desc
        AnimeUpscalerPreset.SharpDetailed -> Res.string.player_anime_preset_sharp_desc
    },
)
