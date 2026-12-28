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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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

/** What a frame looks like. Its badge gives it the color. */
internal enum class ProfileFrameShape { Wave, Laurel }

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

/** Draws a frame around a round picture. It takes no room, the picture stays where it is. */
@Composable
internal fun Modifier.profileAvatarFrame(
    frame: ProfileAvatarFrame?,
    shape: ProfileFrameShape,
    isWorn: Boolean = false,
    isLocked: Boolean = false,
): Modifier {
    if (frame == null) return this
    val tint = frame.color(MaterialTheme.nuvio.colors.accent)
    val surface = MaterialTheme.nuvio.colors.surface
    val waves = frame.waves()
    val isRainbow = frame == ProfileAvatarFrame.Secret
    val twinkle = rememberTwinkle(isWorn = isWorn)
    return drawWithCache {
        val reach = size.minDimension * FRAME_REACH
        val outer = size.minDimension / 2f + reach
        val middle = Offset(size.width / 2f, size.height / 2f)
        val drawShape = when (shape) {
            ProfileFrameShape.Wave -> profileWave(middle, outer, waves, tint, surface, isRainbow, isLocked)
            ProfileFrameShape.Laurel -> profileLaurel(middle, outer, tint, surface, isRainbow, isLocked)
        }
        onDrawWithContent {
            if (!isLocked) inset(-reach) { drawBadgeGlow(tint) }
            drawShape()
            drawContent()
            if (!isLocked) inset(-reach) { drawSparkles(twinkle()) }
        }
    }
}

private fun profileWave(
    middle: Offset,
    outer: Float,
    waves: Int,
    tint: Color,
    surface: Color,
    isRainbow: Boolean,
    isLocked: Boolean,
): DrawScope.() -> Unit {
    val ring = profileFramePath(middle, outer, waves)
    val inner = profileFramePath(middle, outer * if (isLocked) 0.92f else 0.88f, waves)
    val light = lerp(tint, Color.White, 0.75f)
    val dark = lerp(tint, Color.Black, 0.38f)
    val ringBrush = when {
        isLocked -> SolidColor(lerp(surface, tint, 0.3f))
        isRainbow -> Brush.sweepGradient(RainbowColors, middle)
        else -> Brush.sweepGradient(listOf(tint, light, tint, dark, tint, light, tint), middle)
    }
    val innerColor = if (isLocked) lerp(surface, tint, 0.13f) else lerp(Color.Black, tint, 0.42f)
    return {
        drawPath(ring, ringBrush)
        drawPath(inner, innerColor)
    }
}

private const val LAUREL_LEAVES = 9
private const val LAUREL_LEAF_STEP = 16.5f
private const val LAUREL_LEAF_TURN = 36f

private class ProfileLaurelLeaf(val path: Path, val color: Color, val veinFrom: Offset, val veinTo: Offset)

/** Two branches that grow from the bottom around a thin ring. Its measures are parts of a hundredth of its width. */
private fun profileLaurel(
    middle: Offset,
    outer: Float,
    tint: Color,
    surface: Color,
    isRainbow: Boolean,
    isLocked: Boolean,
): DrawScope.() -> Unit {
    val unit = outer / 50f
    val hues = RainbowColors.dropLast(1)
    val leaves = listOf(1f, -1f).flatMap { side ->
        (0 until LAUREL_LEAVES).map { index ->
            val isDark = index % 2 == 1
            val hue = if (isRainbow) hues[(index + if (side < 0f) 3 else 0) % hues.size] else tint
            val degrees = 180f - 13f - index * LAUREL_LEAF_STEP
            val angle = degrees.toRadians()
            val turn = (degrees - 90f + LAUREL_LEAF_TURN).toRadians()
            val scale = (1.08f - index * 0.05f) * unit
            // A point of a leaf that points up, turned to where the leaf is.
            fun at(x: Float, y: Float) = Offset(
                x = middle.x + side * (46.4f * unit * sin(angle) + scale * (x * cos(turn) - y * sin(turn))),
                y = middle.y - 46.4f * unit * cos(angle) + scale * (x * sin(turn) + y * cos(turn)),
            )
            val tip = at(0f, -9.5f)
            val base = at(0f, 6.5f)
            val right = at(6.6f, -2.5f)
            val left = at(-6.6f, -2.5f)
            ProfileLaurelLeaf(
                path = Path().apply {
                    moveTo(tip.x, tip.y)
                    quadraticTo(right.x, right.y, base.x, base.y)
                    quadraticTo(left.x, left.y, tip.x, tip.y)
                    close()
                },
                color = when {
                    isLocked -> lerp(surface, tint, if (isDark) 0.36f else 0.28f)
                    isDark -> lerp(hue, Color.Black, 0.28f)
                    else -> lerp(hue, Color.White, 0.12f)
                },
                veinFrom = at(0f, -7.5f),
                veinTo = at(0f, 4.5f),
            )
        }
    }
    val ringBrush = when {
        isLocked -> SolidColor(lerp(surface, tint, 0.3f))
        isRainbow -> Brush.sweepGradient(RainbowColors, middle)
        else -> SolidColor(lerp(tint, Color.Black, 0.3f))
    }
    val knotColor = if (isLocked) lerp(surface, tint, 0.44f) else lerp(tint, Color.White, 0.65f)
    return {
        leaves.forEach { leaf ->
            drawPath(leaf.path, leaf.color)
            if (!isLocked) {
                drawLine(
                    color = Color.White.copy(alpha = 0.4f),
                    start = leaf.veinFrom,
                    end = leaf.veinTo,
                    strokeWidth = 0.8f * unit,
                    cap = StrokeCap.Round,
                )
            }
        }
        drawCircle(ringBrush, radius = 41.4f * unit, center = middle, style = Stroke(2.8f * unit))
        drawCircle(knotColor, radius = 3.6f * unit, center = Offset(middle.x, middle.y + 44.5f * unit))
    }
}

private fun Float.toRadians(): Float = this * PI.toFloat() / 180f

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
    shape: ProfileFrameShape,
    modifier: Modifier = Modifier,
    isWorn: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .profileAvatarFrame(frame = frame, shape = shape, isWorn = isWorn)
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
    shape: ProfileFrameShape,
    isTablet: Boolean,
    onWearFrame: (ProfileAvatarFrame?) -> Unit,
    onShapeChange: (ProfileFrameShape) -> Unit,
    onLockedClick: (ProfileMilestone) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val wearing = stringResource(Res.string.profile_insights_frame_wearing)
    val unlocked = stringResource(Res.string.profile_insights_frame_unlocked)
    // The shapes are shown in the color that is worn, or in one that could be.
    val shownFrame = wornFrame
        ?: ProfileAvatarFrame.Secret.takeIf { hasSecretFrame && milestones.none(ProfileMilestone::completed) }
        ?: milestones.maxByOrNull(ProfileMilestone::completed)?.let { ProfileAvatarFrame.Badge(it.kind) }
    val cells = buildList<@Composable (Modifier) -> Unit> {
        add { modifier ->
            ProfileFrameCell(
                look = look,
                frame = null,
                shape = shape,
                name = stringResource(Res.string.profile_insights_frame_none),
                status = if (wornFrame == null) wearing else "",
                isSelected = wornFrame == null,
                onClick = { onWearFrame(null) },
                modifier = modifier,
            )
        }
        if (hasSecretFrame) {
            add { modifier ->
                ProfileFrameCell(
                    look = look,
                    frame = ProfileAvatarFrame.Secret,
                    shape = shape,
                    name = stringResource(Res.string.profile_insights_frame_secret),
                    status = if (wornFrame == ProfileAvatarFrame.Secret) wearing else unlocked,
                    isSelected = wornFrame == ProfileAvatarFrame.Secret,
                    onClick = { onWearFrame(ProfileAvatarFrame.Secret) },
                    modifier = modifier,
                )
            }
        }
        milestones.sortedByDescending(ProfileMilestone::completed).forEach { milestone ->
            add { modifier ->
                val frame = ProfileAvatarFrame.Badge(milestone.kind)
                val isLocked = !milestone.completed && wornFrame != frame
                ProfileFrameCell(
                    look = look,
                    frame = frame,
                    shape = shape,
                    name = milestone.title(),
                    status = when {
                        wornFrame == frame -> wearing
                        isLocked -> stringResource(
                            Res.string.profile_insights_frame_progress,
                            milestone.reachedLevels,
                            milestone.kind.levels.size,
                        )
                        else -> unlocked
                    },
                    isSelected = wornFrame == frame,
                    isLocked = isLocked,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProfileFrameShape.entries.forEach { choice ->
                    ProfileFrameCell(
                        look = look,
                        frame = shownFrame,
                        shape = choice,
                        name = stringResource(
                            when (choice) {
                                ProfileFrameShape.Wave -> Res.string.profile_insights_frame_wave
                                ProfileFrameShape.Laurel -> Res.string.profile_insights_frame_laurel
                            },
                        ),
                        isSelected = choice == shape,
                        isWorn = choice == shape && wornFrame != null,
                        onClick = { onShapeChange(choice) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(
                thickness = MaterialTheme.nuvio.borders.hairline,
                color = MaterialTheme.nuvio.colors.borderDefault,
            )
            Column(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .selectableGroup(),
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
    shape: ProfileFrameShape,
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isWorn: Boolean = isSelected,
    status: String? = null,
    isLocked: Boolean = false,
) {
    val tokens = MaterialTheme.nuvio
    val cellShape = RoundedCornerShape(18.dp)
    val tint = frame?.color(tokens.colors.accent) ?: tokens.colors.textPrimary
    val pictureSize = 56.dp
    Column(
        // Not clipped, the glow of a frame reaches out of its cell.
        modifier = modifier
            .background(if (isSelected) tint.copy(alpha = 0.15f) else Color.Transparent, cellShape)
            .border(1.5.dp, if (isSelected) tint.copy(alpha = 0.75f) else Color.Transparent, cellShape)
            .selectable(
                selected = isSelected,
                interactionSource = null,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!isLocked) {
            ProfileAvatarPicture(look = look, size = pictureSize, frame = frame, shape = shape, isWorn = isWorn)
        } else {
            Box(
                modifier = Modifier
                    .size(pictureSize)
                    .profileAvatarFrame(frame = frame, shape = shape, isLocked = true)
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
        if (status != null) {
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) tint else tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
