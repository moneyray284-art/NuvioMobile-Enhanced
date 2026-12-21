package com.nuvio.app.features.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.PlatformBackHandler
import com.nuvio.app.core.ui.glass.LocalNativeGlassSurfaceHost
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
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    PlatformBackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        enter = playerPanelScrimEnter(),
        exit = playerPanelScrimExit(),
        modifier = modifier,
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        if (floating) {
            val safePadding = WindowInsets.safeContent.asPaddingValues()
            val safeTop = safePadding.calculateTopPadding()
            val safeBottom = safePadding.calculateBottomPadding()
            val safeLeft = safePadding.calculateLeftPadding(layoutDirection)
            val safeRight = safePadding.calculateRightPadding(layoutDirection)
            Box(modifier = Modifier.fillMaxSize()) {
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
                        .padding(
                            start = safeLeft + 16.dp,
                            end = safeRight + 16.dp,
                            top = safeTop + 12.dp,
                            bottom = safeBottom + 16.dp,
                        )
                        .animateEnterExit(
                            enter = playerFloatingPanelEnter(density),
                            exit = playerFloatingPanelExit(density),
                        )
                        .widthIn(max = 380.dp)
                        .fillMaxWidth()
                        .playerFrostedPanelSurface(
                            shape = shape,
                            blurRadius = 20.dp,
                            rim = true,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .padding(16.dp),
                ) {
                    CompositionLocalProvider(LocalNativeGlassSurfaceHost provides null) {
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
