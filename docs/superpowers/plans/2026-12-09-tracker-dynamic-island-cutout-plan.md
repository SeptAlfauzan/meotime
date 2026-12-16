# Tracker Dynamic Island Cutout Anchor Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Centre usage tracker pill vertically on top-edge punch-hole camera (Dynamic Island placement), expanded pill anchored to same top edge.

**Architecture:** Pure host-testable anchor helper (`CutoutAnchor.kt`, plain px ints, `ForegroundEventParser.kt` pattern) computes pill Y from reduced cutout rects. `OverlayManager` reads platform `DisplayCutout`, adds `FLAG_LAYOUT_IN_SCREEN` so `y` is physical-from-screen-top, applies anchor at creation and on 1s tick only when changed. Fallback (no qualifying cutout) preserves today's visual top via system status-bar dimen + 10dp.

**Tech Stack:** Kotlin, Android `WindowManager`/`DisplayCutout` (API 28+), existing `./gradlew test` host suites (kotlin.test, no Robolectric needed for helper).

**Spec:** `docs/superpowers/specs/2026-12-09-tracker-dynamic-island-cutout-design.md`

## Global Constraints

- Files: `androidApp/.../monitoring/OverlayManager.kt` + new `CutoutAnchor.kt` in same package + its JVM test. No `shared` composable, blocker, `MonitoringCore`, controller, or poll-loop changes.
- Approach A1: X stays `CENTER_HORIZONTAL`; only Y moves. No expand/collapse morph animation added.
- minSdk 28 (`gradle/libs.versions.toml:4`); `DisplayCutout` APIs (28+) safe unguarded, API 30+ calls version-gated.
- All tracker work stays on main thread (existing `runOnMain` confinement).
- Anchor applies only for top-edge cutout in portrait; all other cases fallback to today's visual position (+10dp below status frame), expressed physical-from-top.
- `updateViewLayout` + anchor log only when applied Y changes — no per-tick churn/spam (ticks arrive every 1s).
- If device verification (§ Task 2 Step 5) shows baseline/source assumption wrong, stop and report — do not silently ship fallback-only or offset-hack behaviour.

## Review Focus

- Coordinate baseline wrong (display-space rect vs window-frame `y`, status-bar offset): pill centred on status bar, not camera hole. Expected: hole inside black pill near vertical centre. Pinned by Task 2 Step 5.1 screenshot check.
- No-cutout device pill jumps up by status-bar height after `FLAG_LAYOUT_IN_SCREEN`: fallback physical equivalence broken. Expected: identical to pre-change build. Pinned by Task 2 Step 5.3 compare.
- Rotation to landscape (hole on long edge): canonical/display rect misread puts pill mid-screen. Expected: fallback top position in landscape, island restored in portrait. Pinned by Task 1 band/safe-inset tests + Task 2 Step 5.2.
- Expanded tap jump: top edge shifts on expand/collapse due clamped centring. Expected: Y identical compact↔expanded. Pinned by Task 1 (helper ignores expanded state by construction) + Task 2 Step 5.1 tap check.
- Per-tick churn: `updateViewLayout`/log every 1s tick with unchanged anchor → flicker/battery/log spam. Expected: no call, no log when Y unchanged. Pinned by Task 2 Step 3 change-guard (code-review check; no WindowManager host harness).

---

### Task 1: Pure cutout anchor helper + JVM tests

**Files:**
- Create: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchor.kt`
- Create: `androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchorTest.kt`
- Modify: `docs/superpowers/specs/2026-12-09-tracker-dynamic-island-cutout-design.md:4` (status line only)

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `internal data class CutoutRectPx(val top: Int, val bottom: Int)`
  - `internal fun trackerAnchorYpx(rects: List<CutoutRectPx>, safeInsetTopPx: Int, fallbackYPx: Int, compactHalfHeightPx: Int, maxAnchorCenterYPx: Int): Int`
  - Rules: `safeInsetTopPx <= 0` or empty `rects` → `fallbackYPx`. Candidate = rect with smallest `top`. `centerY = (top + bottom) / 2` (integer). `centerY > maxAnchorCenterYPx` → `fallbackYPx`. Else `max(0, centerY - compactHalfHeightPx)`. Expanded state is not an input — top-anchor invariant by construction.

- [ ] **Step 1: Update spec status**

In `docs/superpowers/specs/2026-12-09-tracker-dynamic-island-cutout-design.md:4`, change `**Status:** Pending approval` to `**Status:** Approved (user approved in chat)`.

- [ ] **Step 2: Write failing tests in `CutoutAnchorTest.kt`**

Follow `ForegroundEventParserTest.kt` style (package `com.septaalfauzan.meotime.monitoring`, `kotlin.test`). Cases (px values literal):

```kotlin
@Test fun punchHoleRectCentresPillOnCamera() {
    // Hole 20..60px, centre 40px; half compact height 20px -> y=20
    assertEquals(20, trackerAnchorYpx(listOf(CutoutRectPx(20, 60)), safeInsetTopPx = 60,
        fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
}

@Test fun anchorClampsAtScreenTop() {
    // Notch centre 10px, half height 20px -> clamped 0, never negative
    assertEquals(0, trackerAnchorYpx(listOf(CutoutRectPx(0, 20)), safeInsetTopPx = 20,
        fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
}

@Test fun noRectsFallsBack() {
    assertEquals(99, trackerAnchorYpx(emptyList(), safeInsetTopPx = 0,
        fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
}

@Test fun sideCutoutWithZeroTopInsetFallsBack() {
    // Landscape hole: rect present, top inset 0 -> fallback even though rect centre near top of its band
    assertEquals(99, trackerAnchorYpx(listOf(CutoutRectPx(20, 60)), safeInsetTopPx = 0,
        fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
}

@Test fun centreBeyondTopBandFallsBack() {
    // Stale/canonical side-hole centre mid-screen -> fallback, pill never parks mid-screen
    assertEquals(99, trackerAnchorYpx(listOf(CutoutRectPx(380, 420)), safeInsetTopPx = 420,
        fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
}

@Test fun topmostRectWinsWhenSeveralPresent() {
    assertEquals(20, trackerAnchorYpx(
        listOf(CutoutRectPx(200, 240), CutoutRectPx(20, 60)), safeInsetTopPx = 60,
        fallbackYPx = 99, compactHalfHeightPx = 20, maxAnchorCenterYPx = 96))
}
```

- [ ] **Step 3: Run test to verify it fails**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests "*CutoutAnchorTest*"`
Expected: FAIL — unresolved `trackerAnchorYpx` / `CutoutRectPx`.

- [ ] **Step 4: Implement `CutoutAnchor.kt`**

Package `com.septaalfauzan.meotime.monitoring`. Local plain-px type (no `android.graphics.Rect`) so host tests need no Robolectric — same pattern as `RawUsageEvent` in `ForegroundEventParser.kt:10-13`. Add short KDoc: rects/safe-inset are display-space reduced values; caller owns portrait gate and fallback construction; expanded intentionally absent (same Y as compact).

```kotlin
internal data class CutoutRectPx(val top: Int, val bottom: Int)

internal fun trackerAnchorYpx(
    rects: List<CutoutRectPx>,
    safeInsetTopPx: Int,
    fallbackYPx: Int,
    compactHalfHeightPx: Int,
    maxAnchorCenterYPx: Int,
): Int {
    if (safeInsetTopPx <= 0 || rects.isEmpty()) return fallbackYPx
    val candidate = rects.minByOrNull { it.top } ?: return fallbackYPx
    val centerY = (candidate.top + candidate.bottom) / 2
    if (centerY > maxAnchorCenterYPx) return fallbackYPx
    return maxOf(0, centerY - compactHalfHeightPx)
}
```

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests "*CutoutAnchorTest*"`
Expected: PASS (6 tests).

- [ ] **Step 6: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchor.kt androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchorTest.kt docs/superpowers/specs/2026-12-09-tracker-dynamic-island-cutout-design.md
git commit -m "feat: add cutout anchor Y helper for tracker pill"
```

---

### Task 2: Wire anchor into OverlayManager tracker window

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt` (`trackerLayoutParams:281-295`, resize block in `renderTrackerOnMain:198-211`, `createTrackerViewOnMain` success/failure paths `:269-278`, `removeTrackerOnMain:305-319`)
- Test: `./gradlew test` + manual device checklist (Step 5; no `androidTest`/WindowManager host harness exists)

**Interfaces:**
- Consumes: Task 1 `trackerAnchorYpx(...)`, `CutoutRectPx`; existing `dpToPx(Float): Int` (`OverlayManager.kt:321`), fields `trackerView/trackerParams/trackerExpanded`, `runOnMain` confinement.
- Produces: no new public API. New private state `appliedAnchorYpx: Int?` (named distinctly from Task 1 top-level `trackerAnchorYpx()` — a same-named member property would shadow it inside the class) (last applied/logged anchor, null when hidden), private `currentTrackerAnchorYpx(): Int`, private cached `fallbackAnchorYpx` (lazy).

- [ ] **Step 1: Add cutout reading + fallback construction to `OverlayManager`**

Imports: `android.content.res.Configuration`, `android.os.Build`, `android.view.DisplayCutout` (only if named directly; otherwise omit). Add field near `trackerParams`:

```kotlin
/** Last applied anchor Y (physical px); null while hidden, also the log-dedup state. */
private var appliedAnchorYpx: Int? = null

/** Today's visual top expressed physical-from-top: status frame + fixed 10dp. */
private val fallbackAnchorYpx: Int by lazy {
    val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
    val statusPx = if (id > 0) context.resources.getDimensionPixelSize(id) else 0
    statusPx + dpToPx(10f)
}
```

Add helpers (single `@Suppress("DEPRECATION")` site):

```kotlin
@Suppress("DEPRECATION")
private fun currentDisplayCutout(): DisplayCutout? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.display?.cutout
    else windowManager.defaultDisplay.cutout

/** Physical-from-top pill Y. Portrait top-edge cutout anchors on camera; else fallback. */
private fun currentTrackerAnchorYpx(): Int {
    if (context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
        return fallbackAnchorYpx
    }
    val cutout = currentDisplayCutout() ?: return fallbackAnchorYpx
    return trackerAnchorYpx(
        rects = cutout.boundingRects.map { CutoutRectPx(it.top, it.bottom) },
        safeInsetTopPx = cutout.safeInsets.top,
        fallbackYPx = fallbackAnchorYpx,
        compactHalfHeightPx = dpToPx(20f),
        maxAnchorCenterYPx = dpToPx(48f),
    )
}
```

Rationale pinned for implementer: API 30+ uses `context.display` avoiding deprecated `defaultDisplay`; API 28–29 `defaultDisplay` not yet deprecated. Display-space rects + `FLAG_LAYOUT_IN_SCREEN` (Step 2) make `y` and `centerY` share physical-from-top baseline. 48dp band covers phone punch-hole centres (~16–32dp) and notch centres, excludes mid-screen centres. Do not add `expanded` parameter anywhere.

- [ ] **Step 2: Apply at creation, add `FLAG_LAYOUT_IN_SCREEN`, record applied anchor**

In `trackerLayoutParams(expanded)` (`OverlayManager.kt:281-295`):
- Flags: add `WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN` to existing `FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL`. Extend adjacent comment one line: layout-in-screen so `y` measures from physical screen top, matching display-space cutout rects.
- Replace `y = dpToPx(10f)` with `y = currentTrackerAnchorYpx()`. Gravity, cutout mode (`SHORT_EDGES`), sizes unchanged.

In `createTrackerViewOnMain`:
- Success path (after `trackerView = view`, `OverlayManager.kt:277`): set `appliedAnchorYpx = params.y` and `Log.i(TAG, "Tracker anchor y=${params.y} for ${frame.packageName}")`.
- Failure catch (`:271-275`): alongside existing `trackerExpanded = null; trackerParams = null`, add `appliedAnchorYpx = null`.

- [ ] **Step 3: Recompute per tick with single guarded `updateViewLayout`**

In `renderTrackerOnMain` resize block (`OverlayManager.kt:198-211`), replace condition/logic so width/height change and anchor change share one update, and unchanged tick makes no `WindowManager` call:

```kotlin
if (trackerExpanded != frame.expanded) {
    trackerExpanded = frame.expanded
    val view = trackerView
    val params = trackerParams
    val anchorY = currentTrackerAnchorYPx()
    if (view != null && params != null) {
        params.width = dpToPx(if (frame.expanded) 358f else 250f)
        params.height = dpToPx(if (frame.expanded) 110f else 40f)
        params.y = anchorY
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "Tracker resize failed for ${frame.packageName}", e)
        }
        if (appliedAnchorYpx != anchorY) {
            appliedAnchorYpx = anchorY
            Log.i(TAG, "Tracker anchor y=$anchorY for ${frame.packageName}")
        }
    }
}
```

Then add anchor-only refresh for ticks where expanded did not change (rotation while visible, within one 1s tick):

```kotlin
} else {
    val view = trackerView
    val params = trackerParams
    val anchorY = currentTrackerAnchorYPx()
    if (view != null && params != null && params.y != anchorY) {
        params.y = anchorY
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "Tracker anchor update failed for ${frame.packageName}", e)
        }
        appliedAnchorYpx = anchorY
        Log.i(TAG, "Tracker anchor y=$anchorY for ${frame.packageName}")
    }
}
```

Note for implementer: `currentTrackerAnchorYPx()` reads display cutout each tick — acceptable (1/s, system-cached display info); guard ensures no window call when unchanged. Preserve surrounding stale-view guard, frame publish, icon-load block exactly.

- [ ] **Step 4: Reset anchor state on hide**

In `removeTrackerOnMain` (`OverlayManager.kt:305-319`), alongside existing `trackerParams = null`, add `appliedAnchorYpx = null`. Blocker `showOnMain`/`dismissOnMain` untouched (blocker already full-screen with `FLAG_LAYOUT_IN_SCREEN`).

- [ ] **Step 5: Run tests, compile, and manual device verification**

Run: `./gradlew test`
Expected: PASS (includes Task 1 `CutoutAnchorTest`, all existing suites).

Install debug build on punch-hole device, usage access + overlay granted, one monitored app with limit set:

1. Portrait compact: screenshot — camera hole inside black pill near vertical centre, pill not centred on status-bar icons. Tap → expanded: top edge unmoved, grows down, camera near top inside black, headline clear of hole. Tap → collapse: same top.
2. Rotate to landscape with pill visible: pill returns to top fallback position (not mid-screen); rotate back to portrait: island anchor restored within ~1s. Logcat (`adb logcat -s MeotimeOverlay`) shows anchor line only on creation/Y-change, no per-second spam.
3. No-cutout emulator/device: pill position matches pre-change build (compare screenshots; fallback must not jump up by status-bar height).
4. Keep using app past limit: pill → blocker swap unchanged; reopen over-limit app: blocker only.
5. Large font scale (display/font size max): compact time text and expanded headline do not run under camera hole.
6. Notch device if available: pill fully on-screen (clamped), no crash.

Stop conditions — stop and report, do not improvise fixes:
- Pill offset from hole by roughly status-bar height, or anchor stuck at fallback on punch-hole device (`context.display` null/wrong display): baseline/source assumption wrong; report logcat anchor values + screenshot before changing mechanism.
- Text under hole at large font (Step 5.5): composable change needed, out of scope per spec — report.
- Status-shade pull-down or pill tap regresses from `FLAG_LAYOUT_IN_SCREEN`: report observed behaviour.

- [ ] **Step 6: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt docs/superpowers/plans/2026-12-09-tracker-dynamic-island-cutout-plan.md
git commit -m "feat: anchor tracker pill on camera cutout"
```
