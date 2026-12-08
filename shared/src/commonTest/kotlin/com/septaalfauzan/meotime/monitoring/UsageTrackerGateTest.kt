package com.septaalfauzan.meotime.monitoring

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UsageTrackerGateTest {
    @Test
    fun disabledOverlayBlocksTrackerUntilReenabled() {
        val gate = UsageTrackerGate()
        assertTrue(gate.isEnabled())

        gate.setOverlayEnabled(false)
        assertFalse(gate.isEnabled())

        gate.setOverlayEnabled(true)
        assertTrue(gate.isEnabled())
    }

    @Test
    fun teardownStopOutranksSettingUntilResumed() {
        val gate = UsageTrackerGate()
        gate.stopTracking()
        assertFalse(gate.isEnabled())

        gate.resumeTracking()
        assertTrue(gate.isEnabled())

        gate.setOverlayEnabled(false)
        gate.stopTracking()
        gate.resumeTracking()
        assertFalse(
            gate.isEnabled(),
            "resuming the service must not override the user's off setting",
        )

        gate.setOverlayEnabled(true)
        assertTrue(gate.isEnabled())
    }

    @Test
    fun turningOverlayOffHidesOnceButRepeatedOffDoesNot() {
        var hides = 0
        val gate = UsageTrackerGate { hides++ }

        gate.setOverlayEnabled(false)
        assertEquals(1, hides, "turning the setting off must hide the shown pill")

        gate.setOverlayEnabled(false)
        assertEquals(1, hides, "an unchanged off setting must not re-post a hide")

        gate.setOverlayEnabled(true)
        assertEquals(1, hides, "turning the setting back on must not post a hide")

        gate.setOverlayEnabled(false)
        assertEquals(2, hides, "the next off transition must hide again")
    }

    @Test
    fun teardownHidesVisiblePill() {
        var hides = 0
        val gate = UsageTrackerGate { hides++ }

        gate.stopTracking()

        assertEquals(1, hides, "teardown must hide a pill that is still on screen")
    }
}
