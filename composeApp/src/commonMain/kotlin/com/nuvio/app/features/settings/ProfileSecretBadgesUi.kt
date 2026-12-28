package com.nuvio.app.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Goes around in a circle, so it ends where it starts. */
internal val RainbowColors = listOf(
    Color(0xFFFF7AC6),
    Color(0xFFA78BFA),
    Color(0xFF38BDF8),
    Color(0xFF34E5C3),
    Color(0xFFFFD166),
    Color(0xFFFF7AC6),
)
internal val SecretColor = Color(0xFFC4B5FD)

private const val HIDDEN_BADGE_NAME = "???"
private const val SECRET_MEDAL_LEVEL = 3

/** [secret] is null for one that was not found yet. */
@Composable
internal fun ProfileSecretBadgeCard(
    secret: ProfileSecretBadge?,
    isWorn: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    ProfileBadgeCard(
        emblem = { size -> ProfileSecretEmblem(secret = secret, size = size, isWorn = isWorn) },
        title = secret?.title() ?: HIDDEN_BADGE_NAME,
        label = stringResource(Res.string.profile_insights_secret_badge),
        tint = SecretColor.takeIf { secret != null },
        border = if (secret != null) {
            BorderStroke(1.5.dp, Brush.linearGradient(RainbowColors))
        } else {
            BorderStroke(1.dp, tokens.colors.borderSubtle)
        },
        onClick = onClick,
    ) {
        if (secret != null) {
            Text(
                text = stringResource(Res.string.profile_insights_secret_found),
                style = MaterialTheme.typography.labelSmall,
                color = tokens.colors.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ProfileSecretEmblem(
    secret: ProfileSecretBadge?,
    size: Dp,
    modifier: Modifier = Modifier,
    isWorn: Boolean = false,
) {
    val tokens = MaterialTheme.nuvio
    val hiddenRing = tokens.colors.borderStrong
    val hiddenFace = tokens.colors.surface
    val twinkle = rememberTwinkle(isWorn = isWorn)
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val middle = Offset(this.size.width / 2f, this.size.height / 2f)
                val medal = profileMedalPath(middle, this.size.minDimension * 0.37f, SECRET_MEDAL_LEVEL)
                val face = profileMedalPath(middle, this.size.minDimension * 0.295f, SECRET_MEDAL_LEVEL)
                val rainbow = Brush.sweepGradient(RainbowColors, middle)
                val ringWidth = this.size.minDimension * 0.055f
                val radius = (this.size.minDimension - ringWidth) / 2f
                val dash = this.size.minDimension * 0.08f
                onDrawBehind {
                    if (secret == null) {
                        drawCircle(
                            color = hiddenRing,
                            radius = radius,
                            style = Stroke(
                                width = ringWidth * 0.6f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                            ),
                        )
                        drawPath(medal, hiddenRing)
                        drawPath(face, hiddenFace)
                    } else {
                        drawBadgeGlow(SecretColor)
                        drawCircle(rainbow, radius, style = Stroke(ringWidth))
                        drawPath(medal, rainbow)
                        drawPath(face, Brush.linearGradient(listOf(Color(0xFF1B1430), Color(0xFF43307A))))
                        drawSparkles(twinkle())
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (secret == null) {
            Text(
                text = "?",
                fontSize = (size.value * 0.3f).sp,
                color = tokens.colors.textMuted,
                fontWeight = FontWeight.Bold,
            )
        } else {
            Icon(
                imageVector = secret.icon(),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.32f),
            )
        }
    }
}

/** Says what a found badge was for, and nothing about one that is still hidden. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSecretBadgeSheet(
    secret: ProfileSecretBadge?,
    isTablet: Boolean,
    wornFrame: ProfileAvatarFrame?,
    onWearFrame: (ProfileAvatarFrame?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, showCloseButton = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTablet) 24.dp else 18.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileSheetHeader(
                title = secret?.title() ?: HIDDEN_BADGE_NAME,
                subtitle = stringResource(Res.string.profile_insights_secret_badge),
                sheetState = sheetState,
                onDismiss = onDismiss,
            )
            ProfileSecretEmblem(
                secret = secret,
                size = 140.dp,
                modifier = Modifier.padding(vertical = 24.dp),
                isWorn = secret != null && wornFrame == ProfileAvatarFrame.Secret,
            )
            Text(
                text = secret?.story() ?: stringResource(Res.string.profile_insights_secret_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
            if (secret != null) {
                val isWorn = wornFrame == ProfileAvatarFrame.Secret
                NuvioPrimaryButton(
                    text = stringResource(
                        if (isWorn) Res.string.profile_insights_frame_take_off else Res.string.profile_insights_secret_wear,
                    ),
                    onClick = {
                        onWearFrame(ProfileAvatarFrame.Secret.takeIf { !isWorn })
                        scope.launch { dismissNuvioBottomSheet(sheetState, onDismiss) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                )
            }
        }
    }
}

@Composable
internal fun ProfileSecretFoundSheet(
    secret: ProfileSecretBadge,
    isTablet: Boolean,
    onWearFrame: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    ProfileCelebrationSheet(
        title = stringResource(Res.string.profile_insights_secret_found_title),
        isTablet = isTablet,
        onDismiss = onDismiss,
        moreActions = { close ->
            ProfileQuietButton(
                text = stringResource(Res.string.profile_insights_secret_wear),
                onClick = {
                    onWearFrame()
                    close()
                },
            )
        },
    ) { raysTurn, popping ->
        Column(
            modifier = popping.zIndex(-1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ProfileSecretEmblem(
                secret = secret,
                size = 148.dp,
                modifier = Modifier
                    .padding(vertical = 16.dp)
                    .drawBehind { drawRays(colors = RainbowColors.drop(1).take(4), turn = raysTurn()) },
            )
            Text(
                text = secret.title(),
                style = MaterialTheme.typography.titleLarge,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = secret.story(),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun ProfileSecretBadge.icon(): ImageVector = when (this) {
    ProfileSecretBadge.OneSitting -> Icons.Rounded.Bolt
    ProfileSecretBadge.Sunrise -> Icons.Rounded.WbTwilight
    ProfileSecretBadge.TimeWarp -> Icons.Rounded.History
    ProfileSecretBadge.HappyNewYear -> Icons.Rounded.Celebration
}

@Composable
private fun ProfileSecretBadge.title(): String = stringResource(
    when (this) {
        ProfileSecretBadge.OneSitting -> Res.string.profile_insights_secret_one_sitting_title
        ProfileSecretBadge.Sunrise -> Res.string.profile_insights_secret_sunrise_title
        ProfileSecretBadge.TimeWarp -> Res.string.profile_insights_secret_time_warp_title
        ProfileSecretBadge.HappyNewYear -> Res.string.profile_insights_secret_new_year_title
    },
)

@Composable
private fun ProfileSecretBadge.story(): String = stringResource(
    when (this) {
        ProfileSecretBadge.OneSitting -> Res.string.profile_insights_secret_one_sitting_story
        ProfileSecretBadge.Sunrise -> Res.string.profile_insights_secret_sunrise_story
        ProfileSecretBadge.TimeWarp -> Res.string.profile_insights_secret_time_warp_story
        ProfileSecretBadge.HappyNewYear -> Res.string.profile_insights_secret_new_year_story
    },
)
