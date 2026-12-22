package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalDensity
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
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
import com.nuvio.app.core.ui.glass.nativePanelGlass

/** Dark enough to read white text over a bright scene. The glass itself lightens it a little. */
private val PanelGlassTint = Color(0xFF101116).copy(alpha = 0.72f)

/**
 * [nativeGlass] asks for the phone's own glass behind the panel, see [LocalPlayerPanelGlassEnabled],
 * and for the title's blurred picture while there is no glass, see [LocalPlayerPanelArtwork].
 * Leave it off for a panel that stays open for a long time, such as the watch party: live glass over
 * the video costs power for as long as it is shown.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun PlayerSidePanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    width: Dp = 520.dp,
    modal: Boolean = true,
    floating: Boolean = false,
    cinemaDenseSurface: Boolean = false,
    nativeGlass: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    val backgroundInteraction = remember { MutableInteractionSource() }
    val panelInteraction = remember { MutableInteractionSource() }
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val slideDirection = if (layoutDirection == LayoutDirection.Ltr) 1 else -1

    val glassHost = LocalNativeGlassSurfaceHost.current
        ?.takeIf { nativeGlass && LocalPlayerPanelGlassEnabled.current && it.isActive }

    val artwork = LocalPlayerPanelArtwork.current.takeIf { nativeGlass }

    PlatformBackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        // With native glass the parts fade on their own: fading them together would draw them in a
        // separate layer, and the glass could not cut out what lies under the panel.
        enter = if (glassHost != null) EnterTransition.None else playerPanelScrimEnter(),
        exit = if (glassHost != null) ExitTransition.None else playerPanelScrimExit(),
        modifier = modifier,
    ) {
        val shape = if (floating) RoundedCornerShape(20.dp) else RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
        val safePadding = WindowInsets.safeContent.asPaddingValues()
        val safeTop = safePadding.calculateTopPadding()
        val safeBottom = safePadding.calculateBottomPadding()
        val safeLeft = safePadding.calculateLeftPadding(layoutDirection)
        val safeRight = safePadding.calculateRightPadding(layoutDirection)

        val scrim = if (modal && !floating) Color.Black.copy(alpha = 0.34f) else Color.Transparent

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glassHost == null) Modifier.background(scrim) else Modifier)
                .then(
                    if (modal || floating) {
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
            val panelPlacement = Modifier
                .align(if (floating) Alignment.BottomEnd else Alignment.CenterEnd)
                .then(
                    if (floating) {
                        Modifier.padding(
                            start = safeLeft + 16.dp,
                            end = safeRight + 16.dp,
                            top = safeTop + 12.dp,
                            bottom = safeBottom + 16.dp,
                        )
                    } else Modifier,
                )
            val panelSize = Modifier
                .widthIn(max = if (floating) 380.dp else width)
                .fillMaxWidth()
                .fillMaxHeight()

            if (glassHost != null) {
                Box(
                    Modifier
                        .matchParentSize()
                        .animateEnterExit(enter = playerPanelScrimEnter(), exit = playerPanelScrimExit())
                        .background(scrim),
                )
                val reveal = transition.animateFloat(
                    transitionSpec = {
                        if (targetState == EnterExitState.Visible) {
                            tween(PlayerPanelEnterDurationMillis, easing = PlayerPanelEnterEasing)
                        } else {
                            tween(PlayerPanelExitDurationMillis, easing = PlayerPanelExitEasing)
                        }
                    },
                    label = "panel_glass_reveal",
                ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
                Box(
                    panelPlacement
                        .then(panelSize)
                        .nativePanelGlass(
                            host = glassHost,
                            shape = shape,
                            tint = PanelGlassTint,
                            visible = visible,
                            reveal = reveal,
                            fallback = FrostedPanelSurfaceBrush,
                            fallbackRim = FrostedPanelRimBrush,
                            fallbackArtwork = artwork,
                        ),
                )
            }

            Column(
                modifier = panelPlacement
                    .animateEnterExit(
                        enter = if (floating) {
                            playerFloatingPanelEnter(density)
                        } else {
                            playerSidePanelEnter(slideDirection, density)
                        },
                        exit = if (floating) {
                            playerFloatingPanelExit(density)
                        } else {
                            playerSidePanelExit(slideDirection, density)
                        },
                    )
                    .then(panelSize)
                    .then(
                        if (glassHost != null) {
                            Modifier.clip(shape)
                        } else {
                            Modifier.playerFrostedPanelSurface(
                                shape = shape,
                                blurRadius = if (floating) 20.dp else 28.dp,
                                rim = true,
                                artwork = artwork,
                            )
                        },
                    )
                    .clickable(
                        interactionSource = panelInteraction,
                        indication = null,
                        onClick = {},
                    )
                    .then(if (floating) Modifier else Modifier.windowInsetsPadding(playerSidePanelEndInsets())),
            ) {
                // Prevent scrollable/nested children (e.g. StreamCard) from registering stacked
                // native UIGlassEffect regions inside this panel.
                CompositionLocalProvider(
                    LocalContentColor provides tokens.colors.textPrimary,
                    LocalNativeGlassSurfaceHost provides null,
                ) {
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
