package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.glass.ambientLiquidGlass
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.action_close
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlayerOverlayScaffold(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    overlayTint: Color = Color.Black.copy(alpha = 0.34f),
    contentPadding: PaddingValues = PaddingValues(),
    floating: Boolean = false,
    floatingTitle: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    PlatformBackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(250)),
        exit = fadeOut(tween(200)),
        modifier = modifier,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        if (floating) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val safePadding = WindowInsets.safeContent.asPaddingValues()
                val safeTop = safePadding.calculateTopPadding()
                val safeBottom = safePadding.calculateBottomPadding()
                val safeLeft = safePadding.calculateLeftPadding(LocalLayoutDirection.current)
                val safeRight = safePadding.calculateRightPadding(LocalLayoutDirection.current)
                val maxPopoverWidth = minOf(380.dp, (maxWidth - safeLeft - safeRight - 32.dp).coerceAtLeast(0.dp))
                val maxPopoverHeight = (maxHeight - safeTop - safeBottom - 132.dp).coerceAtLeast(0.dp)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onDismiss,
                        ),
                )
                val shape = RoundedCornerShape(20.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = safeRight + 16.dp, top = safeTop + 56.dp, bottom = safeBottom + 76.dp)
                        .width(maxPopoverWidth)
                        .heightIn(max = maxPopoverHeight)
                        .clip(shape)
                        .ambientLiquidGlass(
                            shape = shape,
                            tint = Color(0xD9101116),
                            fallback = Color(0xF2101116),
                            blurRadius = 20.dp,
                            refractionHeight = 8.dp,
                            refractionAmount = 12.dp,
                            withVibrancy = false,
                            withHighlight = true,
                        )
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(16.dp),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        if (floatingTitle != null) {
                            PlayerPanelHeader(title = floatingTitle) {
                                PlayerDialogButton(
                                    label = stringResource(Res.string.action_close),
                                    onClick = onDismiss,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            content = content,
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onDismiss,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val horizontalGradient = Brush.horizontalGradient(
                                listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent),
                            )
                            val verticalGradient = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Black.copy(alpha = 0.6f),
                                    0.3f to Color.Black.copy(alpha = 0.4f),
                                    0.6f to Color.Black.copy(alpha = 0.2f),
                                    1f to Color.Transparent,
                                ),
                            )
                            onDrawBehind {
                                drawRect(horizontalGradient)
                                if (overlayTint.alpha > 0f) drawRect(overlayTint)
                                drawRect(verticalGradient)
                            }
                        }
                        .padding(contentPadding),
                    content = content,
                )
            }
        }
    }
}
