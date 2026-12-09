# Cutout Tracker Outline Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a new outline-only tracker composable that traces the camera cutout shape with progress on cutout phones, and a full-width top progress line on no-cutout phones, leaving the current tracker untouched.

**Architecture:** One new file in shared `commonMain` beside the old tracker. Pure Dp/fraction helpers carry the testable maths; mode selection is the nullable cutout size (null = top-line mode). No host wiring, settings, or controller changes in this plan.

**Tech Stack:** Kotlin Multiplatform, Jetpack Compose Multiplatform 1.12.1, kotlin.test host tests (`:shared:testAndroidHostTest`), Gradle wrapper.

**Spec:** `docs/superpowers/specs/2026-12-09-cutout-tracker-outline-design.md`

## Global Constraints

- Old design untouched: no edits to `UsageTrackerOverlayScreen.kt`, `OverlayManager.kt`, `UsageTrackerController.kt`, or blocker/settings files.
- Shared `commonMain` only: no `android.graphics.Rect`/`DisplayCutout` types; geometry is a Dp size or null.
- Colours copied from old palette values: safe `#30D158`, near-limit `#FF9F0A`, track white 18%. New file defines its own constants.
- Padding 6dp around cutout bounds, stroke 3dp, no-cutout line height 3dp.
- Progress starts at top-centre of the outline, clockwise; line fills left→right.
- No detail v1: no icon, usage/percent text, or expanded panel; `expanded` ignored visually.
- No `OverlayManager` wiring or user switch in this plan; app behaviour unchanged.

## Review Focus

- `percent = 0`: track only in both modes, no progress dot/segment artifact (Task 1 fraction test, Task 2/3 previews at normal percent plus code guard).
- `percent` above 100 (defensive; controller caps at 99): fraction clamps to full outline/line, path segment never exceeds total length (Task 1 test).
- `nearLimit = true`: orange fill in cutout mode and line mode, not just one (Task 2 + Task 3 near-limit previews).
- Wide notch bounds: corner radius capped at half height, inset path never negative (Task 1 radius test).
- Null cutout size: full-width line at composable top, never a centred pill/circle (Task 3 preview + fillMaxWidth).

## File Structure

- Create: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt` — geometry type, pure helpers, composable (both modes), palette constants, previews. One responsibility: the new tracker presentation.
- Create: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutlineMathTest.kt` — helper maths tests only.
- Reference only (no edits): `UsageTrackerOverlayScreen.kt` (signature/palette/preview style), `UsageTrackerController.kt:12` (`TrackerFrame` fields).

---

### Task 1: Pure progress/radius helpers

**Files:**
- Create: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt` (helpers + geometry type only in this task)
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutlineMathTest.kt`

**Interfaces:**
- Produces: `data class CutoutOutlineSize(val width: Dp, val height: Dp)`
- Produces: `internal fun cutoutProgressFraction(percent: Int): Float`
- Produces: `internal fun cutoutCornerRadius(width: Dp, height: Dp): Dp`

- [ ] **Step 1: Write the failing test**

```kotlin
package com.septaalfauzan.meotime.presentation.overlay

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class CutoutTrackerOutlineMathTest {

    @Test fun progressFractionClampsToZeroAndOne() {
        assertEquals(0f, cutoutProgressFraction(-5))
        assertEquals(0f, cutoutProgressFraction(0))
        assertEquals(0.7f, cutoutProgressFraction(70))
        assertEquals(1f, cutoutProgressFraction(100))
        assertEquals(1f, cutoutProgressFraction(140))
    }

    @Test fun cornerRadiusIsHalfOfSmallerDimension() {
        assertEquals(14.dp, cutoutCornerRadius(width = 28.dp, height = 28.dp))
        assertEquals(14.dp, cutoutCornerRadius(width = 84.dp, height = 28.dp))
        assertEquals(16.dp, cutoutCornerRadius(width = 160.dp, height = 32.dp))
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: FAIL — unresolved `cutoutProgressFraction`/`cutoutCornerRadius`.

- [ ] **Step 3: Implement helpers in `CutoutTrackerOutline.kt`**

Package `com.septaalfauzan.meotime.presentation.overlay`. Minimal body:

```kotlin
internal data class CutoutOutlineSize(val width: Dp, val height: Dp)

internal fun cutoutProgressFraction(percent: Int): Float =
    percent.coerceIn(0, 100) / 100f

internal fun cutoutCornerRadius(width: Dp, height: Dp): Dp =
    minOf(width, height) / 2
```

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add docs/superpowers/specs/2026-12-09-cutout-tracker-outline-design.md docs/superpowers/plans/2026-12-09-cutout-tracker-outline.md shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutlineMathTest.kt
git commit -m "feat: add cutout tracker outline maths"
```

### Task 2: Cutout outline mode composable

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt`
- Test: same `CutoutTrackerOutlineMathTest` (unchanged); compile + previews are the gate for this task.

**Interfaces:**
- Consumes: `CutoutOutlineSize`, `cutoutProgressFraction`, `cutoutCornerRadius` (Task 1); `TrackerFrame.percent`, `TrackerFrame.nearLimit` (`UsageTrackerController.kt:12`).
- Produces: `@Composable fun CutoutTrackerOutline(frame: TrackerFrame, cutoutSize: CutoutOutlineSize?, onTap: () -> Unit = {}, modifier: Modifier = Modifier)` — Task 3 adds the null-mode branch inside this same function.

- [ ] **Step 1: Write previews expecting the composable**

Add to `CutoutTrackerOutline.kt` (composable not yet present): `previewCutoutFrame(percent: Int = 70, nearLimit: Boolean = false)` helper returning `TrackerFrame(packageName = "com.instagram.android", appName = "Instagram", usageSeconds = 2_520L, limitSeconds = 3_600L, percent = percent, nearLimit = nearLimit, expanded = false)`, plus previews mirroring old-tracker style (`MonochromeTheme`, `@Preview`):

- `CutoutTrackerPunchPreview` — `CutoutOutlineSize(28.dp, 28.dp)`, percent 70.
- `CutoutTrackerPillPreview` — `CutoutOutlineSize(84.dp, 28.dp)`, percent 70.
- `CutoutTrackerNotchPreview` — `CutoutOutlineSize(160.dp, 32.dp)`, percent 95, `nearLimit = true`.

- [ ] **Step 2: Run compile to verify it fails**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: FAIL — unresolved `CutoutTrackerOutline` referenced by previews.

- [ ] **Step 3: Implement `CutoutTrackerOutline` cutout mode**

Approach, signature exactly as Interfaces above:

- Private palette object in same file: `Safe = Color(0xFF30D158)`, `NearLimit = Color(0xFFFF9F0A)`, `Track = Color.White.copy(alpha = 0.18f)`. Fill colour = `NearLimit` if `frame.nearLimit` else `Safe`.
- Non-null `cutoutSize`: root `Box` sized `cutoutSize + 6.dp` padding on each dimension, transparent (no `background`), `clickable(onClick = onTap)`, semantics contentDescription = `LocalAppStrings.current.percentOfDailyLimitUsed(frame.percent)` (same string old ring uses at `UsageTrackerOverlayScreen.kt:203`). Do not read `frame.expanded`.
- Inside, `Canvas(fillMaxSize)`: build rounded-rect path inset by `stroke/2` (stroke 3dp px) with corner radius `cutoutCornerRadius(size.width, size.height)`. Draw full path in `Track` with `Stroke(width = stroke, cap = StrokeCap.Round)`.
- Progress: measure path length `L`; start offset = `L / 2` (top-centre of the symmetric rounded rect), segment length = `cutoutProgressFraction(frame.percent) * L`. Extract segment(s) modulo `L` (two `PathMeasure` segments when it wraps past path end), draw in fill colour, same stroke. Skip progress draw entirely when fraction is 0 (avoids round-cap dot).
- Null `cutoutSize`: render nothing in this task (`if (cutoutSize != null) { ... }` around the outline branch). Task 3 fills the null branch.

- [ ] **Step 4: Run tests/compile to verify pass**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: PASS. Then open the three new previews in Android Studio: circle outline around a 28dp bounds, capsule around 84×28, wide rounded outline around 160×32 with orange arc at 95%; interior transparent in all.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt
git commit -m "feat: add cutout outline tracker composable"
```

### Task 3: No-cutout top-line mode + final verification

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt`
- Test: same `CutoutTrackerOutlineMathTest` (unchanged).

**Interfaces:**
- Consumes: `CutoutTrackerOutline(frame, cutoutSize, onTap, modifier)` (Task 2), `cutoutProgressFraction` (Task 1).
- Produces: complete v1 composable. No later task in this plan consumes it (host wiring is a future plan).

- [ ] **Step 1: Write the no-cutout preview expecting line mode**

Add preview `CutoutTrackerNoLinePreview`: `widthDp = 360, heightDp = 24`, `cutoutSize = null`, percent 70 safe; and `CutoutTrackerNoLineNearLimitPreview` percent 95 `nearLimit = true`. Helper/frame from Task 2.

- [ ] **Step 2: Verify current behaviour is missing**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
Expected: compiles/passes (previews reference existing params), but Task 3 previews render blank — Task 2 renders nothing for null size.

- [ ] **Step 3: Implement null-geometry line branch**

In `CutoutTrackerOutline`, `cutoutSize == null` branch:

- Root: `Box(Modifier.fillMaxWidth().height(3.dp).clickable(onClick = onTap).semantics { contentDescription = same percent label as Task 2 })`, transparent background.
- `Canvas(fillMaxSize)`: draw `Track` rect over full size; draw fill rect from left edge with width `size.width * cutoutProgressFraction(frame.percent)`, colour safe/near-limit by `frame.nearLimit`. No rounded corners, no text/icon.
- Confirm no reference to `frame.expanded`, app icon, or duration formatters was added: `rg -n "expanded|formatOverlay|appIcon" shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt` → no matches in drawing code (type import of `TrackerFrame` only).

- [ ] **Step 4: Run full verification**

Run: `./gradlew :shared:testAndroidHostTest`
Expected: PASS (all shared host tests, incl. `CutoutTrackerOutlineMathTest`).

Run: `./gradlew :shared:compileKotlinIosSimulatorArm64`
Expected: BUILD SUCCESSFUL (commonMain compiles for iOS target too; if task name differs, use `./gradlew :shared:tasks --all | rg compile` available equivalent and note it).

Visual: line previews show edge-to-edge 3dp line at preview top, fill 70% green / 95% orange, faint track remainder.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt
git commit -m "feat: add top-line mode to cutout tracker outline"
```

- [ ] **Step 6: Confirm old design untouched**

Run: `git diff HEAD~3..HEAD --stat` and `git status --short`
Expected: diff shows only spec, plan, `CutoutTrackerOutline.kt`, and its test across the three task commits (adjust range if extra commits were made); `UsageTrackerOverlayScreen.kt` and `OverlayManager.kt` absent; working tree clean for these files.
