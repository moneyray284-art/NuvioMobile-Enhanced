package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PlayerQualityPanel(
    visible: Boolean,
    state: PlayerQualitySelectionState,
    selectedQualityId: String?,
    currentResolutionLabel: String? = null,
    onQualitySelected: (String?) -> Unit,
    onDismiss: () -> Unit,
    floating: Boolean = false,
    cinemaDenseSurface: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.nuvio

    if (cinemaDenseSurface) {
        PlatformBackHandler(enabled = visible, onBack = onDismiss)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = modifier,
        ) {
            val backdropInteraction = remember { MutableInteractionSource() }
            val panelInteraction = remember { MutableInteractionSource() }
            val layoutDirection = LocalLayoutDirection.current
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = backdropInteraction,
                        indication = null,
                        onClick = onDismiss,
                    ),
            ) {
                val safePadding = WindowInsets.safeContent.asPaddingValues()
                val safeTop = safePadding.calculateTopPadding()
                val safeBottom = safePadding.calculateBottomPadding()
                val safeLeft = safePadding.calculateLeftPadding(layoutDirection)
                val safeRight = safePadding.calculateRightPadding(layoutDirection)
                val popoverWidth = minOf(264.dp, (maxWidth - safeLeft - safeRight - 32.dp).coerceAtLeast(0.dp))
                val popoverMaxHeight = (maxHeight - safeTop - safeBottom - 32.dp).coerceAtLeast(0.dp)
                val cardShape = RoundedCornerShape(22.dp)

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = safeRight + 16.dp,
                            top = safeTop + 16.dp,
                            bottom = safeBottom + 16.dp,
                        )
                        .width(popoverWidth)
                        .heightIn(max = popoverMaxHeight)
                        .shadow(16.dp, cardShape)
                        .cinemaDenseFrostedSurface(cardShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), cardShape)
                        .clickable(
                            interactionSource = panelInteraction,
                            indication = null,
                            onClick = {},
                        )
                        .padding(12.dp),
                ) {
                    CinemaCompactPanelHeader(
                        title = "Quality",
                        closeContentDescription = stringResource(Res.string.action_close),
                        onDismiss = onDismiss,
                    )

                    Spacer(Modifier.height(8.dp))

                    when {
                        state.isLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = tokens.colors.accent,
                                    strokeWidth = tokens.borders.medium,
                                    modifier = Modifier.size(tokens.icons.lg),
                                )
                            }
                        }

                        !state.hasSelectableQualities -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val currentQualityTitle = currentResolutionLabel
                                    ?.takeIf { it.isNotBlank() }
                                    ?: "Current quality"
                                CinemaQualityOptionRow(
                                    title = currentQualityTitle,
                                    subtitle = "Currently playing",
                                    isSelected = true,
                                    hasWarning = false,
                                    enabled = false,
                                    onClick = {},
                                )
                                Text(
                                    text = state.errorMessage
                                        ?: "This stream does not expose selectable quality variants.",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }

                        else -> {
                            val variants = state.variants
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                item(key = "auto") {
                                    val autoSelected = selectedQualityId == null
                                    CinemaQualityOptionRow(
                                        title = state.labelFor(null)?.let { "Auto ($it)" } ?: "Auto",
                                        subtitle = "Recommended compatible quality",
                                        isSelected = autoSelected,
                                        hasWarning = false,
                                        onClick = { onQualitySelected(null) },
                                    )
                                    if (!autoSelected && variants.isNotEmpty() && variants.first().id != selectedQualityId) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            color = Color.White.copy(alpha = 0.06f),
                                        )
                                    }
                                }
                                itemsIndexed(
                                    items = variants,
                                    key = { _, variant -> variant.id },
                                ) { index, variant ->
                                    val isSelected = selectedQualityId == variant.id
                                    CinemaQualityOptionRow(
                                        title = variant.qualityName,
                                        subtitle = variant.displayLabel.removePrefix(variant.qualityName).trimStart(' ', '·'),
                                        isSelected = isSelected,
                                        hasWarning = !variant.isLikelyHardwareDecodable,
                                        onClick = { onQualitySelected(variant.id) },
                                    )
                                    val nextSelected = variants.getOrNull(index + 1)?.id == selectedQualityId
                                    if (!isSelected && index < variants.lastIndex && !nextSelected) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            color = Color.White.copy(alpha = 0.06f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(NuvioTokens.Motion.normalMillis)),
        exit = fadeOut(tween(NuvioTokens.Motion.normalMillis)),
    ) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismiss,
                )
                .then(if (floating) Modifier else Modifier.background(tokens.colors.overlayScrim.copy(alpha = tokens.opacity.medium))),
        ) {
            val safePadding = WindowInsets.safeContent.asPaddingValues()
            val safeTop = safePadding.calculateTopPadding()
            val safeBottom = safePadding.calculateBottomPadding()
            val safeLeft = safePadding.calculateLeftPadding(LocalLayoutDirection.current)
            val safeRight = safePadding.calculateRightPadding(LocalLayoutDirection.current)
            val popoverWidth = minOf(380.dp, (maxWidth - safeLeft - safeRight - 32.dp).coerceAtLeast(0.dp))
            val popoverHeight = (maxHeight - safeTop - safeBottom - 28.dp).coerceAtLeast(0.dp)
            AnimatedVisibility(
                modifier = Modifier.align(if (floating) Alignment.BottomEnd else Alignment.Center),
                visible = visible,
                enter = slideInVertically(tween(NuvioTokens.Motion.sheetEnterMillis)) { it / 3 } +
                    fadeIn(tween(NuvioTokens.Motion.sheetEnterMillis)),
                exit = slideOutVertically(tween(NuvioTokens.Motion.sheetExitMillis)) { it / 3 } +
                    fadeOut(tween(NuvioTokens.Motion.sheetExitMillis)),
            ) {
                val panelShape = if (floating) RoundedCornerShape(20.dp) else tokens.shapes.playerPanel
                Box(
                    modifier = Modifier
                        .then(
                            if (floating) Modifier
                                .padding(end = safeRight + 16.dp, top = safeTop + 12.dp, bottom = safeBottom + 16.dp)
                                .width(popoverWidth)
                                .heightIn(max = popoverHeight)
                            else Modifier
                                .widthIn(max = tokens.components.playerPanelMaxWidth)
                                .fillMaxWidth(0.92f)
                                .heightIn(max = tokens.components.dialogMaxWidth),
                        )
                        .then(
                            if (cinemaDenseSurface) {
                                Modifier.cinemaDenseFrostedSurface(panelShape)
                            } else {
                                Modifier
                                    .clip(panelShape)
                                    .ambientLiquidGlass(
                                        shape = panelShape,
                                        tint = if (floating) Color(0xD9101116) else tokens.colors.surfaceSheet.copy(alpha = tokens.colors.surfaceSheet.alpha * 0.72f),
                                        fallback = if (floating) Color(0xF2101116) else tokens.colors.surfaceSheet,
                                        blurRadius = if (floating) 20.dp else 28.dp,
                                        refractionHeight = if (floating) 8.dp else 10.dp,
                                        refractionAmount = if (floating) 12.dp else 18.dp,
                                    )
                            },
                        )
                        .border(
                            if (floating || cinemaDenseSurface) 0.75.dp else tokens.borders.thin,
                            if (floating || cinemaDenseSurface) Color.White.copy(alpha = 0.16f) else tokens.colors.borderDefault,
                            panelShape,
                        )
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = {},
                        ),
                ) {
                    Column(Modifier.then(if (floating) Modifier.fillMaxSize() else Modifier)) {
                        if (floating) {
                            PlayerPanelHeader(title = "Quality") {
                                PlayerDialogButton(label = stringResource(Res.string.action_close), onClick = onDismiss)
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tokens.spacing.sheetPadding, vertical = tokens.spacing.cardPadding),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Quality",
                                    color = tokens.colors.textPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                PlayerDialogButton(
                                    label = stringResource(Res.string.action_close),
                                    onClick = onDismiss,
                                )
                            }
                        }

                        when {
                            state.isLoading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = NuvioTokens.Space.s40),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = tokens.colors.accent,
                                        strokeWidth = tokens.borders.medium,
                                        modifier = Modifier.size(tokens.icons.lg + NuvioTokens.Space.s4),
                                    )
                                }
                            }

                            !state.hasSelectableQualities -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = tokens.spacing.sheetPadding)
                                        .padding(bottom = tokens.spacing.sheetPadding),
                                    verticalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s10),
                                ) {
                                    val currentQualityTitle = currentResolutionLabel
                                        ?.takeIf { it.isNotBlank() }
                                        ?: "Current quality"
                                    QualityOptionRow(
                                        title = currentQualityTitle,
                                        subtitle = "Currently playing",
                                        isSelected = true,
                                        hasWarning = false,
                                        enabled = false,
                                        onClick = {},
                                    )
                                    Text(
                                        text = state.errorMessage
                                            ?: "This stream does not expose selectable quality variants.",
                                        color = tokens.colors.textMuted,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .then(if (floating) Modifier.weight(1f, fill = false) else Modifier)
                                        .padding(horizontal = tokens.spacing.cardPadding),
                                    verticalArrangement = Arrangement.spacedBy(NuvioTokens.Space.s6),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                        bottom = tokens.spacing.cardPadding,
                                    ),
                                ) {
                                    item(key = "auto") {
                                        QualityOptionRow(
                                            title = state.labelFor(null)?.let { "Auto ($it)" } ?: "Auto",
                                            subtitle = "Recommended compatible quality",
                                            isSelected = selectedQualityId == null,
                                            hasWarning = false,
                                            onClick = { onQualitySelected(null) },
                                        )
                                    }
                                    items(
                                        items = state.variants,
                                        key = { it.id },
                                    ) { variant ->
                                        QualityOptionRow(
                                            title = variant.qualityName,
                                            subtitle = variant.displayLabel.removePrefix(variant.qualityName).trimStart(' ', '·'),
                                            isSelected = selectedQualityId == variant.id,
                                            hasWarning = !variant.isLikelyHardwareDecodable,
                                            onClick = { onQualitySelected(variant.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaQualityOptionRow(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    hasWarning: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    CinemaFocalRowContainer(isFocused = isSelected) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        color = if (hasWarning) tokens.colors.danger else Color.White.copy(alpha = 0.56f),
                        fontSize = 11.sp,
                    )
                }
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun QualityOptionRow(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    hasWarning: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tokens = MaterialTheme.nuvio

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(tokens.shapes.compactCard)
            .background(if (isSelected) tokens.colors.overlaySelected else tokens.colors.surfacePopover)
            .border(
                tokens.borders.thin,
                if (isSelected) tokens.colors.borderSelected else tokens.colors.borderSubtle,
                tokens.shapes.compactCard,
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = NuvioTokens.Space.s14, vertical = NuvioTokens.Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = tokens.colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = if (hasWarning) tokens.colors.danger else tokens.colors.textMuted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (isSelected) {
            Spacer(modifier = Modifier.width(NuvioTokens.Space.s10))
            Text(
                text = "Selected",
                color = tokens.colors.accent,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
