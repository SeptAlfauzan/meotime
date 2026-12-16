package com.septaalfauzan.meotime.monitoring

import com.septaalfauzan.meotime.presentation.format.formatSessionNotificationText
import com.septaalfauzan.meotime.presentation.i18n.AppStrings
import com.septaalfauzan.meotime.presentation.i18n.stringsFor
import com.septaalfauzan.meotime.presentation.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * What the persistent notification is currently saying.
 *
 * A closed set of three, so a caller cannot put the notification into a state nobody thought about.
 * [Session] carries the whole snapshot because the content is derived from the session's own start
 * timestamp, never from a counter this class keeps.
 */
sealed interface NotificationState {
    /** No monitored app is in the foreground. Monitoring itself is running. */
    data object Idle : NotificationState

    /** A monitored app is in the foreground and accruing. */
    data class Session(val snapshot: SessionSnapshot) : NotificationState

    /** Usage access was revoked mid-run. The poll loop is stopped; onboarding is the way back. */
    data object UsageAccessNeeded : NotificationState
}

/** Where the rendered text goes. The Android implementation posts it; a test records it. */
fun interface Notifier {
    fun update(title: String, text: String)
}

/**
 * Mirrors [MonitoringCore]'s session into a notification, on its own slow cadence.
 *
 * The cadence is the point. The core ticks every second; posting every tick would be 60
 * notifications a minute, which the shade would treat as noise. This republishes only when the
 * *state* changes — a session opens, a session closes, a limit is crossed — and then once a
 * minute while a session is open, purely so the elapsed figure in the shade does not go stale.
 *
 * The elapsed figure is read from the snapshot's own start timestamp, so it agrees with what the
 * core enforces, and this class never writes to the repository.
 */
class NotificationController(
    private val notifier: Notifier,
    private val clock: MonotonicClock,
    private val scope: CoroutineScope,
    private val rolloverIntervalMillis: Long = 60_000L,
    private val stringsProvider: () -> AppStrings = { stringsFor(AppLanguage.EN) },
) {

    var state: NotificationState = NotificationState.Idle
        private set

    private var rolloverJob: Job? = null

    /** Called by the service before `startForeground`, so the very first frame is not blank. */
    fun start() {
        rolloverJob?.cancel()
        rolloverJob = null
        publish(NotificationState.Idle)
    }

    fun onSessionChanged(snapshot: SessionSnapshot?) {
        if (snapshot == null) {
            stopRollover()
            publish(NotificationState.Idle)
            return
        }
        publish(NotificationState.Session(snapshot))
        startRollover()
    }

    /**
     * The core decided the limit is reached. Republishing immediately rather than waiting out the
     * rollover means the shade shows the crossing as it happens, which is the one moment the user
     * is looking at it.
     */
    fun onLimitCrossed() {
        if (state is NotificationState.Session) publish(state)
    }

    fun onUsageAccessRevoked() {
        stopRollover()
        publish(NotificationState.UsageAccessNeeded)
    }

    private fun startRollover() {
        if (rolloverJob != null) return
        rolloverJob = scope.launch {
            while (isActive) {
                delay(rolloverIntervalMillis)
                if (state !is NotificationState.Session) return@launch
                publish(state)
            }
        }
    }

    private fun stopRollover() {
        rolloverJob?.cancel()
        rolloverJob = null
    }

    private fun publish(next: NotificationState) {
        state = next
        notifier.update(next.title(), next.text())
    }

    /** Re-publish current state so a language change updates the visible notification. */
    fun onStringsChanged() {
        publish(state)
    }

    private fun NotificationState.title(): String {
        val strings = stringsProvider()
        return when (this) {
            NotificationState.Idle -> strings.monitoringActive
            NotificationState.UsageAccessNeeded -> strings.usageAccessNeededTitle
            is NotificationState.Session -> snapshot.appName
        }
    }

    private fun NotificationState.text(): String {
        val strings = stringsProvider()
        return when (this) {
            NotificationState.Idle -> strings.monitoringActive
            NotificationState.UsageAccessNeeded -> strings.usageAccessNeededBody
            is NotificationState.Session -> formatSessionNotificationText(
                snapshot.appName,
                snapshot.liveSeconds(clock.uptimeMillis()),
                snapshot.limitSeconds,
                strings,
            )
        }
    }
}
