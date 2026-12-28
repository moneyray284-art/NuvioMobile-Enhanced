package com.nuvio.app.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.nuvio.app.core.memory.PlaybackActivity
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.isReducedMotionEnabled
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

private const val LEVEL_UP_BANNER_MS = 5_000L

/**
 * Tells about new badge levels and found secret badges wherever the user is, but never over a video:
 * they wait until it is closed.
 */
@Composable
internal fun ProfileLevelUpHost(
    profileId: Int?,
    isReady: Boolean,
    modifier: Modifier = Modifier,
    watch: suspend (Int) -> Unit = { id -> ProfileLevelUps.watch(id) },
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isPlaying by PlaybackActivity.activeFlow.collectAsState(PlaybackActivity.isActive)
    if (profileId == null || !isReady || isPlaying || !lifecycleState.isAtLeast(Lifecycle.State.STARTED)) return

    LaunchedEffect(profileId) { watch(profileId) }
    val records by ProfileWatchRecordRepository.records.collectAsStateWithLifecycle()
    val pending by ProfileLevelUps.pending.collectAsStateWithLifecycle()
    val toast by NuvioToastController.currentToast.collectAsStateWithLifecycle()
    var opened by remember(profileId) { mutableStateOf<ProfileLevelUp?>(null) }
    val record = records[profileId]
    val newSecret = record?.newSecrets?.firstOrNull()
    val levelUp = pending?.takeIf { waiting -> waiting.profileId == profileId }
    val wornText = stringResource(Res.string.profile_insights_frame_worn)

    ProfileLevelUpBanner(
        levelUp = levelUp.takeIf { newSecret == null && opened == null && toast == null },
        onOpen = { shown ->
            opened = shown
            ProfileLevelUps.shown(shown)
        },
        onDismiss = ProfileLevelUps::shown,
        modifier = modifier,
    )
    if (newSecret != null) {
        ProfileSecretFoundSheet(
            secret = newSecret,
            isTablet = false,
            onWearFrame = {
                ProfileWatchRecordRepository.wearFrame(profileId, ProfileAvatarFrame.Secret)
                NuvioToastController.show(wornText)
            },
            onDismiss = { ProfileWatchRecordRepository.secretShown(profileId, newSecret) },
        )
    } else {
        opened?.let { shown ->
            val milestone = shown.milestones.singleOrNull()
            if (milestone != null) {
                ProfileMilestoneSheet(
                    milestone = milestone,
                    isTablet = false,
                    wornFrame = record?.frame,
                    onWearFrame = { frame -> ProfileWatchRecordRepository.wearFrame(profileId, frame) },
                    onDismiss = { opened = null },
                )
            } else {
                ProfileNewLevelsSheet(
                    milestones = shown.milestones,
                    isTablet = false,
                    onDismiss = { opened = null },
                )
            }
        }
    }
}

@Composable
private fun ProfileLevelUpBanner(
    levelUp: ProfileLevelUp?,
    onOpen: (ProfileLevelUp) -> Unit,
    onDismiss: (ProfileLevelUp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animate = remember { !isReducedMotionEnabled() }
    val haptics = LocalHapticFeedback.current
    var rendered by remember { mutableStateOf(levelUp) }
    if (levelUp != null) rendered = levelUp
    LaunchedEffect(levelUp) {
        if (levelUp == null) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        delay(LEVEL_UP_BANNER_MS)
        onDismiss(levelUp)
    }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    AnimatedVisibility(
        visible = levelUp != null,
        modifier = modifier,
        enter = if (animate) fadeIn() + slideInVertically { -it } else fadeIn(),
        exit = if (animate) fadeOut() + slideOutVertically { -it } else fadeOut(),
    ) {
        val shown = rendered ?: return@AnimatedVisibility
        val milestone = shown.milestones.firstOrNull() ?: return@AnimatedVisibility
        val tokens = MaterialTheme.nuvio
        val tint = milestone.tint(tokens.colors.accent)
        val shape = RoundedCornerShape(24.dp)
        var pulled by remember(shown) { mutableFloatStateOf(0f) }
        val dismiss by rememberUpdatedState { onDismiss(shown) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusBarTop + 8.dp, start = 12.dp, end = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = pulled }
                    .pointerInput(shown) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (pulled < -20.dp.toPx()) dismiss() else pulled = 0f },
                            onDragCancel = { pulled = 0f },
                        ) { change, amount ->
                            change.consume()
                            pulled = (pulled + amount).coerceAtMost(0f)
                        }
                    }
                    .clip(shape)
                    .clickable(role = Role.Button) { onOpen(shown) }
                    .semantics { liveRegion = LiveRegionMode.Polite },
                shape = shape,
                color = tokens.colors.surfacePopover,
                shadowElevation = tokens.elevation.overlay,
                border = BorderStroke(1.dp, tint.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.22f), tint.copy(alpha = 0f))))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProfileBadgeEmblem(milestone = milestone, size = 52.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (shown.milestones.size == 1) {
                                stringResource(
                                    Res.string.profile_insights_level_up_title,
                                    milestone.title(),
                                    milestone.reachedLevels,
                                )
                            } else {
                                stringResource(Res.string.profile_insights_new_levels_title, shown.milestones.size)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (shown.milestones.size == 1) {
                                milestone.kind.requirement(milestone.kind.levels[(milestone.reachedLevels - 1).coerceAtLeast(0)])
                            } else {
                                shown.milestones.map { badge -> badge.title() }.joinToString()
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
