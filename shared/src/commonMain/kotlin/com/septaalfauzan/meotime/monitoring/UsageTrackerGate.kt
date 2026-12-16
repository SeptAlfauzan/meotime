package com.septaalfauzan.meotime.monitoring

import kotlin.concurrent.Volatile

/**
 * Service-teardown gate for the usage tracker pill. The limit blocker is not routed through this
 * gate — it is enforcement and must keep showing.
 *
 * [isEnabled] is re-read on the tracker's dispatcher right before a frame is published, so the
 * flag is volatile. [onDisabled] runs on the caller's thread when tracking is stopped so a pill
 * already on screen is hidden immediately instead of waiting for the next session decision.
 */
class UsageTrackerGate(
    private val onDisabled: () -> Unit = {},
) {
    @Volatile
    private var trackingStopped = false

    fun isEnabled(): Boolean = !trackingStopped

    /** Teardown: drop any decision still in flight and hide a visible pill. */
    fun stopTracking() {
        trackingStopped = true
        onDisabled()
    }

    /** A restarted service in the same process must be able to show the pill again. */
    fun resumeTracking() {
        trackingStopped = false
    }
}
