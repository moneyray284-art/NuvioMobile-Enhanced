package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.shimmer
import com.nuvio.app.features.streams.ProviderFilterRow
import com.nuvio.app.features.streams.displayName
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.rememberRefreshRotation
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.collections_tab_all
import nuvio.composeapp.generated.resources.streams_refresh
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.ui.glass.ambientLiquidGlass

@Composable
internal fun PlayerSidePanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    width: Dp = 520.dp,
    modal: Boolean = true,
    floating: Boolean = false,
    cinemaDenseSurface: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val backgroundInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    val slideDirection = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1

    PlatformBackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(160)),
        modifier = modifier,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (modal && !floating) {
                        Modifier
                            .background(Color.Black.copy(alpha = 0.34f))
                            .clickable(
                                interactionSource = backgroundInteraction,
                                indication = null,
                                onClick = onDismiss,
                            )
                    } else if (floating) {
                        Modifier.clickable(
                            interactionSource = backgroundInteraction,
                            indication = null,
                            onClick = onDismiss,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            val safePadding = WindowInsets.safeContent.asPaddingValues()
            val safeTop = safePadding.calculateTopPadding()
            val safeBottom = safePadding.calculateBottomPadding()
            val safeLeft = safePadding.calculateLeftPadding(LocalLayoutDirection.current)
            val safeRight = safePadding.calculateRightPadding(LocalLayoutDirection.current)
            val popoverMaxWidth = minOf(380.dp, (maxWidth - safeLeft - safeRight - 32.dp).coerceAtLeast(0.dp))
            val popoverMaxHeight = (maxHeight - safeTop - safeBottom - 28.dp).coerceAtLeast(0.dp)
            val resolvedWidth = minOf(maxWidth, width)
            val shape = if (floating) RoundedCornerShape(20.dp) else RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)

            Column(
                modifier = Modifier
                    .align(if (floating) Alignment.BottomEnd else Alignment.CenterEnd)
                    .then(
                        if (floating) {
                            Modifier.padding(
                                end = safeRight + 16.dp,
                                top = safeTop + 12.dp,
                                bottom = safeBottom + 16.dp,
                            )
                        } else Modifier,
                    )
                    .animateEnterExit(
                        enter = slideInHorizontally(tween(250)) { it * slideDirection },
                        exit = slideOutHorizontally(tween(200)) { it * slideDirection },
                    )
                    .width(if (floating) minOf(380.dp, popoverMaxWidth) else resolvedWidth)
                    .then(
                        if (floating) Modifier.heightIn(max = popoverMaxHeight).fillMaxHeight()
                        else Modifier.fillMaxHeight(),
                    )
                    .then(
                        if (cinemaDenseSurface) {
                            Modifier.cinemaDenseFrostedSurface(shape)
                        } else {
                            Modifier
                                .clip(shape)
                                .ambientLiquidGlass(
                                    shape = shape,
                                    tint = if (floating) Color(0xD9101116) else tokens.colors.surfaceElevated.copy(alpha = tokens.colors.surfaceElevated.alpha * 0.72f),
                                    fallback = if (floating) Color(0xF2101116) else tokens.colors.surfaceElevated,
                                    blurRadius = if (floating) 20.dp else 28.dp,
                                    refractionHeight = if (floating) 8.dp else 10.dp,
                                    refractionAmount = if (floating) 12.dp else 18.dp,
                                )
                        },
                    )
                    .then(if (floating) Modifier.border(0.75.dp, Color.White.copy(alpha = 0.14f), shape) else Modifier)
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    )
                    .then(if (floating) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.End))),
            ) {
                CompositionLocalProvider(LocalContentColor provides tokens.colors.textPrimary) {
                    content()
                }
            }
        }
    }
}

@Composable
internal fun PlayerPanelHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val tokens = MaterialTheme.nuvio

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            color = tokens.colors.textPrimary,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

@Composable
internal fun PlayerDialogButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.nuvio

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else tokens.opacity.disabled)
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.colors.surfaceCard)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = tokens.colors.textSecondary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun PlayerModalLoading(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        NuvioLoadingIndicator(
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun PlayerProviderFilterRow(
    streamsUiState: StreamsUiState,
    onFilterSelected: (String?) -> Unit,
    onRefresh: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    ProviderFilterRow(
        groups = streamsUiState.groups,
        selectedFilter = streamsUiState.selectedFilter,
        onFilterSelected = onFilterSelected,
        onRefresh = onRefresh,
        isRefreshing = streamsUiState.isAnyLoading || streamsUiState.groups.any { it.isLoading },
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = if (compact) 2.dp else 8.dp, vertical = if (compact) 2.dp else 4.dp),
        spacing = if (compact) 8.dp else 16.dp,
        refreshChip = { isLoading, onClick ->
            val rotation = rememberRefreshRotation(isLoading)
            AddonFilterChip(
                label = stringResource(Res.string.streams_refresh),
                isSelected = false,
                onClick = onClick,
                icon = Icons.Rounded.Refresh,
                iconModifier = Modifier.graphicsLayer { rotationZ = rotation.value },
                compact = compact,
            )
        },
    ) { group, isSelected, onClick ->
        AddonFilterChip(
            label = group?.displayName() ?: stringResource(Res.string.collections_tab_all),
            isSelected = isSelected,
            isLoading = group?.isLoading == true,
            hasError = group?.error != null,
            onClick = onClick,
            compact = compact,
        )
    }
}

@Composable
private fun AddonFilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    hasError: Boolean = false,
    icon: ImageVector? = null,
    iconModifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val tokens = MaterialTheme.nuvio
    val shape = if (compact) CircleShape else RoundedCornerShape(20.dp)
    val containerColor = when {
        hasError -> tokens.colors.danger.copy(alpha = if (compact) 0.14f else 0.06f)
        isSelected -> if (compact) Color.White else tokens.colors.accent
        else -> if (compact) Color.White.copy(alpha = 0.09f) else tokens.colors.surfaceCard
    }
    val contentColor = when {
        hasError -> tokens.colors.danger
        isSelected -> if (compact) Color.Black else tokens.colors.onAccent
        else -> if (compact) Color.White.copy(alpha = 0.85f) else tokens.colors.textSecondary
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .then(
                if (compact) {
                    if (hasError) Modifier.border(0.75.dp, tokens.colors.danger.copy(alpha = 0.65f), shape) else Modifier
                } else {
                    Modifier.border(
                        1.dp,
                        if (hasError) tokens.colors.danger.copy(alpha = 0.7f) else tokens.colors.borderDefault,
                        shape,
                    )
                },
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 6.dp else 10.dp,
            ),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(if (compact) 16.dp else 20.dp).then(iconModifier),
            )
        } else {
            Text(
                text = label,
                modifier = Modifier.shimmer(isLoading),
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontSize = if (compact) 12.sp else MaterialTheme.typography.labelLarge.fontSize,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}
