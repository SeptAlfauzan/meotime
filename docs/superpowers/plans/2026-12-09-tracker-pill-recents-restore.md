# Tracker Pill Recents Restore Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Compact usage pill reappears within one publish tick (≤1s) after returning from Overview/recents, instead of staying gone until fresh reopen.

**Architecture:** `OverlayManager` self-heals its tracker window: an attach-state listener and a render-time `isAttachedToWindow` guard clear stale view refs left by system detach during recents, then the existing create path installs a fresh `ComposeView` on the next frame. Core session, poll loop, accounting, tracker controller, and blocker are untouched — session stays alive through recents (user-verified: blocker still fires at limit).

**Tech Stack:** Kotlin, Android `WindowManager`/`ComposeView`, existing `./gradlew test` host suites.

**Spec:** `docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md`

## Global Constraints

- File: `androidApp/.../monitoring/OverlayManager.kt` only (expected).
- No poll loop, `MonitoringCore`, usage accounting, tracker controller, or blocker changes.
- All tracker handling stays on main thread (existing `runOnMain` confinement).
- Do not call `removeView` on an already-detached view.
- Detach clearing must identity-check current `trackerView`; never clear a newer view installed after hide/reopen.
- `addOnAttachStateChangeListener` (API 12+) / `isAttachedToWindow` (API 19+) fine at minSdk 28.

## Review Focus

- Rapid publish right after first `addView` (tap pill immediately on open): freshly added view may not report attached yet — heal must not thrash recreate/remove every frame. Expected: pill stable, expand/collapse works.
- Detach callback for an old view firing after hide+reopen installed a new view: must not clear new view's refs. Expected: pill stable after quick close/reopen.
- Long stay in recents with session alive (publishes continue): recreation attempts may loop ~1/s or flash pill over recents. Expected: no crash/flicker beyond accepted cosmetic tradeoff; pill correct on return.
- Heal must not resurrect pill after session close or limit crossing: `renderTracker(null)` ordering preserved. Expected: closed app stays pill-less; crossing swaps to blocker; already-over open shows blocker only.
- Recreated view after heal: icon wrong/missing or expanded size drift. Expected: correct app icon, correct compact/expanded size for current frame.

---

### Task 1: Tracker window self-heal in OverlayManager

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt:185-263` (`renderTrackerOnMain`, `createTrackerViewOnMain`), `:281-295` (`removeTrackerOnMain` read-only reference)
- Modify: `docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md:4` (status line only)
- Test: `./gradlew test` (existing host suites) + manual device checklist (no `androidTest`/WindowManager host harness exists)

**Interfaces:**
- Consumes: `TrackerFrame` (`shared/.../monitoring/UsageTrackerController.kt:12`), `OverlayManager.renderTracker(frame: TrackerFrame?)`, existing fields `trackerView/trackerParams/trackerExpanded/trackerIcon/iconPackageName/iconJob`, existing `createTrackerViewOnMain(frame): Boolean` addView try/catch (leaves `trackerView == null` on failure — preserve).
- Produces: no new public API. New private `clearStaleTrackerViewOnMain(detachedView: ComposeView)` used by listener + render guard.

- [ ] **Step 1: Update spec status**

In `docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md:4`, change `**Status:** Draft — awaiting user approval` to `**Status:** Approved (user approved in chat)`.

- [ ] **Step 2: Implement stale-view clearing + detach listener in `OverlayManager.kt`**

Add private helper (clears view-identity refs only; deliberately keeps `trackerFrame`, `trackerIcon`, `iconPackageName`, `iconJob` so recreated view re-reads same Compose state/icon without reload):

```kotlin
private fun clearStaleTrackerViewOnMain(detachedView: ComposeView) {
    if (trackerView !== detachedView) return
    trackerView = null
    trackerParams = null
    trackerExpanded = null
}
```

In `createTrackerViewOnMain`'s `ComposeView.apply { }` (before `setContent`), register:

```kotlin
addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
    override fun onViewAttachedToWindow(v: View) = Unit
    override fun onViewDetachedFromWindow(v: View) {
        Log.w(TAG, "Tracker window detached for ${trackerFrame?.packageName}")
        clearStaleTrackerViewOnMain(v as ComposeView)
    }
})
```

Import `android.view.View`. Do not call `removeView` in detach path.

- [ ] **Step 3: Add render-time stale guard in `renderTrackerOnMain`**

Before existing `if (trackerView == null && !createTrackerViewOnMain(frame)) return` (line 190), insert:

```kotlin
val currentView = trackerView
if (currentView != null && !currentView.isAttachedToWindow) {
    Log.w(TAG, "Tracker view stale, recreating for ${frame.packageName}")
    clearStaleTrackerViewOnMain(currentView)
}
```

Leave frame publish, expanded resize, icon-load paths, `removeTrackerOnMain`, blocker `showOnMain`/`dismissOnMain` unchanged.

- [ ] **Step 4: Run existing test suites**

Run: `./gradlew test`
Expected: PASS (all host suites; no shared-module changes).

- [ ] **Step 5: Manual on-device verification**

Install debug build on device with usage access + overlay granted, one monitored app limit ~2 min:

1. Open app under limit: pill shows, numbers tick; tap pill immediately (rapid publish) — expands, no flicker/recreate loop; tap again collapses.
2. Overview round-trip, short stay (<2s) and long stay (>10s): pill returns ≤1s after tap-back, numbers continue, tap expand/collapse works, icon is correct app.
3. Long recents stay: no crash; note any pill flashing over recents (accepted tradeoff, log if severe).
4. Keep using app past limit: pill hides, “Time's up” blocker appears.
5. Exit app (pill gone), reopen already-over-limit app: blocker only, no pill flash; quick hide/reopen cycle keeps pill stable.
6. `adb logcat -s MeotimeOverlay`: detach + stale-recreate lines correlate with round-trips; no repeated “Tracker not shown” spam in normal attached use.

If Step 5.1 shows recreate thrash on freshly added view, stop and report — do not add attach-timing flags without revisiting spec.

- [ ] **Step 6: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt docs/superpowers/specs/2026-12-09-tracker-pill-recents-restore-design.md docs/superpowers/plans/2026-12-09-tracker-pill-recents-restore.md
git commit -m "fix: restore tracker pill after recents return"
```
