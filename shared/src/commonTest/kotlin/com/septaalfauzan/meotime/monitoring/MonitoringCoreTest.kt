@file:OptIn(ExperimentalCoroutinesApi::class)

package com.septaalfauzan.meotime

import com.septaalfauzan.meotime.data.local.TodayKey
import com.septaalfauzan.meotime.data.repository.ScreenTimeRepository
import com.septaalfauzan.meotime.domain.model.MonitoredApp
import com.septaalfauzan.meotime.domain.model.WeeklyLimits
import com.septaalfauzan.meotime.monitoring.MonitoringCore
import com.septaalfauzan.meotime.monitoring.MonotonicClock
import com.septaalfauzan.meotime.monitoring.SessionSnapshot
import com.septaalfauzan.meotime.monitoring.WallClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class FakeTodayKey(private val date: String) : TodayKey {
    override fun todayIso(): String = date
    override fun dateFlow(): Flow<String> = flowOf(date)
}

/**
 * A [TodayKey] the test moves mid-session: the core caches a session's start date and re-reads
 * this on every tick, so a test flips [date] to cross midnight without starting a new session.
 */
class MutableFakeTodayKey(var date: String) : TodayKey {
    override fun todayIso(): String = date
    override fun dateFlow(): Flow<String> = MutableStateFlow(date)
}

/**
 * Parks the rollover's re-read of [packageName] on [gate], so a foreground switch can land while
 * createSession is suspended. Other packages pass straight through.
 */
private class GatedRolloverReadRepository(
    private val delegate: ScreenTimeRepository,
    private val packageName: String,
) : ScreenTimeRepository by delegate {
    var armed = false
    val gate = CompletableDeferred<Unit>()

    override suspend fun getMonitoredApp(packageName: String): MonitoredApp? {
        if (armed && packageName == this@GatedRolloverReadRepository.packageName) gate.await()
        return delegate.getMonitoredApp(packageName)
    }
}

private const val INSTAGRAM = "com.instagram.android"
private const val YOUTUBE = "com.youtube.android"
private const val LAUNCHER = "launcher.pkg"

/**
 * Every `advanceTimeBy` below is in **milliseconds** because the clock is: 1_800_000 is the 30
 * minutes a 30-minute limit takes, and 1_800 would be a second and a half. Assertions are in
 * seconds because the core is.
 *
 * `advanceTimeBy` stops *before* the instant it lands on — it runs what is scheduled strictly
 * earlier — so a tick due at exactly the instant a test advances to has not run yet. [runCurrent]
 * is how the crossing tick is then executed without moving the clock past it, which is what keeps
 * "fires at 1800, not at 1799 and not at 1801" an assertion rather than an approximation.
 */
class MonitoringCoreTest {

    private val today = FakeTodayKey("2026-09-25")
    private val selfPkg = "com.septaalfauzan.meotime"
    private val decisions = mutableListOf<MonitoringCore.OverlayDecision>()
    private val trackerDecisions = mutableListOf<SessionSnapshot>()

    /** 30 minutes, which at seconds precision is the boundary every test below is probing. */
    private fun repository(): FakeRepository = FakeRepository().apply {
        addMonitoredAppBlocking(INSTAGRAM, "Instagram", 30)
        addMonitoredAppBlocking(YOUTUBE, "YouTube", 30)
    }

    private fun TestScope.core(
        repository: ScreenTimeRepository,
        todayKey: TodayKey = today,
        onSessionChanged: ((SessionSnapshot?) -> Unit)? = null,
        onUsageTrackerDecision: ((SessionSnapshot) -> Unit)? = null,
    ) = MonitoringCore(
        repository = repository,
        todayKey = todayKey,
        selfPackageName = selfPkg,
        clock = MonotonicClock { currentTime },
        scope = this,
        onOverlayDecision = { decisions += it },
        onSessionChanged = onSessionChanged,
        onUsageTrackerDecision = onUsageTrackerDecision ?: { trackerDecisions += it },
    ).apply {
        // The core is inert until a service attaches it, exactly as AppContainer builds it. A
        // test that skipped this would watch a core that ignores every event and pass vacuously.
        attach()
    }

    @Test
    fun overlayFiresOnTheTickTheTotalReachesTheLimit() = runTest {
        val repo = repository()
        repo.recordUsageSeconds(INSTAGRAM, 29 * 60L, today.todayIso())
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        assertTrue(decisions.isEmpty(), "one minute under the limit is not over the limit")

        advanceTimeBy(59_000L)
        assertTrue(decisions.isEmpty(), "still under one second before the crossing")

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, decisions.size)
        assertEquals(INSTAGRAM, decisions[0].packageName)
        assertEquals(1_800L, decisions[0].usageSeconds)
        assertEquals(1_800L, decisions[0].limitSeconds)
    }

    @Test
    fun enteringAnAlreadyOverAppFiresImmediatelyAndStartsNoTicker() = runTest {
        val repo = repository()
        repo.recordUsageSeconds(INSTAGRAM, 30 * 60L, today.todayIso())
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)

        assertEquals(1, decisions.size, "an app over its limit must be announced on entry")
        assertNull(core.activeTick, "there is nothing left to watch for, so nothing should tick")
    }

    @Test
    fun usageKeepsAccruingAfterTheOverlayFires() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(1_800_000L)
        runCurrent()
        assertEquals(1, decisions.size)

        advanceTimeBy(2_400_000L)
        core.onForegroundChange(LAUNCHER)

        assertEquals(4_200L, repo.usage.value[INSTAGRAM], "the 40 minutes after the overlay are usage too")
        assertEquals(1, decisions.size)
    }

    @Test
    fun oneOverlayPerEntry() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(1_800_000L)
        advanceTimeBy(3_600_000L)
        assertEquals(1, decisions.size, "an hour past the limit is not a second notice")

        core.onForegroundChange(LAUNCHER)
        core.onForegroundChange(INSTAGRAM)
        assertEquals(2, decisions.size, "re-entering an over-limit app announces it again")
    }

    @Test
    fun aSubMinuteSessionIsRecordedExactly() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(30_000L)
        core.onForegroundChange(LAUNCHER)

        assertEquals(30L, repo.usage.value[INSTAGRAM])
        assertEquals(1, repo.sessions.size)
    }

    @Test
    fun anInAppDialogDoesNotSplitTheSession() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(20_000L)
        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(10_000L)
        core.onForegroundChange(LAUNCHER)

        assertEquals(30L, repo.usage.value[INSTAGRAM], "the time before the dialog is still this session's")
        assertEquals(1, repo.sessions.size, "one contiguous run is one write")
    }

    @Test
    fun screenOffEndsTheSessionAndRecordsElapsed() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(45_000L)
        core.onForegroundChange(null)

        assertEquals(45L, repo.usage.value[INSTAGRAM])
    }

    @Test
    fun theClockAloneDecidesTheTotalNotTheTickCount() = runTest {
        // The deep-sleep guard. A doze stalls the ticker without moving the clock this core reads,
        // so the total must come from the clock and never from how many ticks have gone by. A
        // counter-based implementation fails this; a start-timestamp one cannot.
        val repo = repository()
        var now = 0L
        val core = MonitoringCore(
            repository = repo,
            todayKey = today,
            selfPackageName = selfPkg,
            clock = MonotonicClock { now },
            scope = this,
            onOverlayDecision = { decisions += it },
            tickIntervalMillis = 1_000L,
        ).apply { attach() }

        core.onForegroundChange(INSTAGRAM)
        now = 29 * 60_000L
        advanceTimeBy(1_000L)
        assertTrue(decisions.isEmpty(), "the clock says 29 minutes, so it is 29 minutes")

        now = 30 * 60_000L
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, decisions.size)
    }

    @Test
    fun unmonitoredAndDisabledAppsOpenNoSession() = runTest {
        val repo = repository()
        repo.setMonitoringEnabledBlocking(INSTAGRAM, false)
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        assertNull(core.activeTick)

        core.onForegroundChange(LAUNCHER)
        advanceTimeBy(60_000L)
        core.onForegroundChange(null)

        assertTrue(repo.sessions.isEmpty())
    }

    @Test
    fun theSelfPackageClosesThePreviousSessionAndOpensNone() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(60_000L)
        core.onForegroundChange(selfPkg)

        assertEquals(60L, repo.usage.value[INSTAGRAM], "leaving for Meotime is still leaving")
        assertNull(repo.usage.value[selfPkg], "Meotime never counts itself")
        assertNull(core.activeTick)
    }

    @Test
    fun aFailedWriteStillLetsTheNextAppOpenItsSession() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(60_000L)
        repo.failOnRecord = true
        core.onForegroundChange(LAUNCHER)

        assertTrue(repo.usage.value.isEmpty(), "the failed write persisted nothing")

        core.onForegroundChange(INSTAGRAM)
        assertNotNull(core.activeTick, "one database error must not stop tracking the next app")
    }

    @Test
    fun aLimitRaisedBeforeReentryIsHonoured() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(20 * 60_000L)
        core.onForegroundChange(LAUNCHER)
        assertEquals(1_200L, repo.usage.value[INSTAGRAM])

        repo.updateDailyLimitBlocking(INSTAGRAM, 60)
        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(25 * 60_000L)

        assertTrue(decisions.isEmpty(), "1200 + 1500 is under the new 3600-second limit")
    }

    @Test
    fun detachStopsEverythingAndAttachResumes() = runTest {
        val repo = repository()
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        assertEquals(1, seen.size, "the session detach() abandons opened normally")

        core.detach()
        assertNull(core.activeTick, "teardown must be able to stop the ticker synchronously")
        // The documented contract on onSessionChanged: detach() is teardown, so the listener is
        // going away with the service and its notification. A close reported here would be received
        // by something that is already being destroyed.
        assertEquals(1, seen.size, "detach() must not publish the close it skips")

        advanceTimeBy(3_600L)
        core.onForegroundChange(LAUNCHER)
        assertTrue(decisions.isEmpty(), "a detached core ignores foreground changes")

        core.attach()
        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(1_800_000L)
        runCurrent()
        assertEquals(1, decisions.size, "the service can reconnect to the same core")
    }

    @Test
    fun sessionOpenedFiresTheSnapshot() = runTest {
        val repo = repository()
        repo.recordUsageSeconds(INSTAGRAM, 600L, today.todayIso())
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)

        assertEquals(1, seen.size)
        val snapshot = seen[0]
        assertNotNull(snapshot)
        assertEquals(INSTAGRAM, snapshot.packageName)
        assertEquals("Instagram", snapshot.appName)
        // Pinned because every liveSeconds assertion below is made at zero elapsed, where a wrong
        // start time cancels out and cannot be observed. The field is the base every running total
        // a notification shows is measured from, so it is worth one assertion of its own.
        assertEquals(currentTime, snapshot.startedAtMillis)
        assertEquals(600L, snapshot.storedSeconds)
        assertEquals(1_800L, snapshot.limitSeconds)
        // Zero elapsed, so the live total is exactly the stored total: liveSeconds is a running
        // total that already includes today's earlier usage, not just time spent in this session.
        assertEquals(600L, snapshot.liveSeconds(currentTime))
    }

    @Test
    fun theSnapshotCountsTheSameSecondsTheCoreEnforced() = runTest {
        // SessionSnapshot.liveSeconds is a copy of the core's own private arithmetic, and the only
        // way to tell the copy from the original is to compare the two at a moment when the clock
        // has moved. The overlay decision is that moment: it carries the total the core actually
        // enforced, so if the copy ever drifts, a notification built from the snapshot would report
        // a running total the limit was never applied to.
        val repo = repository()
        repo.recordUsageSeconds(INSTAGRAM, 29 * 60L, today.todayIso())
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(60_000L)
        runCurrent()

        assertEquals(1, decisions.size)
        assertEquals(decisions[0].usageSeconds, seen[0]!!.liveSeconds(currentTime))
    }

    @Test
    fun anOverLimitEntryStillFiresTheSnapshot() = runTest {
        val repo = repository()
        repo.recordUsageSeconds(INSTAGRAM, 30 * 60L, today.todayIso())
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)

        assertEquals(1, seen.size, "the immediate over-limit branch must not swallow the open")
        assertEquals(1_800L, seen[0]!!.storedSeconds)
    }

    @Test
    fun sessionClosedFiresNull() = runTest {
        val repo = repository()
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(20_000L)
        core.onForegroundChange(LAUNCHER)

        assertEquals(listOf(true, false), seen.map { it != null })
    }

    @Test
    fun aCloseWithNoOpenSessionFiresNothing() = runTest {
        val repo = repository()
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(LAUNCHER)
        advanceTimeBy(1_000L)
        core.onForegroundChange(LAUNCHER)

        assertTrue(seen.isEmpty(), "no session was open, so nothing changed")
    }

    @Test
    fun aSubSecondCloseStillFiresTheClose() = runTest {
        val repo = repository()
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        core.onForegroundChange(LAUNCHER)

        assertEquals(listOf(true, false), seen.map { it != null }, "zero elapsed is still a state change")
        assertTrue(repo.usage.value.isEmpty())
    }
    @Test
    fun sessionCloseRecordsTheWallClockSpanAlongsideTheMonotonicDelta() = runTest {
        val repo = repository()
        var wallNow = 1_700_000_000_000L
        val core = MonitoringCore(
            repository = repo,
            todayKey = today,
            selfPackageName = selfPkg,
            clock = MonotonicClock { currentTime },
            wallClock = WallClock { wallNow },
            scope = this,
            onOverlayDecision = { decisions += it },
        ).apply { attach() }

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(30_000L)
        wallNow += 30_000L
        core.onForegroundChange(LAUNCHER)

        val session = repo.sessions.single()
        assertEquals(INSTAGRAM, session.packageName)
        assertEquals(30L, session.deltaSeconds)
        assertEquals(1_700_000_000_000L, session.startedAtEpochMillis)
        assertEquals(1_700_000_030_000L, session.endedAtEpochMillis)
    }

    @Test
    fun noLimitDayRecordsUsageButNeverOverlays() = runTest {
        // `WeeklyLimits()` is the all-null schedule — "no limit on any day" — not the daily limit.
        val repo = FakeRepository().apply {
            addMonitoredAppWithWeeklyLimitsBlocking(INSTAGRAM, "Instagram", WeeklyLimits())
        }
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        assertNotNull(seen.last())
        assertNull(seen.last()!!.limitSeconds, "an all-null schedule means no limit today")
        assertNull(core.activeTick, "a no-limit day has nothing to tick for")

        advanceTimeBy(2 * 60 * 60_000L)
        assertTrue(decisions.isEmpty(), "two hours on an unlimited app is not a crossing")

        core.onForegroundChange(LAUNCHER)
        assertEquals(7200L, repo.usage.value[INSTAGRAM])
    }

    @Test
    fun sessionCrossingMidnightReopensWithTheNewDaysLimit() = runTest {
        val key = MutableFakeTodayKey("2026-09-28") // a Monday: 30 minutes
        val repo = FakeRepository().apply {
            addMonitoredAppWithWeeklyLimitsBlocking(INSTAGRAM, "Instagram", WeeklyLimits(monday = 30))
        }
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, todayKey = key, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        assertEquals(1_800L, seen.last()!!.limitSeconds, "Monday is limited to 30 minutes")
        assertNotNull(core.activeTick)

        advanceTimeBy(60_000L) // a minute on Monday, under the limit
        key.date = "2026-09-29" // Tuesday: not limited

        advanceTimeBy(1_000L)
        runCurrent()

        assertTrue(decisions.isEmpty(), "Tuesday is not limited, so no overlay may fire")
        assertNull(core.activeTick, "a no-limit day starts no ticker")
        assertNotNull(seen.last())
        assertNull(
            seen.last()!!.limitSeconds,
            "the snapshot published after the flip carries the new day's limit",
        )

        advanceTimeBy(2 * 60 * 60_000L)
        runCurrent()
        assertTrue(decisions.isEmpty(), "Tuesday's lack of a rule must not leak back to Monday's")
    }

    /**
     * Final review #2: createSession suspends on repository reads during rollover. If another
     * app's foreground switch claims the slot in that window, the rollover must not revive the old
     * app or start a second ticker over the new session.
     */
    @Test
    fun foregroundSwitchDuringMidnightRolloverIsNotOverwritten() = runTest {
        val key = MutableFakeTodayKey("2026-09-28") // Monday
        val delegate = FakeRepository().apply {
            addMonitoredAppWithWeeklyLimitsBlocking(INSTAGRAM, "Instagram", WeeklyLimits(monday = 30))
            addMonitoredAppBlocking(YOUTUBE, "YouTube", 30)
        }
        val repo = GatedRolloverReadRepository(delegate, INSTAGRAM)
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, todayKey = key, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(60_000L)
        key.date = "2026-09-29" // Tuesday
        repo.armed = true

        advanceTimeBy(1_000L)
        runCurrent() // rollover reaches createSession and parks on the gate

        core.onForegroundChange(YOUTUBE) // another app claims the slot during the suspension

        repo.gate.complete(Unit)
        runCurrent()

        assertEquals(YOUTUBE, seen.last()!!.packageName)
        assertNotNull(core.activeTick)
        assertTrue(decisions.isEmpty())
    }

    @Test
    fun aLimitStartingOnTheNewDayStartsTickingAndFiresOnce() = runTest {
        val key = MutableFakeTodayKey("2026-09-28") // a Monday: not limited
        val repo = FakeRepository().apply {
            addMonitoredAppWithWeeklyLimitsBlocking(INSTAGRAM, "Instagram", WeeklyLimits(tuesday = 30))
        }
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, todayKey = key, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)
        assertNull(seen.last()!!.limitSeconds, "Monday is not limited")
        assertNull(core.activeTick)

        advanceTimeBy(60_000L)
        key.date = "2026-09-29" // Tuesday: limited to 30 minutes

        // Monday's session ends and the same app re-enters on Tuesday: a new session opens.
        core.onForegroundChange(LAUNCHER)
        core.onForegroundChange(INSTAGRAM)

        assertEquals(1_800L, seen.last()!!.limitSeconds, "the Tuesday session carries Tuesday's limit")
        assertNotNull(core.activeTick, "the limited new day starts a ticker")

        advanceTimeBy(30 * 60_000L)
        runCurrent()
        assertEquals(1, decisions.size, "the new day's limit fires once")
        assertEquals(INSTAGRAM, decisions[0].packageName)
    }

    @Test
    fun trackerDecisionFiresForAnUnderLimitEntry() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)

        val frame = trackerDecisions.single()
        assertEquals(INSTAGRAM, frame.packageName)
        assertEquals("Instagram", frame.appName)
        assertEquals(0L, frame.storedSeconds)
        assertEquals(1_800L, frame.limitSeconds)
        assertTrue(decisions.isEmpty(), "under the limit is not a blocker decision")
    }

    @Test
    fun alreadyOverEntryFiresBlockerWithoutTrackerDecision() = runTest {
        val repo = repository()
        repo.recordUsageSeconds(INSTAGRAM, 30 * 60L, today.todayIso())
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)

        assertEquals(1, decisions.size)
        assertTrue(trackerDecisions.isEmpty(), "an already-over entry must not show the tracker first")
    }

    @Test
    fun noLimitDayFiresNoTrackerDecision() = runTest {
        val repo = FakeRepository().apply {
            addMonitoredAppWithWeeklyLimitsBlocking(INSTAGRAM, "Instagram", WeeklyLimits())
        }
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)

        assertTrue(trackerDecisions.isEmpty())
        assertNull(core.activeTick)
    }

    @Test
    fun midnightRolloverFiresTrackerUnderNewDay() = runTest {
        val key = MutableFakeTodayKey("2026-09-28")
        val repo = FakeRepository().apply {
            addMonitoredAppWithWeeklyLimitsBlocking(INSTAGRAM, "Instagram", WeeklyLimits(monday = 30, tuesday = 30))
        }
        val core = core(repo, todayKey = key)

        core.onForegroundChange(INSTAGRAM)
        advanceTimeBy(60_000L)
        key.date = "2026-09-29"
        advanceTimeBy(1_000L)
        runCurrent()

        assertEquals(2, trackerDecisions.size, "one for Monday, one for the reopened Tuesday session")
        assertTrue(decisions.isEmpty())
    }

    @Test
    fun overlayDisabledAppSkipsTrackerDecisionButStillEnforcesLimit() = runTest {
        val repo = repository()
        repo.setAppOverlayEnabledBlocking(INSTAGRAM, false)
        val seen = mutableListOf<SessionSnapshot?>()
        val core = core(repo, onSessionChanged = { seen += it })

        core.onForegroundChange(INSTAGRAM)

        assertEquals(1, seen.size, "session still opens")
        assertEquals(false, seen[0]!!.overlayEnabled)
        assertTrue(trackerDecisions.isEmpty(), "per-app overlay off must suppress tracker pill")
        assertNotNull(core.activeTick, "limit enforcement still ticks")

        advanceTimeBy(1_800_000L)
        runCurrent()
        assertEquals(1, decisions.size, "limit blocker still fires")
        assertEquals(1_800L, decisions[0].usageSeconds)

        advanceTimeBy(60_000L)
        core.onForegroundChange(LAUNCHER)
        assertEquals(1_860L, repo.usage.value[INSTAGRAM], "usage still recorded after overlay decision suppressed")
    }

    @Test
    fun overlayEnabledAppEmitsTrackerDecisionWithFlag() = runTest {
        val repo = repository()
        val core = core(repo)

        core.onForegroundChange(INSTAGRAM)

        val frame = trackerDecisions.single()
        assertEquals(true, frame.overlayEnabled)
    }
}
