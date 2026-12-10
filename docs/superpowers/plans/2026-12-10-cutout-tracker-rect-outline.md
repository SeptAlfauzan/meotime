# Cutout Tracker Rect Outline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Cutout outline tracker draws a literal bounding-rectangle outline with `2dp` gap instead of stadium/oval.

**Architecture:** Shared geometry change only for shape (`OutlinePadding 6dp → 2dp`, corner radius `0`), mirrored by Android box-extra constant `9dp → 5dp` at three call sites. Placement maths, gates, line mode, and pill tracker unchanged.

**Tech Stack:** Kotlin, Jetpack Compose (`shared` commonMain), Android `WindowManager` overlay (`androidApp`), Kotlin test.

**Spec:** `docs/superpowers/specs/2026-12-10-cutout-tracker-rect-outline-design.md`

## Global Constraints

- Gap between bounding-rect edge and stroke inner edge: exactly `2dp`.
- Stroke: `3dp`, unchanged. Total box extra: `5dp` per side, both axes.
- Corner radius: `0.dp` (literal rect).
- No `getCutoutPath()`; no new API-level branches (project `minSdk 28`).
- Shared padding+stroke and Android `dpToPx(...)` extra must stay in sync — both change in this plan, neither lands alone.
- Pill tracker (`trackerAnchorYpx`), line mode (`cutoutSize == null`), portrait/safe-inset/topmost-rect gates, screen clamp: unchanged.

## Review Focus

- Rect `top == 0` (Galaxy A33 waterdrop): window `y` clamps to `0`, top stroke at screen edge — expected fully visible `3dp` stroke from edge, no oval. Pinned by Task 2 manual gate.
- Tiny/degenerate hole: geometry already clamps centreline size at `0`; radius `0` must not break `left == right` collapse. Pinned by existing degenerate-canvas test, updated in Task 1.
- Square/circular punch-hole: sharp rect corners stick out diagonally — accepted trade-off, pinned by radius-`0` geometry assertions in Task 1.
- Shared/Android extra divergence (window ≠ painted box): pinned by Task 2 grep step plus A33 visual gap check.
- Line-mode regression (no qualifying hole): branch untouched; pinned by existing fallback tests run in Task 2.

---

### Task 1: Shared rect geometry (`2dp` gap, sharp corners)

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt:34-83,113-115`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutlineMathTest.kt`

**Interfaces:**
- Consumes: `CutoutOutlineSize(width: Dp, height: Dp)`, `cutoutOutlineBoxSize(...)`, `cutoutOutlineGeometry(canvasWidth, canvasHeight, stroke)` — signatures unchanged.
- Produces: `OutlinePadding = 2.dp`; `cutoutOutlineGeometry(...).cornerRadius == 0.dp` always; `cutoutCornerRadius` helper removed (sole caller was geometry — verify with grep before deleting).

- [ ] **Step 1: Write the failing tests**

In `CutoutTrackerOutlineMathTest`:
- Replace `cornerRadiusIsHalfOfSmallerDimension` with geometry assertions on canvas `38.dp × 38.dp`, stroke `3.dp`: `left/top == 1.5.dp`, `right/bottom == 36.5.dp`, `cornerRadius == 0.dp`, `startX == 19.dp`, `startY == 1.5.dp`. Same `0.dp` radius for `94.dp × 38.dp` and `170.dp × 42.dp` canvases.
- Update `outlineBoxSizeLeavesGapPlusStrokeAroundHole` (box = hole + `2 × (2dp + 3dp)`): `28×28 → 38×38`, `84×28 → 94×38`, `160×32 → 170×42`; comment `2dp gap`.
- Keep `outlineGeometryClampsDegenerateCanvas` unchanged.

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: FAIL — box sizes still `+18dp`, radius still half smaller dimension.

- [ ] **Step 3: Implement in `CutoutTrackerOutline.kt`**

- `OutlinePadding = 2.dp` (`:113`); `OutlineStroke` unchanged.
- `cutoutOutlineGeometry`: set `cornerRadius = 0.dp`; delete `cutoutCornerRadius` helper after grep confirms geometry was sole caller.
- `cutoutOutlinePath`: when `cornerRadius == 0f`, draw straight rectangle loop (move to start top-centre, `lineTo` four corners, `close()`) instead of `arcTo` sequence; non-zero path unchanged (unreachable after this change, kept minimal — builder may delete arcs if simpler and previews still compile).

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: PASS. Also `:shared:compileKotlinAndroid` (or host-test compile) PASS — previews in same file reference only `CutoutTrackerOutline`/`CutoutOutlineSize`, no signature change.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutlineMathTest.kt
git commit -m "feat: rect outline geometry with 2dp gap for cutout tracker"
```

### Task 2: Android mirror constant (`5dp` extra) + verification

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt` — `applyOutlineParams` (`dpToPx(9f)` spec), `trackerLayoutParams` (`val extraPx = dpToPx(9f)`), `currentOutlinePlacementPx` (`boxExtraPx = dpToPx(9f)`)
- Test: `androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchorTest.kt` (run only; explicit px params, no expectation change expected)

**Interfaces:**
- Consumes: Task 1 shared `OutlinePadding 2.dp + OutlineStroke 3.dp = 5.dp` extra.
- Produces: Android window box = hole + `2 × 5dp` per side at all three sites, matching painted box from Task 1.

- [ ] **Step 1: Change the three constants**

`dpToPx(9f) → dpToPx(5f)` at exactly the three sites above. No other `9f` in tracker path (grep `dpToPx(9f)` in `OverlayManager.kt` after edit → no matches).

- [ ] **Step 2: Run Android placement tests**

Run: `./gradlew :androidApp:testDebugUnitTest --tests '*CutoutAnchorTest'`
Expected: PASS unchanged (tests pass explicit `boxExtraPx`).

- [ ] **Step 3: Run full verification**

Run: `./gradlew test`
Expected: PASS (shared + androidApp host tests).

- [ ] **Step 4: Manual Galaxy A33 gate (human, on device)**

Install build, outline design on A33: sharp-corner rectangle hugs waterdrop bounding box, `2dp` clear gap rect-edge → stroke, top stroke visible at screen edge, progress advances clockwise from top-centre. Pill design + no-cutout line mode visually unchanged. If sharp corners look unusable, stop and report — radius softening is spec deviation, not silent tweak.

- [ ] **Step 5: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt
git commit -m "feat: android outline box extra 5dp to match rect geometry"
```
