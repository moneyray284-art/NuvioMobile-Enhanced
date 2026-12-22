package com.nuvio.app.features.player

import androidx.compose.runtime.Composable

internal actual fun isNativePanelGlassSupported(): Boolean = false

@Composable
internal actual fun rememberPanelGlassAffordable(): Boolean = false
