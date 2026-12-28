package com.nuvio.app.features.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nuvio.app.core.ui.NuvioModalBottomSheet
import com.nuvio.app.core.ui.NuvioPrimaryButton
import com.nuvio.app.core.ui.background.appGlassBackdrop
import com.nuvio.app.core.ui.dismissNuvioBottomSheet
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.isReducedMotionEnabled
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val StreakColor = Color(0xFFFFB74D)
private val StreakPillColor = Color(0xFF3A2210)

@Composable
internal fun ProfileStreakPill(
    streakDays: Int,
    modifier: Modifier = Modifier,
) {
    if (streakDays <= 0) return
    val description = stringResource(Res.string.profile_insights_streak_days, streakDays)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(StreakPillColor)
            .border(1.dp, StreakColor.copy(alpha = 0.7f), CircleShape)
            .padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.LocalFireDepartment,
            contentDescription = null,
            tint = StreakColor,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = streakDays.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun ProfileMilestonesRow(
    milestones: List<ProfileMilestone>,
    onMilestoneClick: (ProfileMilestone) -> Unit,
    foundSecrets: Set<ProfileSecretBadge> = emptySet(),
    wornFrame: ProfileAvatarFrame? = null,
    onSecretClick: (ProfileSecretBadge?) -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        foundSecrets.forEach { secret ->
            ProfileSecretBadgeCard(
                secret = secret,
                isWorn = wornFrame == ProfileAvatarFrame.Secret,
                onClick = { onSecretClick(secret) },
            )
        }
        milestones.forEach { milestone ->
            ProfileMilestoneCard(
                milestone = milestone,
                isWorn = wornFrame == ProfileAvatarFrame.Badge(milestone.kind),
                onClick = { onMilestoneClick(milestone) },
            )
        }
        repeat(ProfileSecretBadge.entries.size - foundSecrets.size) {
            ProfileSecretBadgeCard(secret = null, isWorn = false, onClick = { onSecretClick(null) })
        }
    }
}

@Composable
private fun ProfileMilestoneCard(
    milestone: ProfileMilestone,
    isWorn: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val tint = milestone.tint(tokens.colors.accent)
    ProfileBadgeCard(
        emblem = { size -> ProfileBadgeEmblem(milestone = milestone, size = size, isWorn = isWorn) },
        title = milestone.title(),
        label = milestone.levelLabel(),
        tint = tint.takeIf { milestone.unlocked },
        border = when {
            milestone.completed -> BorderStroke(
                width = 1.5.dp,
                brush = Brush.linearGradient(listOf(lerp(tint, Color.White, 0.6f), tint, lerp(tint, Color.White, 0.6f))),
            )
            milestone.unlocked -> BorderStroke(1.dp, tint.copy(alpha = 0.4f))
            else -> BorderStroke(1.dp, tokens.colors.borderSubtle)
        },
        onClick = onClick,
    ) {
        ProfileMilestoneProgress(milestone = milestone, tint = tint)
    }
}

/** A badge in the row, colored in [tint] once it is earned. */
@Composable
internal fun ProfileBadgeCard(
    emblem: @Composable (size: Dp) -> Unit,
    title: String,
    label: String,
    tint: Color?,
    border: BorderStroke,
    onClick: () -> Unit,
    footer: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = Modifier
            .width(122.dp)
            .fillMaxHeight()
            .appGlassBackdrop(shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        color = tokens.colors.surface,
        shape = shape,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (tint != null) {
                        Modifier.background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.18f), tint.copy(alpha = 0f))))
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 9.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            emblem(68.dp)
            Text(
                text = title,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 10.sp,
                    maxFontSize = MaterialTheme.typography.labelLarge.fontSize,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = tokens.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
            Text(
                text = label,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 8.sp,
                    maxFontSize = MaterialTheme.typography.labelSmall.fontSize,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = tint ?: tokens.colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp, bottom = 9.dp),
            )
            footer()
        }
    }
}

@Composable
private fun ProfileMilestoneProgress(
    milestone: ProfileMilestone,
    tint: Color,
    modifier: Modifier = Modifier,
    countText: StringResource = Res.string.profile_insights_milestone_progress,
) {
    val tokens = MaterialTheme.nuvio
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(tokens.colors.borderStrong),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(milestone.progress)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(lerp(tint, Color.Black, 0.35f), tint))),
            )
        }
        Text(
            text = if (milestone.completed) {
                maxOf(milestone.current, milestone.earned, milestone.target).toString()
            } else {
                stringResource(countText, milestone.current, milestone.target)
            },
            style = MaterialTheme.typography.labelSmall,
            color = tokens.colors.textMuted,
            maxLines = 1,
        )
    }
}

/**
 * The badge as a medal in a ring with one piece for every level. The piece being worked on fills up as it
 * goes, and every level gives the medal one more petal and another metal. The stars of a finished one
 * twinkle while its frame [isWorn].
 */
@Composable
internal fun ProfileBadgeEmblem(
    milestone: ProfileMilestone,
    size: Dp,
    modifier: Modifier = Modifier,
    isWorn: Boolean = false,
) {
    val tokens = MaterialTheme.nuvio
    val tint = milestone.tint(tokens.colors.accent)
    val emptyRing = tokens.colors.borderStrong
    val lockedFace = lerp(tokens.colors.surface, tint, 0.14f)
    val icon = milestone.kind.icon()
    val iconModifier = Modifier.size(size * 0.32f)
    val twinkle = rememberTwinkle(isWorn = isWorn)
    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val medal = profileMedalPath(center, this.size.minDimension * 0.37f, milestone.reachedLevels)
                val face = profileMedalPath(center, this.size.minDimension * 0.295f, milestone.reachedLevels)
                onDrawBehind {
                    if (milestone.unlocked) drawBadgeGlow(tint)
                    drawLevelRing(milestone = milestone, tint = tint, empty = emptyRing)
                    if (milestone.unlocked) {
                        drawMedal(medal = medal, face = face, tint = tint, isDiamond = milestone.completed)
                    } else {
                        drawPath(medal, lockedFace)
                        drawPath(medal, tint.copy(alpha = 0.25f), style = Stroke(1.dp.toPx()))
                    }
                    if (milestone.completed) drawSparkles(twinkle())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (milestone.unlocked) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.Black.copy(alpha = 0.35f),
                modifier = iconModifier.offset(y = size * 0.015f),
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (milestone.unlocked) Color.White else lerp(tokens.colors.textMuted, tint, 0.3f),
            modifier = iconModifier,
        )
    }
}

/** The medal of one level, gray until it is reached. */
@Composable
private fun ProfileLevelMedal(kind: ProfileMilestoneKind, index: Int, isReached: Boolean) {
    val tokens = MaterialTheme.nuvio
    val tint = kind.levelColor(index, tokens.colors.accent)
    val emptyRim = tokens.colors.borderStrong
    val emptyFace = tokens.colors.surface
    Box(
        modifier = Modifier
            .size(36.dp)
            .drawWithCache {
                val center = Offset(size.width / 2f, size.height / 2f)
                val medal = profileMedalPath(center, size.minDimension * 0.48f, index + 1)
                val face = profileMedalPath(center, size.minDimension * 0.36f, index + 1)
                onDrawBehind {
                    if (isReached) {
                        drawMedal(medal = medal, face = face, tint = tint, isDiamond = index == kind.levels.lastIndex)
                    } else {
                        drawPath(medal, emptyRim)
                        drawPath(face, emptyFace)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = kind.icon(),
            contentDescription = null,
            tint = if (isReached) Color.White else tokens.colors.textMuted,
            modifier = Modifier.size(14.dp),
        )
    }
}

private const val MEDAL_BASE_PETALS = 5
private const val MEDAL_PETAL_DEPTH = 0.045f

internal fun profileMedalPath(center: Offset, radius: Float, reachedLevels: Int): Path = Path().apply {
    if (reachedLevels <= 0) {
        addOval(Rect(center, radius))
        return@apply
    }
    val petals = MEDAL_BASE_PETALS + reachedLevels
    for (degrees in 0 until 360 step 2) {
        val angle = degrees * PI.toFloat() / 180f
        val reach = radius * (1f - MEDAL_PETAL_DEPTH + MEDAL_PETAL_DEPTH * cos(petals * angle))
        val x = center.x + reach * sin(angle)
        val y = center.y - reach * cos(angle)
        if (degrees == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

internal fun DrawScope.drawBadgeGlow(tint: Color) {
    val radius = size.minDimension * 0.72f
    // Color.Transparent is a see-through black, fading to it leaves a dark edge.
    drawCircle(
        brush = Brush.radialGradient(listOf(tint.copy(alpha = 0.45f), tint.copy(alpha = 0f)), radius = radius),
        radius = radius,
    )
}

private fun DrawScope.drawMedal(medal: Path, face: Path, tint: Color, isDiamond: Boolean) {
    val start = Offset(size.width * 0.2f, size.height * 0.12f)
    val end = Offset(size.width * 0.8f, size.height * 0.88f)
    val rim = if (isDiamond) {
        listOf(lerp(tint, Color.White, 0.88f), lerp(tint, Color.White, 0.55f), lerp(tint, Color.White, 0.15f))
    } else {
        listOf(lerp(tint, Color.White, 0.55f), tint, lerp(tint, Color.Black, 0.55f))
    }
    drawPath(medal, Brush.linearGradient(rim, start, end))
    // Lit from the other side, which sinks the face into the rim.
    drawPath(
        path = face,
        brush = Brush.linearGradient(listOf(lerp(tint, Color.Black, 0.5f), lerp(tint, Color.Black, 0.12f)), start, end),
    )
    drawPath(face, Color.White.copy(alpha = 0.22f), style = Stroke(size.minDimension * 0.008f))
    clipPath(medal) {
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.04f)),
                startY = size.height * 0.1f,
                endY = size.height * 0.48f,
            ),
            topLeft = Offset(size.width * 0.02f, -size.height * 0.12f),
            size = Size(size.width * 0.96f, size.height * 0.6f),
        )
    }
}

private const val TWINKLE_MS = 2_600

/**
 * Where the stars of [drawSparkles] are in their twinkle, from 0 to 1. Only those of the frame that is worn
 * move, and for whoever wants less motion none of them do. Null while they stand still.
 */
@Composable
internal fun rememberTwinkle(isWorn: Boolean): () -> Float? {
    val moves = remember { !isReducedMotionEnabled() }
    if (!isWorn || !moves) return { null }
    val twinkle = rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(TWINKLE_MS, easing = LinearEasing)),
    )
    return { twinkle.value }
}

/** A badge with nothing left to earn glints. */
internal fun DrawScope.drawSparkles(twinkle: Float?) {
    listOf(
        Triple(0.86f, 0.15f, 0.1f),
        Triple(0.1f, 0.3f, 0.06f),
        Triple(0.88f, 0.8f, 0.055f),
    ).forEachIndexed { index, (x, y, reach) ->
        // One after the other, and never all of them small at once.
        val faded = if (twinkle == null) 0f else (1f - cos(2f * PI.toFloat() * (twinkle - index * 0.3f))) / 2f
        val at = Offset(size.width * x, size.height * y)
        val long = size.minDimension * reach * (1f - 0.55f * faded)
        val short = long * 0.2f
        val star = Path().apply {
            moveTo(at.x, at.y - long)
            lineTo(at.x + short, at.y - short)
            lineTo(at.x + long, at.y)
            lineTo(at.x + short, at.y + short)
            lineTo(at.x, at.y + long)
            lineTo(at.x - short, at.y + short)
            lineTo(at.x - long, at.y)
            lineTo(at.x - short, at.y - short)
            close()
        }
        drawPath(star, Color.White.copy(alpha = 1f - 0.5f * faded))
    }
}

private fun DrawScope.drawLevelRing(milestone: ProfileMilestone, tint: Color, empty: Color) {
    val stroke = Stroke(width = size.minDimension * 0.055f, cap = StrokeCap.Round)
    val inset = stroke.width / 2f
    val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
    val levels = milestone.kind.levels.size
    val step = 360f / levels
    val gap = 14f
    val shine = lerp(tint, Color.White, 0.65f)
    val earned = if (milestone.completed) {
        Brush.sweepGradient(listOf(tint, shine, tint, shine, tint))
    } else {
        SolidColor(tint)
    }
    fun arc(level: Int, part: Float, brush: Brush) = drawArc(
        brush = brush,
        startAngle = -90f + level * step + gap / 2f,
        sweepAngle = (step - gap) * part,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = stroke,
    )
    repeat(levels) { level ->
        val reached = level < milestone.reachedLevels
        arc(level, 1f, if (reached) earned else SolidColor(empty))
        if (level == milestone.reachedLevels && milestone.current > 0) {
            arc(level, milestone.progress, SolidColor(tint.copy(alpha = 0.6f)))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileMilestoneSheet(
    milestone: ProfileMilestone,
    isTablet: Boolean,
    wornFrame: ProfileAvatarFrame?,
    onWearFrame: (ProfileAvatarFrame?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val tint = milestone.tint(tokens.colors.accent)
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
                title = milestone.title(),
                subtitle = milestone.levelLabel(),
                sheetState = sheetState,
                onDismiss = onDismiss,
            )
            ProfileBadgeEmblem(
                milestone = milestone,
                size = 140.dp,
                modifier = Modifier.padding(vertical = 20.dp),
                isWorn = wornFrame == ProfileAvatarFrame.Badge(milestone.kind),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                milestone.kind.levels.forEachIndexed { index, level ->
                    ProfileMilestoneLevelRow(
                        milestone = milestone,
                        index = index,
                        requirement = milestone.kind.requirement(level),
                        tint = tint,
                    )
                }
            }
            Text(
                text = listOfNotNull(
                    milestone.kind.playedOnlyNote()?.let { note -> stringResource(note) },
                    stringResource(Res.string.profile_insights_milestone_keep),
                ).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp),
            )
            if (milestone.completed) {
                val frame = ProfileAvatarFrame.Badge(milestone.kind)
                NuvioPrimaryButton(
                    text = stringResource(
                        if (wornFrame == frame) {
                            Res.string.profile_insights_frame_take_off
                        } else {
                            Res.string.profile_insights_frame_wear
                        },
                    ),
                    onClick = {
                        onWearFrame(frame.takeIf { wornFrame != frame })
                        scope.launch { dismissNuvioBottomSheet(sheetState, onDismiss) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun ProfileMilestoneLevelRow(
    milestone: ProfileMilestone,
    index: Int,
    requirement: String,
    tint: Color,
) {
    val tokens = MaterialTheme.nuvio
    val isReached = index < milestone.reachedLevels
    val isNext = index == milestone.reachedLevels
    val levelTint = milestone.kind.levelColor(index, tokens.colors.accent)
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isReached) levelTint.copy(alpha = 0.14f) else tokens.colors.borderSubtle)
            .border(1.dp, if (isNext) tint.copy(alpha = 0.55f) else Color.Transparent, shape)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileLevelMedal(kind = milestone.kind, index = index, isReached = isReached)
            Text(
                text = requirement,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isReached || isNext) tokens.colors.textPrimary else tokens.colors.textMuted,
                fontWeight = if (isNext) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            if (isReached) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = levelTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (isNext) {
            ProfileMilestoneProgress(
                milestone = milestone,
                tint = tint,
                modifier = Modifier.padding(top = 12.dp),
                countText = if (milestone.kind == ProfileMilestoneKind.WeekendBinge) {
                    Res.string.profile_insights_milestone_progress_weekend
                } else {
                    Res.string.profile_insights_milestone_progress
                },
            )
        }
    }
}

/** Shown once for the levels reached since the page was last open. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileNewLevelsSheet(
    milestones: List<ProfileMilestone>,
    isTablet: Boolean,
    onDismiss: () -> Unit,
) {
    ProfileCelebrationSheet(
        title = if (milestones.size == 1) {
            stringResource(Res.string.profile_insights_new_level_title)
        } else {
            stringResource(Res.string.profile_insights_new_levels_title, milestones.size)
        },
        isTablet = isTablet,
        onDismiss = onDismiss,
    ) { raysTurn, popping ->
        FlowRow(
            modifier = Modifier.zIndex(-1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            milestones.forEach { milestone ->
                ProfileNewLevel(
                    milestone = milestone,
                    isAlone = milestones.size == 1,
                    raysTurn = raysTurn,
                    modifier = popping,
                )
            }
        }
    }
}

/** Confetti and something to be proud of. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileCelebrationSheet(
    title: String,
    isTablet: Boolean,
    onDismiss: () -> Unit,
    moreActions: @Composable (close: () -> Unit) -> Unit = {},
    content: @Composable (raysTurn: () -> Float, popping: Modifier) -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val animate = remember { !isReducedMotionEnabled() }
    val pop = remember { Animatable(if (animate) 0.4f else 1f) }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (animate) turn.animateTo(1f, tween(durationMillis = 6_000, easing = LinearOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    val close: () -> Unit = { scope.launch { dismissNuvioBottomSheet(sheetState, onDismiss) } }
    NuvioModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, showCloseButton = false) {
        // There is nothing to do here but look, so a tap anywhere is enough to go on.
        Box(modifier = Modifier.pointerInput(Unit) { detectTapGestures { close() } }) {
            // Behind the badges and their names, so it never covers them.
            if (animate) {
                ProfileConfetti(
                    colors = ProfileMilestoneKind.entries.map { kind -> kind.color(tokens.colors.accent) },
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 24.dp else 18.dp)
                    .padding(top = 8.dp, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                content(
                    { turn.value },
                    Modifier.graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    },
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NuvioPrimaryButton(
                        text = stringResource(Res.string.profile_insights_new_level_done),
                        onClick = close,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    moreActions(close)
                }
            }
        }
    }
}

@Composable
private fun ProfileNewLevel(
    milestone: ProfileMilestone,
    isAlone: Boolean,
    raysTurn: () -> Float,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio
    val tint = milestone.tint(tokens.colors.accent)
    Column(
        modifier = modifier.width(if (isAlone) 260.dp else 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileBadgeEmblem(
            milestone = milestone,
            size = if (isAlone) 148.dp else 76.dp,
            modifier = if (isAlone) {
                Modifier
                    .padding(vertical = 16.dp)
                    .drawBehind { drawRays(colors = listOf(tint), turn = raysTurn()) }
            } else {
                Modifier
            },
        )
        Text(
            text = milestone.title(),
            style = if (isAlone) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelSmall,
            color = tokens.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            text = milestone.levelLabel(),
            style = if (isAlone) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isAlone) {
            Text(
                text = milestone.kind.requirement(milestone.kind.levels[(milestone.reachedLevels - 1).coerceAtLeast(0)]),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private const val BADGE_RAYS = 12

/** Rays of light around a badge, taking turns with the [colors]. */
internal fun DrawScope.drawRays(colors: List<Color>, turn: Float) {
    val reach = size.minDimension * 0.95f
    val half = PI.toFloat() / BADGE_RAYS / 2f
    rotate(degrees = turn * 90f) {
        colors.forEachIndexed { index, color ->
            val rays = Path().apply {
                for (ray in index until BADGE_RAYS step colors.size) {
                    val angle = ray * 2f * PI.toFloat() / BADGE_RAYS
                    moveTo(center.x, center.y)
                    lineTo(center.x + reach * sin(angle - half), center.y - reach * cos(angle - half))
                    lineTo(center.x + reach * sin(angle + half), center.y - reach * cos(angle + half))
                    close()
                }
            }
            drawPath(
                path = rays,
                brush = Brush.radialGradient(
                    0.45f to color.copy(alpha = 0.4f),
                    1f to color.copy(alpha = 0f),
                    center = center,
                    radius = reach,
                ),
            )
        }
    }
}

private class ConfettiPiece(
    val x: Float,
    val delay: Float,
    val speed: Float,
    val drift: Float,
    val spin: Float,
    val widthDp: Float,
    val color: Color,
)

private const val CONFETTI_PIECES = 70

@Composable
private fun ProfileConfetti(colors: List<Color>, modifier: Modifier = Modifier) {
    val pieces = remember {
        List(CONFETTI_PIECES) { index ->
            ConfettiPiece(
                x = Random.nextFloat(),
                delay = Random.nextFloat() * 0.3f,
                speed = 0.9f + Random.nextFloat() * 0.6f,
                drift = (Random.nextFloat() - 0.5f) * 0.25f,
                spin = (Random.nextFloat() - 0.5f) * 1_440f,
                widthDp = 5f + Random.nextFloat() * 4f,
                color = colors[index % colors.size],
            )
        }
    }
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(durationMillis = 2_600, easing = LinearEasing)) }
    Canvas(modifier = modifier) {
        if (time.value >= 1f) return@Canvas
        pieces.forEach { piece ->
            val t = ((time.value - piece.delay) / (1f - piece.delay)).coerceAtLeast(0f) * piece.speed
            if (t <= 0f) return@forEach
            val width = piece.widthDp * density
            val center = Offset(
                x = (piece.x + piece.drift * t) * size.width,
                y = (t * t * 0.6f + t * 0.5f) * size.height - width,
            )
            rotate(degrees = piece.spin * t, pivot = center) {
                drawRect(
                    color = piece.color.copy(alpha = (1.6f - 1.6f * time.value).coerceIn(0f, 1f)),
                    topLeft = Offset(center.x - width / 2f, center.y - width / 4f),
                    size = Size(width, width / 2f),
                )
            }
        }
    }
}

internal fun ProfileMilestoneKind.icon(): ImageVector = when (this) {
    ProfileMilestoneKind.Streak -> Icons.Rounded.LocalFireDepartment
    ProfileMilestoneKind.Marathoner -> Icons.Rounded.Tv
    ProfileMilestoneKind.FilmBuff -> Icons.Rounded.Movie
    ProfileMilestoneKind.NightOwl -> Icons.Rounded.Bedtime
    ProfileMilestoneKind.Completionist -> Icons.Rounded.Verified
    ProfileMilestoneKind.Collector -> Icons.Rounded.CollectionsBookmark
    ProfileMilestoneKind.GenreExpert -> Icons.Rounded.TheaterComedy
    ProfileMilestoneKind.Explorer -> Icons.Rounded.Explore
    ProfileMilestoneKind.TimeTraveler -> Icons.Rounded.HourglassBottom
    ProfileMilestoneKind.WeekendBinge -> Icons.Rounded.Weekend
    ProfileMilestoneKind.WatchTime -> Icons.Rounded.Schedule
}

/** From bronze to sapphire, then ruby right before the last level: a diamond around the color of the badge. */
private val LevelColors = listOf(
    Color(0xFFD28B58),
    Color(0xFFC3CCD9),
    Color(0xFFFFC53D),
    Color(0xFF2FCF8B),
    Color(0xFF4C93FF),
)

private val RubyColor = Color(0xFFFF4545)

internal fun ProfileMilestoneKind.levelColor(index: Int, accent: Color): Color = when {
    index >= levels.lastIndex -> color(accent)
    index == levels.lastIndex - 1 -> RubyColor
    else -> LevelColors[index.coerceIn(LevelColors.indices)]
}

/** The color of the level it is on, for the ring and the progress too. */
internal fun ProfileMilestone.tint(accent: Color): Color = kind.levelColor(reachedLevels - 1, accent)

internal fun ProfileMilestoneKind.color(accent: Color): Color = when (this) {
    ProfileMilestoneKind.Streak -> StreakColor
    ProfileMilestoneKind.Marathoner -> Color(0xFF38BDF8)
    ProfileMilestoneKind.FilmBuff -> Color(0xFFF472B6)
    ProfileMilestoneKind.NightOwl -> Color(0xFFA78BFA)
    ProfileMilestoneKind.Completionist -> Color(0xFF34D399)
    ProfileMilestoneKind.Collector -> accent
    ProfileMilestoneKind.GenreExpert -> Color(0xFFFB7185)
    ProfileMilestoneKind.Explorer -> Color(0xFF2DD4BF)
    ProfileMilestoneKind.TimeTraveler -> Color(0xFFD9A066)
    ProfileMilestoneKind.WeekendBinge -> Color(0xFFFACC15)
    ProfileMilestoneKind.WatchTime -> Color(0xFF818CF8)
}

@Composable
internal fun ProfileMilestone.title(): String = when (kind) {
    ProfileMilestoneKind.Streak -> stringResource(Res.string.profile_insights_milestone_streak_title)
    ProfileMilestoneKind.Marathoner -> stringResource(Res.string.profile_insights_milestone_marathoner_title)
    ProfileMilestoneKind.FilmBuff -> stringResource(Res.string.profile_insights_milestone_filmbuff_title)
    ProfileMilestoneKind.NightOwl -> stringResource(Res.string.profile_insights_milestone_nightowl_title)
    ProfileMilestoneKind.Completionist -> stringResource(Res.string.profile_insights_milestone_completionist_title)
    ProfileMilestoneKind.Collector -> stringResource(Res.string.profile_insights_milestone_collector_title)
    ProfileMilestoneKind.GenreExpert -> genre
        ?.let { name -> stringResource(Res.string.profile_insights_milestone_genre_title_named, name) }
        ?: stringResource(Res.string.profile_insights_milestone_genre_title)
    ProfileMilestoneKind.Explorer -> stringResource(Res.string.profile_insights_milestone_explorer_title)
    ProfileMilestoneKind.TimeTraveler -> stringResource(Res.string.profile_insights_milestone_timetraveler_title)
    ProfileMilestoneKind.WeekendBinge -> stringResource(Res.string.profile_insights_milestone_weekend_title)
    ProfileMilestoneKind.WatchTime -> stringResource(Res.string.profile_insights_milestone_watchtime_title)
}

@Composable
private fun ProfileMilestone.levelLabel(): String = when {
    completed -> stringResource(Res.string.profile_insights_milestone_all_levels)
    unlocked -> stringResource(Res.string.profile_insights_milestone_level, reachedLevels, kind.levels.size)
    else -> stringResource(Res.string.profile_insights_milestone_locked)
}

/** For the badges that go by what was really played. */
private fun ProfileMilestoneKind.playedOnlyNote(): StringResource? = when (this) {
    ProfileMilestoneKind.Streak, ProfileMilestoneKind.NightOwl -> Res.string.profile_insights_milestone_played_day
    ProfileMilestoneKind.WeekendBinge -> Res.string.profile_insights_milestone_played_episode
    else -> null
}

@Composable
internal fun ProfileMilestoneKind.requirement(level: Int): String = stringResource(
    when (this) {
        ProfileMilestoneKind.Streak -> Res.string.profile_insights_milestone_streak_req
        ProfileMilestoneKind.Marathoner -> Res.string.profile_insights_milestone_marathoner_req
        ProfileMilestoneKind.FilmBuff -> Res.string.profile_insights_milestone_filmbuff_req
        ProfileMilestoneKind.NightOwl -> Res.string.profile_insights_milestone_nightowl_req
        ProfileMilestoneKind.Completionist -> Res.string.profile_insights_milestone_completionist_req
        ProfileMilestoneKind.Collector -> Res.string.profile_insights_milestone_collector_req
        ProfileMilestoneKind.GenreExpert -> Res.string.profile_insights_milestone_genre_req
        ProfileMilestoneKind.Explorer -> Res.string.profile_insights_milestone_explorer_req
        ProfileMilestoneKind.TimeTraveler -> Res.string.profile_insights_milestone_timetraveler_req
        ProfileMilestoneKind.WeekendBinge -> Res.string.profile_insights_milestone_weekend_req
        ProfileMilestoneKind.WatchTime -> Res.string.profile_insights_milestone_watchtime_req
    },
    level,
)
