# Cutout Tracker Outline Wiring Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wire `CutoutTrackerOutline` into `OverlayManager` behind a persisted settings switch (default old pill), centred on the real punch-hole so it renders on the Pixel emulator.

**Architecture:** Same single tracker `ComposeView`; content and window params branch on observed `TrackerDesign`. Pure placement maths extracts placement for the outline style; pill placement reuses existing `trackerAnchorYpx` untouched. Preference flows repo → `MeotimeUseCases` → `SettingsViewModel` + `AppContainer` → `OverlayManager`, mirroring language.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, Android `WindowManager`/`DisplayCutout`, kotlin.test host tests (`:shared:testAndroidHostTest`, `:androidApp:testFreeDebugUnitTest`).

**Spec:** `docs/superpowers/specs/2026-12-10-cutout-tracker-outline-wiring-design.md`

## Global Constraints

- Default tracker design = `PILL`; old pill behaviour pixel-identical.
- One tracker window; ticks write Compose state only. No controller/core changes.
- Outline fallback (no qualifying hole, landscape, zero top inset) = full-width top line window at `y = 0`, `cutoutSize = null`.
- Box per side = 6dp gap + 3dp stroke outside hole bounds (existing `cutoutOutlineBoxSize` maths in shared `CutoutTrackerOutline.kt:52`).
- `CutoutRectPx` extension must keep all existing `trackerAnchorYpx` test expectations passing.
- No new dependencies.

## Review Focus

- Corner punch-hole (Pixel has centre hole, others corner): placement clamps `x >= 0`, outline never off-screen (Task 1 clamp test).
- Style switch while tracker visible: exactly one tracker window, no duplicate/zombie pill (Task 4 manual gate).
- Outline tap toggles controller `expanded` but outline ignores it visually — no resize attempt, no crash (Task 4).
- Landscape rotation while outline visible: per-tick recompute falls back to top line within 1 tick (Task 1 gate test + Task 4 manual).
- Old pill after switch-back: expanded resize/anchor Y exactly as before (Task 4 manual gate 1 + 3).

---

### Task 1: Cutout placement maths (Android pure helpers)

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchor.kt`
- Test: `androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchorTest.kt`

**Interfaces:**
- Produces: `CutoutRectPx(val left: Int, val top: Int, val right: Int, val bottom: Int)` (extend existing type; update all construction sites in test + `OverlayManager.kt:382` mapping in Task 4).
- Produces: `internal data class CutoutOutlinePlacement(val xPx: Int, val yPx: Int, val holeWidthPx: Int, val holeHeightPx: Int)`
- Produces: `internal fun cutoutOutlinePlacementPx(rects: List<CutoutRectPx>, safeInsetTopPx: Int, boxExtraPx: Int, maxTopCenterYPx: Int): CutoutOutlinePlacement?`
  - `null` = no qualifying top-edge hole → caller uses top-line mode.
  - Candidate: min `top` rect, requires `safeInsetTopPx > 0`, centreY `<= maxTopCenterYPx`.
  - `xPx = maxOf(0, centerX - (holeWidthPx + 2*boxExtraPx)/2)`, `yPx` likewise with centreY. Integer division matching existing anchor style.

- [ ] **Step 1: Write failing tests**

Extend `CutoutAnchorTest.kt`: update existing `CutoutRectPx(top, bottom)` constructions to named/positional new fields (`CutoutRectPx(left = 0, top = 20, right = 40, bottom = 60)` etc., keeping all expected values identical), and add:

```kotlin
@Test fun outlineCentresOnHole() {
    // Hole 100..140 x 20..60, centre (120,40); box 40+36=76 wide, 40+36=76 tall; extra 18
    assertEquals(
        CutoutOutlinePlacementPx(xPx = 82, yPx = 2, holeWidthPx = 40, holeHeightPx = 40),
        cutoutOutlinePlacementPx(
            listOf(CutoutRectPx(left = 100, top = 20, right = 140, bottom = 60)),
            safeInsetTopPx = 60, boxExtraPx = 18, maxTopCenterYPx = 96,
        ),
    )
}

@Test fun outlineClampsAtLeftEdge() {
    // Corner hole centre x=20 < box half 38 -> x=0
    assertEquals(0, cutoutOutlinePlacementPx(
        listOf(CutoutRectPx(left = 0, top = 20, right = 40, bottom = 60)),
        safeInsetTopPx = 60, boxExtraPx = 18, maxTopCenterYPx = 96)?.xPx)
}

@Test fun outlineFallsBackWithoutQualifyingHole() {
    assertEquals(null, cutoutOutlinePlacementPx(emptyList(), 0, 18, 96))
    assertEquals(null, cutoutOutlinePlacementPx(
        listOf(CutoutRectPx(left = 380, top = 20, right = 420, bottom = 60)), 0, 18, 96))
    assertEquals(null, cutoutOutlinePlacementPx(
        listOf(CutoutRectPx(left = 100, top = 380, right = 140, bottom = 420)), 420, 18, 96))
}
```

- [ ] **Step 2: Run tests verify fail**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests '*.CutoutAnchorTest'`
Expected: FAIL compile — unresolved `cutoutOutlinePlacementPx` / rect constructor mismatch first, then pass after Step 3. Existing 6 anchor tests must still pass unchanged in expectations.

- [ ] **Step 3: Implement in `CutoutAnchor.kt`**

Extend `CutoutRectPx`, add placement fn per Interfaces. Keep `trackerAnchorYpx` body untouched except reading `top/bottom` (unchanged fields).

- [ ] **Step 4: Run tests verify pass**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests '*.CutoutAnchorTest'`
Expected: PASS (6 existing + 3 new = 9 tests). Flavored tasks verified: `testFreeDebugUnitTest` / `testProDebugUnitTest`.

- [ ] **Step 5: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchor.kt androidApp/src/test/kotlin/com/septaalfauzan/meotime/monitoring/CutoutAnchorTest.kt docs/superpowers/specs/2026-12-10-cutout-tracker-outline-wiring-design.md docs/superpowers/plans/2026-12-10-cutout-tracker-outline-wiring.md
git commit -m "feat: add cutout outline placement maths"
```

### Task 2: TrackerDesign preference (enum, use cases, VM, strings)

**Files:**
- Create: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/TrackerDesign.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/domain/useCase/MeotimeUseCases.kt:25-30`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsViewModel.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/i18n/AppStrings.kt` (fields after `versionLabel:216`, EN values `:438-445`, ID `:662-669`)
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsViewModelTest.kt`

**Interfaces:**
- Produces: `enum class TrackerDesign(val code: String) { PILL("pill"), CUTOUT("cutout"); companion object { fun fromCode(code: String?): TrackerDesign } }` — default `PILL` for null/unknown.
- Produces: `MeotimeUseCases.observeTrackerDesign(): Flow<TrackerDesign>`, `suspend fun setTrackerDesign(design: TrackerDesign)` — sync key `"trackerDesign"`.
- Produces: `SettingsUiState.trackerDesign: TrackerDesign = PILL`, `SettingsViewModel.setTrackerDesign(design)`.
- Produces strings: `trackerDesignSection`, `trackerDesignPill`, `trackerDesignCutout`.
  EN: `"Usage tracker"`, `"Pill (classic)"`, `"Cutout outline"`.
  ID: `"Pelacak penggunaan"`, `"Pil (klasik)"`, `"Garis tepi potongan"`.

- [ ] **Step 1: Write failing tests** in `SettingsViewModelTest.kt` mirroring language tests:

```kotlin
@Test fun defaultsToPillDesign() {
    assertEquals(TrackerDesign.PILL, newViewModel().state.value.trackerDesign)
}

@Test fun reflectsStoredCutoutDesign() {
    repository.values.value = mapOf("trackerDesign" to "cutout")
    assertEquals(TrackerDesign.CUTOUT, newViewModel().state.value.trackerDesign)
}

@Test fun unknownStoredDesignFallsBackToPill() {
    repository.values.value = mapOf("trackerDesign" to "bogus")
    assertEquals(TrackerDesign.PILL, newViewModel().state.value.trackerDesign)
}

@Test fun setTrackerDesignPersistsCode() = runTest {
    val viewModel = newViewModel()
    viewModel.setTrackerDesign(TrackerDesign.CUTOUT)
    advanceUntilIdle()
    assertEquals("cutout", repository.values.value["trackerDesign"])
    assertEquals(TrackerDesign.CUTOUT, viewModel.state.value.trackerDesign)
}
```

Note: `defaultsToEnglish` constructs expected `SettingsUiState(language = EN)` — update expectation to include default `trackerDesign = PILL` implicitly via data-class default (no change needed if default equals PILL).

- [ ] **Step 2: Run test verify fail**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.SettingsViewModelTest'`
Expected: FAIL compile — unresolved `TrackerDesign`.

- [ ] **Step 3: Implement**

Enum mirroring `AppLanguage.kt`; use cases mirroring `:25-30`; VM: second collector in `init` + setter mirroring `setLanguage`; strings fields + EN/ID values.

- [ ] **Step 4: Run tests verify pass**

Run: `./gradlew :shared:testAndroidHostTest --tests '*.SettingsViewModelTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/TrackerDesign.kt shared/src/commonMain/kotlin/com/septaalfauzan/meotime/domain/useCase/MeotimeUseCases.kt shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsViewModel.kt shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/i18n/AppStrings.kt shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsViewModelTest.kt
git commit -m "feat: add tracker design preference"
```

### Task 3: Settings screen selector

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsScreen.kt`

**Interfaces:**
- Consumes: `TrackerDesign`, `SettingsUiState.trackerDesign`, `setTrackerDesign` (Task 2); new strings (Task 2).

- [ ] **Step 1: No new test (UI)** — verified by compile + Task 5 manual gate. Reuse `LanguageRow` pattern: rename-free second `SettingsSection` below language section inside same scroll column (`:86-103`), `selectableGroup`, divider, rows wired to `viewModel.setTrackerDesign`.

- [ ] **Step 2: Implement section**

```kotlin
SettingsSection(label = strings.trackerDesignSection) {
    Column(Modifier.selectableGroup()) {
        LanguageRow(
            label = strings.trackerDesignPill,
            selected = state.trackerDesign == TrackerDesign.PILL,
            onClick = { viewModel.setTrackerDesign(TrackerDesign.PILL) },
        )
        HorizontalDivider(...)
        LanguageRow(
            label = strings.trackerDesignCutout,
            selected = state.trackerDesign == TrackerDesign.CUTOUT,
            onClick = { viewModel.setTrackerDesign(TrackerDesign.CUTOUT) },
        )
    }
}
```

Spacer between sections: `Spacer(Modifier.height(spacing.lg))` matching existing rhythm.

- [ ] **Step 3: Compile verify**

Run: `./gradlew :shared:testAndroidHostTest`
Expected: PASS (compile-gated).

- [ ] **Step 4: Commit**

```bash
git add shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsScreen.kt
git commit -m "feat: add tracker design selector to settings"
```

### Task 4: OverlayManager wiring + placement

**Files:**
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt`
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/AppContainer.kt:153`
- Test: existing `CutoutAnchorTest` (Task 1) + full suite; behaviour manual-gated in Task 5.

**Interfaces:**
- Consumes: `TrackerDesign`, `cutoutOutlinePlacementPx`, `CutoutRectPx(left,top,right,bottom)`, `CutoutTrackerOutline`, `CutoutOutlineSize`, `cutoutOutlineBoxSize` (shared, `CutoutTrackerOutline.kt:52`).
- Produces: `OverlayManager(..., trackerDesignFlow: Flow<TrackerDesign> = flowOf(TrackerDesign.PILL))`.

Implementation, in order:

1. Constructor param `trackerDesignFlow` after `appLanguageFlow` (`:54`), default `flowOf(PILL)`.
2. Compose state: `private var trackerDesign by mutableStateOf(TrackerDesign.PILL)` + `private var trackerCutoutSize by mutableStateOf<CutoutOutlineSize?>(null)`; collect flow in `setContent` alongside language (`:297`), publish into state on main via `LaunchedEffect(design) { applyTrackerDesignOnMain(design) }` inside tracker content.
3. Placement state: `private var appliedPlacement: CutoutOutlinePlacement? = null`, `private var appliedLineMode = false` for log dedup.
4. New `currentOutlinePlacementPx(): CutoutOutlinePlacement?` — portrait gate exactly like `:377`, cutout or null, `boxExtraPx = dpToPx(9f)` (6+3), `maxTopCenterYPx = dpToPx(48f)`.
5. New `currentCutoutSizeDp(): CutoutOutlineSize?` — from placement hole px → Dp via density (`px / density`), null in line mode. Publish into `trackerCutoutSize` at creation + recompute.
6. `trackerLayoutParams`: branch on current style:
   - PILL: unchanged (`:328-345`).
   - CUTOUT + placement: width/height = box px (hole px + 2*9dp px), `gravity = TOP or START`, `x = placement.xPx`, `y = placement.yPx`.
   - CUTOUT + line: `MATCH_PARENT × dpToPx(3f)`, `gravity = TOP or START`, `x = 0`, `y = 0`.
   Same flags/format/`SHORT_EDGES` for all.
7. `renderTrackerOnMain`: after existing pill resize/Y logic, if style is CUTOUT recompute placement each call; if placement/size/mode changed vs applied, `updateViewLayout` with new params (save/restore previous on exception, mirroring `:220-237` pattern) and log once. Pill branch untouched.
8. Style switch (`applyTrackerDesignOnMain`): if design changed while `trackerView != null`, remove + recreate view via existing `removeTrackerOnMain()` + `createTrackerViewOnMain(frame)` path (frame from `trackerFrame`), guaranteeing clean params. Identity stale-detach listener unchanged.
9. Content branch (`:296-311`): `when (trackerDesign) { PILL -> UsageTrackerOverlayScreen(...); CUTOUT -> CutoutTrackerOutline(frame = current, cutoutSize = trackerCutoutSize, onTap = { onTrackerTap() }) }` — pill branch byte-identical.
10. Update cutout mapping `:382` to `CutoutRectPx(it.left, it.top, it.right, it.bottom)`.
11. `AppContainer.kt:153`: pass `trackerDesignFlow = useCases.observeTrackerDesign()`.

- [ ] **Step 1: Run existing anchor tests verify baseline**

Run: `./gradlew :androidApp:testFreeDebugUnitTest --tests '*.CutoutAnchorTest'`
Expected: PASS (Task 1 state).

- [ ] **Step 2: Implement steps 1–11 above**

- [ ] **Step 3: Run full verification**

Run: `./gradlew test`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add androidApp/src/main/kotlin/com/septaalfauzan/meotime/monitoring/OverlayManager.kt androidApp/src/main/kotlin/com/septaalfauzan/meotime/AppContainer.kt
git commit -m "feat: wire cutout tracker design into overlay"
```

### Task 5: Emulator manual verification gate

**Files:** none (verification only; fixes route back to owning task).

- [ ] **Step 1: Install on Pixel emulator with punch-hole**

Run: `./gradlew :androidApp:installFreeDebug` (flavored tasks verified: `installFreeDebug` / `installProDebug`).

- [ ] **Step 2: Gate checks**

1. Default pill: open limited app under limit → old pill compact; tap → expanded; tap → collapse. Identical to before.
2. Settings → Usage tracker → Cutout outline → open limited app: arc rings camera punch-hole, transparent inside, green advancing; near limit turns orange. Confirm no pill visible.
3. Switch back to Pill while tracker visible: pill replaces outline, single window, no zombie outline.
4. Outline style + rotate landscape: top line at `y=0` within ~1s; rotate back: ring reappears on hole.
5. Logcat check: `adb logcat -s MeotimeOverlay` shows placement/line-mode logs, no per-tick spam.
6. Limit crossing in both styles: blocker replaces tracker.

Record pass/fail per item in commit message of any fix commit, or plan ledger if executing inline.

- [ ] **Step 3: Fix loop if gate fails**

Diagnose with systematic-debugging before changing code; smallest fix in owning task's files; re-run `./gradlew test` + failed gate item. Commit fixes separately: `fix: <finding>`.
