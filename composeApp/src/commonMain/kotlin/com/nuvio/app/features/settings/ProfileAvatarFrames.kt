package com.nuvio.app.features.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.nuvio.app.isReducedMotionEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** How far a frame reaches out of the picture, as a part of the picture's size. */
private const val FRAME_REACH = 0.125f
private const val FRAMES_PER_ROW = 3

internal fun ProfileAvatarFrame.color(accent: Color): Color = when (this) {
    is ProfileAvatarFrame.Badge -> kind.color(accent)
    ProfileAvatarFrame.Secret -> SecretColor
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

private const val TWINKLE_MS = 2_600

/**
 * Where the stars of a frame are in their twinkle. Null while they stand still: when the frame is not worn, and
 * for whoever wants less motion.
 */
@Composable
private fun rememberTwinkle(isWorn: Boolean): () -> Float? {
    val moves = remember { !isReducedMotionEnabled() }
    if (!isWorn || !moves) return { null }
    val twinkle = rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(TWINKLE_MS, easing = LinearEasing)),
    )
    return { twinkle.value }
}

/** Draws a laurel around a round picture. It takes no room, the picture stays where it is. */
@Composable
internal fun Modifier.profileAvatarFrame(
    frame: ProfileAvatarFrame?,
    isWorn: Boolean = false,
    isLocked: Boolean = false,
): Modifier {
    if (frame == null) return this
    val tint = frame.color(MaterialTheme.nuvio.colors.accent)
    val surface = MaterialTheme.nuvio.colors.surface
    val isRainbow = frame == ProfileAvatarFrame.Secret
    val twinkle = rememberTwinkle(isWorn = isWorn)
    return drawWithCache {
        val reach = size.minDimension * FRAME_REACH
        val outer = size.minDimension / 2f + reach
        val middle = Offset(size.width / 2f, size.height / 2f)
        val drawLaurel = profileLaurel(middle, outer, tint, surface, isRainbow, isLocked)
        onDrawWithContent {
            if (!isLocked) inset(-reach) { drawBadgeGlow(tint) }
            drawLaurel()
            drawContent()
            if (!isLocked) inset(-reach) { drawSparkles(twinkle()) }
        }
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
    isWorn: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(size)
            .profileAvatarFrame(frame = frame, isWorn = isWorn)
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
    val wearing = stringResource(Res.string.profile_insights_frame_wearing)
    val unlocked = stringResource(Res.string.profile_insights_frame_unlocked)
    val cells = buildList<@Composable (Modifier) -> Unit> {
        add { modifier ->
            ProfileFrameCell(
                look = look,
                frame = null,
                name = stringResource(Res.string.profile_insights_frame_none),
                status = if (wornFrame == null) wearing else "",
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
                    status = if (wornFrame == ProfileAvatarFrame.Secret) wearing else unlocked,
                    isWorn = wornFrame == ProfileAvatarFrame.Secret,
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
                    isWorn = wornFrame == frame,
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
    name: String,
    status: String,
    isWorn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLocked: Boolean = false,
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
        if (!isLocked) {
            ProfileAvatarPicture(look = look, size = pictureSize, frame = frame, isWorn = isWorn)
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
            text = status,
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
