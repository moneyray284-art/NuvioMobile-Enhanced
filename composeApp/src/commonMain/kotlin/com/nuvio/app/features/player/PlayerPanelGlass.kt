package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.nuvio.app.core.ui.glass.PanelArtwork

/** Whether panels that can use the phone's own glass do so now. Off, they show [LocalPlayerPanelArtwork]. */
internal val LocalPlayerPanelGlassEnabled = compositionLocalOf { false }

/** The title's blurred picture for the back of the same panels. Without one they keep the dark look. */
internal val LocalPlayerPanelArtwork = compositionLocalOf<PanelArtwork?> { null }

/** True where the system has its own glass for panels: iOS 26 and later. */
internal expect fun isNativePanelGlassSupported(): Boolean

/** Follows [PanelGlassHeatGate] while the player is open. */
@Composable
internal expect fun rememberPanelGlassAffordable(): Boolean

/**
 * Decides whether the phone can spare the work for panel glass. Glass over a playing video is redrawn
 * with every video frame, so a big panel left open warms the phone until iOS slows it down and frames
 * drop.
 *
 * Once the phone is hot, the glass stays away until the phone is back to normal. Returning as soon as
 * it is a little cooler would only heat it up again and swap the two looks back and forth.
 */
internal class PanelGlassHeatGate {
    private var coolingDown = false

    /** [thermalLevel]: 0 normal, 1 warm, 2 hot, 3 very hot. */
    fun allows(thermalLevel: Int, lowPowerMode: Boolean): Boolean {
        if (thermalLevel >= 2) {
            coolingDown = true
        } else if (thermalLevel <= 0) {
            coolingDown = false
        }
        return !coolingDown && !lowPowerMode
    }
}
