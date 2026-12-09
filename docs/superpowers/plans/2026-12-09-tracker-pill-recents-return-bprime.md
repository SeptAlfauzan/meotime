# Tracker Pill Recents Return (B′) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Usage pill (or blocker, if over limit) returns after Overview/recents round-trip on AOSP-class devices where quickswitch return emits no `ACTIVITY_RESUMED` for the returned app.

**Architecture:** Poll loop remembers last non-host foreground package. A window ending host-`PAUSED`→null with candidate alive re-enqueues candidate, so core reopens session through existing paths. Pure decision helpers live in `ForegroundEventParser.kt` (host-tested); `MonitoringForegroundService` wires state. Approach A in `OverlayManager` (previous plan) kept as complement, committed with Task 2.

**Tech Stack:** Kotlin, Android `UsageStatsManager` poll (1s), JUnit host tests, emulator manual verification.

**Spec:** `docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md` (Revision section)

## Global Constraints

- No `MonitoringCore`, tracker controller, blocker, or notification changes.
- Recents dwell must not be billed: close at host resume (existing), reopen at host pause (new).
- Screen-restart (`startPolling`) resets candidate with `lastForeground`.
- Host = resolved HOME package ∪ `com.android.systemui`; resolution failure ⇒ systemui only (B′ inert-ish, current behavior preserved).
- Branch: `fix/tracker-pill-recents-return`. Never stage pre-existing dirty `androidApp/build.gradle.kts`.

## Review Focus

- Home-press split window `[app PAUSED]` (launcher `RESUMED` next window): must NOT reopen before-app package. Expected: normal close only.
- Swipe-away task from recents: candidate `STOPPED` invalidates; residual false reopen self-corrects ~1s on home resume. Expected: no persistent pill/session over home.
- Recents→other app: final non-null window takes normal path, B′ never fires. Expected: other app tracked, no spurious candidate session.
- Over-limit return: reopened session fires blocker immediately, pill does not flash first. Expected: blocker only.
- Screen off in recents → on: candidate reset, no stale reopen on first windows. Expected: poll behaves as today.

---

### Task 1: Pure recents-return decision helpers + tests

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/ForegroundEventParser.kt`
- Test: `androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/ForegroundEventParserTest.kt`

**Interfaces:**
- Consumes: existing `RawUsageEvent(eventType, packageName)`, `parseForegroundPackage(events)`.
- Produces:
  - `internal fun isRecentsHostPackage(packageName: String?, homePackageName: String?): Boolean`
  - `internal fun hasStoppedPackage(events: List<RawUsageEvent>, packageName: String): Boolean`
  - `internal fun recentsReturnPackage(events: List<RawUsageEvent>, foregroundPackage: String?, lastNonHostPackage: String?, homePackageName: String?): String?`

- [ ] **Step 1: Write failing tests**

Append to `ForegroundEventParserTest.kt` (helpers `resumed/paused/stopped` exist for resumed/paused; add `stopped(pkg)`):

```kotlin
@Test
fun hostPausedWindowReopensLastNonHost() {
    val events = listOf(paused("com.launcher"))
    assertEquals("com.a", recentsReturnPackage(events, "com.launcher", "com.a", "com.launcher"))
}
@Test
fun stoppedCandidateSuppressesReopen() {
    val events = listOf(stopped("com.a"), paused("com.launcher"))
    assertNull(recentsReturnPackage(events, "com.launcher", "com.a", "com.launcher"))
}
@Test
fun appPausedWindowDoesNotReopenPrevious() {
    // Home split window: candidate itself paused, foreground is candidate (non-host)
    val events = listOf(paused("com.a"))
    assertNull(recentsReturnPackage(events, "com.a", "com.b", "com.launcher"))
}
@Test
fun nonHostForegroundNeverTriggers() {
    val events = listOf(paused("com.b"))
    assertNull(recentsReturnPackage(events, "com.b", "com.a", "com.launcher"))
}
@Test
fun resumedFinalWindowNeverTriggers() {
    val events = listOf(paused("com.launcher"), resumed("com.b"))
    assertNull(recentsReturnPackage(events, "com.launcher", "com.a", "com.launcher"))
}
@Test
fun otherPackagePauseWhileHostForegroundNeverTriggers() {
    val events = listOf(paused("com.c"))
    assertNull(recentsReturnPackage(events, "com.launcher", "com.a", "com.launcher"))
}
@Test
fun hostIdentificationCoversHomeAndSystemUi() {
    assertTrue(isRecentsHostPackage("com.launcher", "com.launcher"))
    assertTrue(isRecentsHostPackage("com.android.systemui", "com.launcher"))
    assertTrue(isRecentsHostPackage("com.android.systemui", null))
    assertFalse(isRecentsHostPackage("com.a", "com.launcher"))
    assertFalse(isRecentsHostPackage(null, "com.launcher"))
}
@Test
fun stoppedLookupFindsPackage() {
    assertTrue(hasStoppedPackage(listOf(stopped("com.a")), "com.a"))
    assertFalse(hasStoppedPackage(listOf(paused("com.a")), "com.a"))
}
```

- [ ] **Step 2: Run test, verify RED**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests "*ForegroundEventParserTest*"`
Expected: FAIL — unresolved references `recentsReturnPackage`/`isRecentsHostPackage`/`hasStoppedPackage`/`stopped`.

- [ ] **Step 3: Implement helpers in `ForegroundEventParser.kt`**

```kotlin
internal fun isRecentsHostPackage(packageName: String?, homePackageName: String?): Boolean =
    packageName != null && (packageName == homePackageName || packageName == "com.android.systemui")

internal fun hasStoppedPackage(events: List<RawUsageEvent>, packageName: String): Boolean =
    events.any { it.eventType == UsageEvents.Event.ACTIVITY_STOPPED && it.packageName == packageName }

internal fun recentsReturnPackage(
    events: List<RawUsageEvent>,
    foregroundPackage: String?,
    lastNonHostPackage: String?,
    homePackageName: String?,
): String? {
    val candidate = lastNonHostPackage ?: return null
    if (!isRecentsHostPackage(foregroundPackage, homePackageName)) return null
    if (candidate == foregroundPackage) return null
    if (parseForegroundPackage(events) != null) return null
    if (hasStoppedPackage(events, candidate)) return null
    val lastRelevant = events.lastOrNull {
        it.eventType == UsageEvents.Event.ACTIVITY_RESUMED || it.eventType == UsageEvents.Event.ACTIVITY_PAUSED
    } ?: return null
    if (lastRelevant.eventType != UsageEvents.Event.ACTIVITY_PAUSED) return null
    if (lastRelevant.packageName != foregroundPackage) return null
    return candidate
}
```

- [ ] **Step 4: Run test, verify GREEN**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests "*ForegroundEventParserTest*"`
Expected: PASS (all parser tests incl. new).

- [ ] **Step 5: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/ForegroundEventParser.kt androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/ForegroundEventParserTest.kt
git commit -m "feat: add recents-return foreground decision"
```

### Task 2: Wire poll loop + commit Approach A

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/MonitoringForegroundService.kt:32-34,188-250,266-281`
- Already modified (previous plan, uncommitted): `OverlayManager.kt`
- Modify: `docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md` (Revision already appended), both plan files

**Interfaces:**
- Consumes Task 1 helpers; `PollWindow.Foreground` gains `events: List<RawUsageEvent>`, `PollWindow.NoSignal` becomes data class carrying `stoppedPackages: List<String>` (STOPPED-only windows stay signal-less for foreground purposes — treating them as null foreground would close live sessions on delayed in-app `STOPPED` — but loop still invalidates candidate from them).
- Produces: no new public API. Service fields `homePackageName: String?`, `lastNonHostForeground: String?`.

- [ ] **Step 1: Carry events in `PollWindow.Foreground`**

Change data class to `data class Foreground(val packageName: String?, val events: List<RawUsageEvent>)`; `queryForegroundPackage` returns `PollWindow.Foreground(parseForegroundPackage(events), events)`. Change `NoSignal` object to `data class NoSignal(val stoppedPackages: List<String>)`; no-signal return passes stopped packages in window: `events.filter { it.eventType == UsageEvents.Event.ACTIVITY_STOPPED }.mapNotNull { it.packageName }`. In loop `PollWindow.NoSignal` branch: invalidate candidate (`if (candidate != null && candidate in window.stoppedPackages) lastNonHostForeground = null`), then `continue` as today.

- [ ] **Step 2: Resolve home package + state fields**

Add fields `homePackageName`, `lastNonHostForeground`. In `onCreate`, resolve once:

```kotlin
homePackageName = packageManager.resolveActivity(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
    PackageManager.MATCH_DEFAULT_ONLY,
)?.activityInfo?.packageName
```

Do NOT reset `lastNonHostForeground` in `startPolling` (screen off/on in recents must retain candidate; refreshed on every non-host resume).

- [ ] **Step 3: Rewire poll-loop Foreground branch (lines 241-246)**

```kotlin
val next = window.packageName
val candidate = lastNonHostForeground
if (candidate != null && hasStoppedPackage(window.events, candidate)) {
    lastNonHostForeground = null
}
if (next == lastForeground) continue
val reopen = if (next == null) {
    recentsReturnPackage(window.events, lastForeground, lastNonHostForeground, homePackageName)
} else null
if (reopen != null) {
    lastForeground = reopen
    enqueueForegroundChange(reopen, myGeneration)
} else {
    if (next != null && !isRecentsHostPackage(next, homePackageName)) {
        lastNonHostForeground = next
    }
    lastForeground = next
    enqueueForegroundChange(next, myGeneration)
}
```

- [ ] **Step 4: Run all tests**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 5: Emulator verification (AOSP, Calendar overlay ON, Drive at limit)**

Install `:androidApp:assembleFreeDebug` APK. Clear logcat before each scenario; screenshot each stage.

1. Calendar open → pill; Overview → tap card back (short, then long >10s stay): pill back ≤2s (poll tick + reopen), numbers continue, icon correct, tap expand works.
2. Overview → open Drive from recents (Drive card): Drive tracked (blocker, already over), no Calendar pill flash persisting.
3. Drive open → blocker; Overview → tap Drive card back: blocker back immediately, no pill flash.
4. Overview → HOME: no pill persisting over home (transient ≤~2s acceptable if split-window, note it).
5. Quick close/reopen Calendar via launcher intent: pill normal (Approach A regression check, no stale logs spam).
6. Screen off while in recents, screen on, tap Calendar card back: pill back (candidate reset then re-established via host-pause window), no stale reopen to wrong app.

- [ ] **Step 6: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/MonitoringForegroundService.kt androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md docs/superpowers/plans/2026-12-09-tracker-pill-recents-restore.md docs/superpowers/plans/2026-12-09-tracker-pill-recents-return-bprime.md
git commit -m "fix: restore usage pill after recents return"
```
