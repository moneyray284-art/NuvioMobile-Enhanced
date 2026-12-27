package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.nuvio
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** How far a frame reaches out of the picture, as a part of the picture's size. */
private const val FRAME_REACH = 0.125f
private const val FRAMES_PER_ROW = 3
private const val SECRET_FRAME_WAVES = 16

internal fun ProfileAvatarFrame.color(accent: Color): Color = when (this) {
    is ProfileAvatarFrame.Badge -> kind.color(accent)
    ProfileAvatarFrame.Secret -> SecretColor
}

private fun ProfileAvatarFrame.waves(): Int = when (this) {
    is ProfileAvatarFrame.Badge -> 11 + kind.levels.size % 5
    ProfileAvatarFrame.Secret -> SECRET_FRAME_WAVES
}

/** The frame a profile wears, for the places that only show its color around a small picture. */
@Composable
internal fun rememberProfileFrame(profileId: Int?): ProfileAvatarFrame? {
    val records by ProfileWatchRecordRepository.records.collectAsStateWithLifecycle()
    LaunchedEffect(profileId) {
        if (profileId != null) ProfileWatchRecordRepository.ensureLoaded(profileId)
    }
    return records[profileId]?.frame
}

/** Draws a ring with a wavy edge around a round picture. It takes no room, the picture stays where it is. */
@Composable
internal fun Modifier.profileAvatarFrame(frame: ProfileAvatarFrame?, isLocked: Boolean = false): Modifier {
    if (frame == null) return this
    val tint = frame.color(MaterialTheme.nuvio.colors.accent)
    val surface = MaterialTheme.nuvio.colors.surface
    val waves = frame.waves()
    return drawWithCache {
        val reach = size.minDimension * FRAME_REACH
        val outer = size.minDimension / 2f + reach
        val middle = Offset(size.width / 2f, size.height / 2f)
        val ring = profileFramePath(middle, outer, waves)
        val inner = profileFramePath(middle, outer * if (isLocked) 0.92f else 0.88f, waves)
        val light = lerp(tint, Color.White, 0.75f)
        val dark = lerp(tint, Color.Black, 0.38f)
        val ringBrush = when {
            isLocked -> SolidColor(lerp(surface, tint, 0.3f))
            frame == ProfileAvatarFrame.Secret -> Brush.sweepGradient(RainbowColors, middle)
            else -> Brush.sweepGradient(listOf(tint, light, tint, dark, tint, light, tint), middle)
        }
        val innerColor = if (isLocked) lerp(surface, tint, 0.13f) else lerp(Color.Black, tint, 0.42f)
        onDrawWithContent {
            if (!isLocked) inset(-reach) { drawBadgeGlow(tint) }
            drawPath(ring, ringBrush)
            drawPath(inner, innerColor)
            drawContent()
            if (!isLocked) inset(-reach) { drawSparkles() }
        }
    }
}

private const val FRAME_WAVE_DEPTH = 0.035f

private fun profileFramePath(center: Offset, radius: Float, waves: Int): Path = Path().apply {
    for (degrees in 0 until 360) {
        val angle = degrees * PI.toFloat() / 180f
        val reach = radius * (1f - FRAME_WAVE_DEPTH + FRAME_WAVE_DEPTH * cos(waves * angle))
        val x = center.x + reach * sin(angle)
        val y = center.y - reach * cos(angle)
        if (degrees == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** What the picture of a profile looks like. */
internal class ProfileAvatarLook(
    val name: String,
    val imageUrl: String?,
    val color: Color,
    val backgroundColor: Color,
)

@Composable
internal fun ProfileAvatarPicture(
    look: ProfileAvatarLook,
    size: Dp,
    frame: ProfileAvatarFrame?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .profileAvatarFrame(frame)
            .clip(CircleShape)
            .background(
                when {
                    !look.imageUrl.isNullOrBlank() -> look.backgroundColor
                    frame == null -> look.color.copy(alpha = 0.18f)
                    // The frame must not shine through.
                    else -> look.color.copy(alpha = 0.18f).compositeOver(MaterialTheme.nuvio.colors.surface)
                },
            )
            .then(
                if (frame == null) {
                    Modifier.border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!look.imageUrl.isNullOrBlank()) {
            NuvioAsyncImage(
                imageUrl = look.imageUrl,
                contentDescription = look.name,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
                contentScale = ContentScale.Crop,
                animateIfPossible = true,
            )
        } else {
            Text(
                text = look.name.take(1).uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                fontSize = (size.value * 0.36f).sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileFramesSheet(
    look: ProfileAvatarLook,
    milestones: List<ProfileMilestone>,
    hasSecretFrame: Boolean,
    wornFrame: ProfileAvatarFrame?,
    isTablet: Boolean,
    onWearFrame: (ProfileAvatarFrame?) -> Unit,
    onLockedClick: (ProfileMilestone) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cells = buildList<@Composable (Modifier) -> Unit> {
        add { modifier ->
            ProfileFrameCell(
                look = look,
                frame = null,
                name = stringResource(Res.string.profile_insights_frame_none),
                isWorn = wornFrame == null,
                onClick = { onWearFrame(null) },
                modifier = modifier,
            )
        }
        if (hasSecretFrame) {
            add { modifier ->
                ProfileFrameCell(
                    look = look,
                    frame = ProfileAvatarFrame.Secret,
                    name = stringResource(Res.string.profile_insights_frame_secret),
                    isWorn = wornFrame == ProfileAvatarFrame.Secret,
                    onClick = { onWearFrame(ProfileAvatarFrame.Secret) },
                    modifier = modifier,
                )
            }
        }
        milestones.sortedByDescending(ProfileMilestone::completed).forEach { milestone ->
            add { modifier ->
                val frame = ProfileAvatarFrame.Badge(milestone.kind)
                ProfileFrameCell(
                    look = look,
                    frame = frame,
                    name = milestone.title(),
                    isWorn = wornFrame == frame,
                    lockedLabel = stringResource(
                        Res.string.profile_insights_frame_progress,
                        milestone.reachedLevels,
                        milestone.kind.levels.size,
                    ).takeIf { !milestone.completed && wornFrame != frame },
                    onClick = { if (milestone.completed) onWearFrame(frame) else onLockedClick(milestone) },
                    modifier = modifier,
                )
            }
        }
    }
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, showCloseButton = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTablet) 24.dp else 18.dp)
                .padding(bottom = 24.dp),
        ) {
            ProfileSheetHeader(
                title = stringResource(Res.string.profile_insights_frame_title),
                subtitle = stringResource(Res.string.profile_insights_frame_subtitle),
                sheetState = sheetState,
                onDismiss = onDismiss,
            )
            Column(
                modifier = Modifier.padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                cells.chunked(FRAMES_PER_ROW).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { cell -> cell(Modifier.weight(1f)) }
                        repeat(FRAMES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileFrameCell(
    look: ProfileAvatarLook,
    frame: ProfileAvatarFrame?,
    name: String,
    isWorn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lockedLabel: String? = null,
) {
    val tokens = MaterialTheme.nuvio
    val shape = RoundedCornerShape(18.dp)
    val tint = frame?.color(tokens.colors.accent) ?: tokens.colors.textPrimary
    val pictureSize = 56.dp
    Column(
        // Not clipped, the glow of a frame reaches out of its cell.
        modifier = modifier
            .background(if (isWorn) tint.copy(alpha = 0.15f) else Color.Transparent, shape)
            .border(1.5.dp, if (isWorn) tint.copy(alpha = 0.75f) else Color.Transparent, shape)
            .selectable(
                selected = isWorn,
                interactionSource = null,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (lockedLabel == null) {
            ProfileAvatarPicture(look = look, size = pictureSize, frame = frame)
        } else {
            Box(
                modifier = Modifier
                    .size(pictureSize)
                    .profileAvatarFrame(frame = frame, isLocked = true)
                    .clip(CircleShape)
                    .background(tokens.colors.borderSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = tokens.colors.textMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = name,
            autoSize = TextAutoSize.StepBased(
                minFontSize = 9.sp,
                maxFontSize = MaterialTheme.typography.labelMedium.fontSize,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            text = when {
                isWorn -> stringResource(Res.string.profile_insights_frame_wearing)
                lockedLabel != null -> lockedLabel
                frame == null -> ""
                else -> stringResource(Res.string.profile_insights_frame_unlocked)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (isWorn) tint else tokens.colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ProfileQuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.nuvio.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
