package com.septaalfauzan.meotime.monitoring

import kotlin.concurrent.Volatile

/**
 * Combined gate for the usage tracker pill: the service teardown stop and the user's usage-overlay
 * setting. The limit blocker is not routed through this gate — it is enforcement and must keep
 * showing when the pill is disabled.
 *
 * [isEnabled] is re-read on the tracker's dispatcher right before a frame is published, so both
 * flags are volatile. [onDisabled] runs on the caller's thread whenever the gate turns off
 * (teardown, or the setting transitioning to false) so a pill already on screen is hidden
 * immediately instead of waiting for the next session decision. A repeated disable is a no-op:
 * only the transition posts a hide.
 */
class UsageTrackerGate(
    private val onDisabled: () -> Unit = {},
) {
    @Volatile
    private var trackingStopped = false

    @Volatile
    private var overlayEnabled = true

    fun isEnabled(): Boolean = !trackingStopped && overlayEnabled

    /** Teardown: drop any decision still in flight and hide a visible pill. */
    fun stopTracking() {
        trackingStopped = true
        onDisabled()
    }

    /** A restarted service in the same process must be able to show the pill again. */
    fun resumeTracking() {
        trackingStopped = false
    }

    /** Applies the user's setting; turning it off hides a pill that is already visible. */
    fun setOverlayEnabled(enabled: Boolean) {
        if (overlayEnabled == enabled) return
        overlayEnabled = enabled
        if (!enabled) onDisabled()
    }
}
