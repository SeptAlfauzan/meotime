# Tracker Pill Recents Restore — Short Design

**Date:** 2026-12-09
**Status:** Approved (user approved in chat)
**Scope:** Small change (Android overlay host only)

## Intent

Compact usage pill disappears after an Overview/recents round-trip on a restricted app still under its limit. Pill stays gone until fresh reopen. Restore pill after returning via recents.

## Evidence

- User verified: after recents round-trip with pill gone, “Time's up” blocker still fires at limit. Core session + ticker stayed alive.
- Session close+reopen would clear `trackerView` via `removeTrackerOnMain` and recreate pill — so session likely never closed during round-trip.
- `OverlayManager.renderTrackerOnMain` trusts non-null `trackerView` (`OverlayManager.kt:190`); no attach-state handling exists. Consistent mechanism: system detaches/hides tracker window during recents, subsequent 1s publishes write Compose state to detached view, no recreation.
- Exact system remover unknown across OEMs. Fix must self-heal regardless of remover, and log for on-device correlation.

## Goals / non-goals / anti-goals

- Goal: pill reappears within one publish tick (≤1s) after recents return, with correct live usage, tap/expand/collapse still working.
- Goal: limit crossing after round-trip still swaps pill → blocker.
- Non-goal: blocker window lifecycle (same stale-view guard in `showOnMain` left unchanged; pill bug only).
- Non-goal: poll loop, `MonitoringCore`, usage accounting, tracker controller changes.
- Anti-goal: recorded usage or blocker behavior changes. Anti-goal: per-second window rebuild churn in normal attached operation.

## Approaches

- **A — OverlayManager self-heal (picked).** Detect detached tracker view, clear stale refs, recreate on next frame. Targeted at proven-alive session; no accounting risk.
- **B — Core recents-aware close/reopen.** Rejected: depends on SystemUI/`RESUMED` events evidence suggests absent/net-zero on device; recents time risks billing to restricted app; wide test surface.
- **C — Fresh view per session-open / periodic rebuild.** Rejected: no session-open fires on recents return; per-second rebuild causes flicker/icon reload/churn.

## Design

File: `androidApp/.../monitoring/OverlayManager.kt` only (expected).

### Detach handling
- Tracker `ComposeView` created in `createTrackerViewOnMain` registers `OnAttachStateChangeListener`.
- On detach, if detached view is still current `trackerView`, clear stale view-identity state (`trackerView`, `trackerParams`, `trackerExpanded`) so next frame recreates. Do not call `removeView` on already-detached view. Listener identity check must not clear a newer view installed after hide/reopen races.
- All handling stays on main thread (existing `runOnMain` confinement; attach callbacks fire on main).

### Render-time guard
- `renderTrackerOnMain`: non-null `trackerView` that `!isAttachedToWindow` treated as absent — clear same stale refs, recreate fresh view in same call, then publish frame as today (`trackerFrame = frame`, expanded sizing, icon load path unchanged).
- APIs (`addOnAttachStateChangeListener`, `isAttachedToWindow`) available since API 12/19; minSdk 28 fine.

### Hide/blocker paths unchanged
- `renderTracker(null)` / `removeTrackerOnMain` behavior preserved.
- Blocker `showOnMain`/`dismissOnMain` untouched.

### Logging
- Log heal recreation with package name (existing `MeotimeOverlay` tag) so detach hypothesis can be confirmed on device via logcat. Existing `addView` failure logging retained.

### Known tradeoff (accepted with Approach A)
- Publishes continue while user stays in recents (session alive). Recreation attempts there may show pill over recents briefly, or system may hide/remove again and self-heal repeats. No crash/perf risk expected; visual oddity confined to recents screen. If on-device check shows unacceptable flicker over recents, revisit with foreground-aware gating as follow-up.

## Tests / verification

- `./gradlew test` passes (core/controller suites expected unaffected; no shared-module changes).
- No `androidTest` source set exists for `OverlayManager`/`WindowManager`; manual on-device verification is the gate:
  1. Under-limit restricted app: pill shows, numbers live, tap expands/collapses.
  2. Overview round-trip (short stay and long stay): pill returns ≤1s after tap-back, numbers continue correctly, tap still expands/collapses.
  3. Keep using app: crossing limit swaps pill → blocker.
  4. Already-over-limit open: blocker only, no pill flash.
  5. Logcat: detach/heal log correlates with round-trip.
- Builder may extract a pure stale-check decision for host testing only if clean; not required.

## Left to builder

- Exact field-clearing set in detach handler vs render-time guard (invariants above govern), preserving icon state/reload correctness for recreated view.
- Log message wording.

## Revision — B′ recents-return reconstruction (supersedes hypothesis above)

Emulator evidence (AOSP Android 16, Approach A installed): pill shows on fresh open, still gone after recents return, zero detach/heal logs. `dumpsys usagestats`: launcher `RESUMED` at recents press closed session (notification Idle, window removed via normal hide); launcher `PAUSED` at return with **no app `RESUMED` generated** (quickswitch return bypasses UsageStats). Intent launch does generate `RESUMED`. Home exit generates app `PAUSED`+`STOPPED`. Approach A retained as harmless complement only.

### B′ design (user approved in chat)

- Poll remembers last non-host foreground package. Host = resolved HOME package or `com.android.systemui`.
- Window ending: host `PAUSED` as last relevant event, parse → null, candidate present and not stopped in window → enqueue candidate instead of null. Core reopens session (fresh pill via existing path, or immediate blocker if over limit); recents dwell excluded (close at press, reopen at return).
- Candidate invalidated on any window containing `STOPPED(candidate)` while host foreground (task gone).
- Split windows covered: candidate update only on non-null non-host switches; candidate survives screen off/on (`startPolling` resets only `lastForeground`) so screen-off-in-recents → unlock → card return still reconstructs.
- Recents→other app (final non-null) and recents→home (host resumed) take normal paths; split recents→home may transiently reopen then close ~1s later.
- Blocker impact: normal paths unchanged; over-limit recents return shows blocker immediately (closes bypass).
- Files: `ForegroundEventParser.kt` pure decision helpers + host tests, `MonitoringForegroundService.kt` wiring. Core/controller/blocker untouched; A (`OverlayManager`) retained.

### Verification

- Host tests for decision helpers (return, stopped-suppress, home-split no-trigger, non-host no-trigger, resumed-final no-trigger, host identification).
- Emulator: recents return pill back (short/long), recents→other app normal, over-limit Drive blocker back on return, no pill flash persisting over home.
