package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.features.player.seekpreview.seekPreviewLowPowerMode
import com.nuvio.app.features.player.seekpreview.seekPreviewThermalLevel
import com.nuvio.app.features.player.seekpreview.thermalName
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfoPowerStateDidChangeNotification
import platform.Foundation.NSProcessInfoThermalStateDidChangeNotification

internal actual fun isNativePanelGlassSupported(): Boolean = isIos26OrNewer()

@Composable
internal actual fun rememberPanelGlassAffordable(): Boolean {
    val gate = remember { PanelGlassHeatGate() }
    // Reading the temperature first is also what makes iOS send the changes below.
    var affordable by remember {
        mutableStateOf(gate.allows(seekPreviewThermalLevel(), seekPreviewLowPowerMode()))
    }
    DisposableEffect(gate) {
        val refresh = {
            val thermalLevel = seekPreviewThermalLevel()
            val lowPowerMode = seekPreviewLowPowerMode()
            val next = gate.allows(thermalLevel, lowPowerMode)
            if (next != affordable) {
                InAppLogger.info(
                    "Player/Glass",
                    "panel glass ${if (next) "back on" else "off"}: phone is ${thermalName(thermalLevel)}, " +
                        "Low Power Mode ${if (lowPowerMode) "on" else "off"}",
                )
                affordable = next
            }
        }
        val center = NSNotificationCenter.defaultCenter
        val observers = listOf(
            NSProcessInfoThermalStateDidChangeNotification,
            NSProcessInfoPowerStateDidChangeNotification,
        ).map { name ->
            center.addObserverForName(name, null, NSOperationQueue.mainQueue) { _ -> refresh() }
        }
        onDispose { observers.forEach { center.removeObserver(it) } }
    }
    return affordable
}
