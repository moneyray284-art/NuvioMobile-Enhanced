package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PanelGlassHeatGateTest {
    private val gate = PanelGlassHeatGate()

    @Test
    fun aNormalOrWarmPhoneKeepsTheGlass() {
        assertTrue(gate.allows(thermalLevel = 0, lowPowerMode = false))
        assertTrue(gate.allows(thermalLevel = 1, lowPowerMode = false))
    }

    @Test
    fun aHotPhoneLosesTheGlassUntilItIsBackToNormal() {
        assertFalse(gate.allows(thermalLevel = 2, lowPowerMode = false))
        assertFalse(gate.allows(thermalLevel = 1, lowPowerMode = false))
        assertFalse(gate.allows(thermalLevel = 3, lowPowerMode = false))
        assertFalse(gate.allows(thermalLevel = 1, lowPowerMode = false))
        assertTrue(gate.allows(thermalLevel = 0, lowPowerMode = false))
        assertTrue(gate.allows(thermalLevel = 1, lowPowerMode = false))
    }

    @Test
    fun lowPowerModeOnlyCountsWhileItIsOn() {
        assertFalse(gate.allows(thermalLevel = 0, lowPowerMode = true))
        assertTrue(gate.allows(thermalLevel = 1, lowPowerMode = false))
    }

    @Test
    fun heatDuringLowPowerModeIsRemembered() {
        assertFalse(gate.allows(thermalLevel = 2, lowPowerMode = true))
        assertFalse(gate.allows(thermalLevel = 1, lowPowerMode = false))
    }
}
