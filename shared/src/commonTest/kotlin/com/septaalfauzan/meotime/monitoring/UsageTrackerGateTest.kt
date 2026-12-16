package com.septaalfauzan.meotime.monitoring

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UsageTrackerGateTest {
    @Test
    fun enabledByDefault() {
        val gate = UsageTrackerGate()
        assertTrue(gate.isEnabled())
    }

    @Test
    fun stopTrackingDisablesAndHides() {
        var hides = 0
        val gate = UsageTrackerGate { hides++ }

        gate.stopTracking()

        assertFalse(gate.isEnabled())
        assertEquals(1, hides, "teardown must hide a pill that is still on screen")
    }

    @Test
    fun resumeTrackingReenablesWithoutHiding() {
        var hides = 0
        val gate = UsageTrackerGate { hides++ }
        gate.stopTracking()
        assertFalse(gate.isEnabled())

        gate.resumeTracking()

        assertTrue(gate.isEnabled())
        assertEquals(1, hides, "resume must not post an extra hide")
    }

    @Test
    fun repeatedStopKeepsDisabled() {
        var hides = 0
        val gate = UsageTrackerGate { hides++ }

        gate.stopTracking()
        gate.stopTracking()

        assertFalse(gate.isEnabled())
        assertEquals(2, hides)
    }
}
