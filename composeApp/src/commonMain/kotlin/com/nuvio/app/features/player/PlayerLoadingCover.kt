package com.nuvio.app.features.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The loading screen hides everything after 330 ms. The rest is for a frame that comes late. */
internal const val LoadingScreenCoversMs = 400L

/** The loading screen lies over the film: over the old one until the next takes its place, then until that one plays. */
internal val PlayerScreenRuntime.showsLoadingScreen: Boolean
    get() = playerSettingsUiState.showLoadingOverlay && errorMessage == null && (loadingScreenCovers || !initialLoadCompleted)

private val PlayerScreenRuntime.canCoverWithLoadingScreen: Boolean
    get() = playerSettingsUiState.showLoadingOverlay && initialLoadCompleted && errorMessage == null && !isMiniPresentation

/**
 * The film, its panel and its buttons all go in the same moment when another one starts. So the loading screen covers
 * them first, and [start] runs behind it. Cancelling this in the meantime brings the old film back.
 */
internal suspend fun PlayerScreenRuntime.behindLoadingScreen(start: () -> Unit) {
    if (!canCoverWithLoadingScreen) {
        start()
        return
    }
    val oldKey = activePlaybackKey
    loadingScreenCovers = true
    try {
        delay(LoadingScreenCoversMs)
        // Something else was faster, and what was chosen here belonged to the film before.
        if (activePlaybackKey != oldKey) return
        start()
        // In the same step, so that the loading screen is not gone for a frame.
        if (activePlaybackKey != oldKey) initialLoadCompleted = false
    } finally {
        loadingScreenCovers = false
    }
}

/** For a pick in a panel and for a downloaded episode. It ends the countdown to the next episode, and a later pick replaces it. */
internal fun PlayerScreenRuntime.startBehindLoadingScreen(start: () -> Unit) {
    if (!canCoverWithLoadingScreen) {
        start()
        return
    }
    cancelNextEpisodeAutoPlay()
    pickedSwitchJob?.cancel()
    pickedSwitchJob = scope.launch { behindLoadingScreen(start) }
}

/**
 * The panels lie above the loading screen, so they fade while it covers the old film. The switch closes the ones that
 * belong to that film. They must be gone before a panel that stays open, such as the party, comes back.
 */
@Composable
internal fun PlayerScreenRuntime.PanelsAboveLoadingScreen(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val shown = animateFloatAsState(
        targetValue = if (loadingScreenCovers) 0f else 1f,
        animationSpec = if (loadingScreenCovers || initialLoadCompleted) {
            spring(stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(durationMillis = 220, delayMillis = 400)
        },
        label = "panelsAboveLoadingScreen",
    )
    val fades by remember { derivedStateOf { shown.value < 1f } }
    Box(
        modifier = if (fades) modifier.graphicsLayer { alpha = shown.value } else modifier,
        content = content,
    )
}
