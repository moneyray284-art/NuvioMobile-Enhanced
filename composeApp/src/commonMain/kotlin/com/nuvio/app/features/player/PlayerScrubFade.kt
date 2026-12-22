package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.nuvio.app.core.ui.glass.LocalNativeGlassAlphaState

/**
 * Fades the native glass behind [content] along with [fade]. On iOS that glass is drawn outside
 * Compose, so a layer's alpha alone leaves an empty glass shape behind.
 */
@Composable
internal fun PlayerScrubFade(fade: State<Float>, content: @Composable () -> Unit) {
    val parentAlpha = LocalNativeGlassAlphaState.current
    val glassAlpha = remember(fade, parentAlpha) {
        derivedStateOf { (parentAlpha?.value ?: 1f) * fade.value }
    }
    CompositionLocalProvider(LocalNativeGlassAlphaState provides glassAlpha, content = content)
}

/** Stays just above zero: a layer that is fully transparent isn't drawn, and drawing updates the glass. */
internal fun Modifier.playerScrubFade(fade: State<Float>): Modifier =
    graphicsLayer { alpha = fade.value.coerceAtLeast(0.01f) }
