package com.nuvio.app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.nuvio
    val currentTheme = MaterialTheme.appTheme
    val palette = MaterialTheme.themePalette
    val isKineticSelected = currentTheme.isKineticTheme && selected && enabled
    val chipShape = RoundedCornerShape(NuvioTokens.Radius.md)
    var traceCount by remember { mutableIntStateOf(0) }
    var previousSelected by remember { mutableStateOf(selected) }

    LaunchedEffect(selected) {
        if (selected && !previousSelected && currentTheme.isKineticTheme) {
            traceCount++
        }
        previousSelected = selected
    }

    // The room for the finger goes outside the light, which belongs on the edge of the chip itself.
    Box(modifier.minimumInteractiveComponentSize(), propagateMinConstraints = true) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Surface(
                selected = selected,
                onClick = {
                    if (currentTheme.isKineticTheme && selected) traceCount++
                    onClick()
                },
                modifier = Modifier.kineticIgnite(
                    enabled = currentTheme.isKineticTheme && enabled,
                    lit = selected,
                    palette = palette,
                    triggerKey = traceCount,
                    shape = chipShape,
                    strokeWidth = 1.75.dp,
                    skipInitialTrigger = true,
                    glowOverContent = true,
                ),
                enabled = enabled,
                shape = chipShape,
                color = when {
                    isKineticSelected -> palette.focusBackground
                    selected -> tokens.colors.overlaySelected
                    else -> Color.Transparent
                },
                contentColor = when {
                    !enabled -> tokens.colors.textDisabled
                    isKineticSelected -> palette.focusRing
                    selected -> tokens.colors.textPrimary
                    else -> tokens.colors.textMuted
                },
                border = if (isKineticSelected) {
                    BorderStroke(width = 1.25.dp, brush = palette.accentBrush())
                } else {
                    BorderStroke(
                        width = tokens.borders.thin,
                        color = when {
                            selected -> tokens.colors.borderSelected
                            enabled -> tokens.colors.borderStrong
                            else -> tokens.colors.borderDefault
                        },
                    )
                },
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(
                        horizontal = NuvioTokens.Space.s12,
                        vertical = tokens.components.chipVerticalPadding,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
