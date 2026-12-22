package com.nuvio.app.core.ui.glass

import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIAccessibilityIsReduceTransparencyEnabled
import platform.UIKit.UIAccessibilityReduceTransparencyStatusDidChangeNotification

/**
 * Keeps [LiquidGlassSettings.systemReduceTransparency] in sync with iOS's Accessibility ->
 * Reduce Transparency setting so Compose Metal-shader glass surfaces automatically solidify
 * alongside native UIKit `UIGlassEffect` chrome without requiring an app restart.
 */
internal object IosLiquidGlassAccessibility {
    private var initialized = false

    fun initialize() {
        if (initialized) return
        initialized = true
        LiquidGlassSettings.systemReduceTransparency = UIAccessibilityIsReduceTransparencyEnabled()
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIAccessibilityReduceTransparencyStatusDidChangeNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ ->
            LiquidGlassSettings.systemReduceTransparency = UIAccessibilityIsReduceTransparencyEnabled()
        }
    }
}
