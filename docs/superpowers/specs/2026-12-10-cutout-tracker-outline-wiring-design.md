# Cutout Tracker Outline Wiring — Short Design

**Date:** 2026-12-10
**Status:** Approved (user approved recommendations in chat)
**Scope:** Small change (Android overlay host + settings pref)

## Intent

Wire the v1 `CutoutTrackerOutline` composable from
`docs/superpowers/specs/2026-12-09-cutout-tracker-outline-design.md` into the
running app so it renders on a Pixel emulator with a punch-hole camera.
User can switch between old pill tracker and new outline tracker. Default
stays old design.

## Goals / non-goals / anti-goals

- Goal: tracker style selectable by user, persisted, default = old pill.
- Goal: outline style visibly rings the punch-hole camera on emulator:
  window centred on hole centre, sized hole bounds + outline box maths,
  progress arc advancing per tick.
- Goal: no-cutout / landscape / no top-edge hole in outline style falls back
  to full-width top progress line at `y = 0`.
- Goal: old style behaviour pixel-identical: same window sizes, Y anchor,
  expanded resize, tap-to-expand, icon loading, stale-detach heal.
- Non-goal: changing `UsageTrackerController`, `MonitoringCore`, blocker,
  or `UsageTrackerOverlayScreen` content.
- Non-goal: expanded detail panel for outline style.
- Anti-goal: second tracker window or duplicated tick/lifecycle plumbing.
- Anti-goal: outline rendered centred on screen instead of on the hole.

## Constraints

- One tracker `ComposeView`, content set once, ticks write Compose state
  (existing invariant at `OverlayManager.kt:84-86`).
- `CutoutRectPx` today carries only top/bottom (`CutoutAnchor.kt:8`).
  Outline placement needs left/right too; extend the reduced type, keep
  `trackerAnchorYpx` behaviour for old style unchanged.
- Cutout rects are display-space; tracker window uses
  `FLAG_LAYOUT_IN_SCREEN` so `x`/`y` are physical-from-top-left.
- SystemUI owns status-bar touches: outline window centred on hole can sit
  under SystemUI touch zone; tap is best-effort, never focus-stealing.
- Preference storage follows language pattern: sync key-value repo via
  `MeotimeUseCases`, observed as `Flow`, default old style.

## Approaches

- **A — Same window, style branch inside (picked).** One tracker view;
  content branches on observed style; placement maths branches per style.
  Live switch removes + recreates tracker view. Zero controller changes.
- **B — Separate outline host class.** Cleaner isolation. Rejected:
  duplicated lifecycle/tick/stale/icon plumbing, regression risk.
- **C — Replace old tracker outright.** Rejected: breaks old/new switch.

## Decisions

### Preference + settings UI

- New enum in shared presentation settings area, e.g.
  `TrackerDesign { PILL, CUTOUT }` with `fromCode` mirroring `AppLanguage`.
- `MeotimeUseCases.observeTrackerDesign(): Flow<TrackerDesign>`
  (default `PILL`) + `setTrackerDesign(design)`, sync key like
  `trackerDesign`, stored code strings `"pill"` / `"cutout"`.
- `SettingsUiState.trackerDesign` + `setTrackerDesign(...)`, same
  non-optimistic observe-back pattern as language.
- Settings screen: two-option selector labelled for tracker design
  (EN + ID strings). Exact copy builder call, following screen patterns.

### OverlayManager wiring

- Constructor gains `trackerDesignFlow: Flow<TrackerDesign>` with default
  `flowOf(TrackerDesign.PILL)`, wired in `AppContainer` from use cases,
  mirroring `appLanguageFlow` at `AppContainer.kt:152`.
- `setContent` collects style; `PILL` renders
  `UsageTrackerOverlayScreen` exactly as today;
  `CUTOUT` renders `CutoutTrackerOutline(frame, cutoutSize, onTap)`.
  Style state lives as Compose state so in-place switch recomposes;
  window params recomputed on style change via
  `updateViewLayout` (recreate view if width/height mode changes
  drastically — builder call, see Left to builder).
- Tap: outline style `onTap` still calls `onTrackerTap()` →
  `onPillTapped()` (toggles `expanded` in controller; outline ignores it
  visually in v1, no crash, no resize attempt).
- Icon loading: unchanged, only consumed by pill branch.

### Placement maths (new pure helpers, Android host-testable)

Extend reduced rect to `left/right/top/bottom` (keep field order stable,
update `CutoutAnchorTest` construction sites).

New pure function, outline placement, portrait top-edge hole only:

- Inputs: rects, `safeInsetTopPx`, orientation gate owned by caller,
  density-free px values.
- Candidate: rect closest to top edge with `safeInsetTopPx > 0` and centre
  inside top band (same `48dp` rule as `trackerAnchorYpx`).
- Output: window `x = holeCenterX - boxWidth/2`,
  `y = holeCenterY - boxHeight/2`, clamped `>= 0` both axes, where
  box size = hole bounds + `2 * (6dp gap + 3dp stroke)` per existing
  `cutoutOutlineBoxSize` in shared code. Convert hole px size to the
  `CutoutOutlineSize` (Dp) handed to the composable at the Android edge
  using display density.
- Fallback (no qualifying hole, landscape, safe inset 0): top-line mode —
  window `MATCH_PARENT × 3dp`, `Gravity.TOP or START`, `x = y = 0`,
  composable receives `cutoutSize = null`.
- Recompute on: tracker creation, style change, expand/collapse resize
  (pill only), and per-tick `renderTrackerOnMain` check — call
  `updateViewLayout` only when x/y/width/height actually changed beyond
  pill's existing Y-only update. Log placement decisions with existing
  `MeotimeOverlay` tag, deduped like `appliedAnchorYpx`.

### Window params per style

- Pill: exactly today's `trackerLayoutParams` (250×48 / 358×110 window,
  `CENTER_HORIZONTAL`, anchor Y).
- Outline cutout: window = outline box px size, `Gravity.TOP or START`,
  `x/y` from placement maths, same flags/format/cutout mode as pill.
- Outline line: `MATCH_PARENT` width, `3dp` height, `y = 0`. Touches:
  `FLAG_NOT_TOUCH_MODAL` kept; line window at top may sit under SystemUI —
  visual-only acceptable in v1.

## Files touched

- `shared/.../presentation/settings/` — `TrackerDesign` enum (new or in
  `SettingsViewModel.kt`), state + setter.
- `shared/.../presentation/settings/SettingsScreen.kt` — selector UI.
- `shared/.../presentation/i18n/AppStrings.kt` — EN/ID labels.
- `shared/.../domain/useCase/MeotimeUseCases.kt` — observe/set.
- `shared/.../data/...` sync settings repo — key plumbing mirroring
  `appLanguage` (builder locates exact file).
- `androidApp/.../monitoring/CutoutAnchor.kt` — rect fields + placement fn.
- `androidApp/.../monitoring/OverlayManager.kt` — style flow, branch,
  window params, recompute.
- `androidApp/.../AppContainer.kt` — pass flow.
- Tests: `CutoutAnchorTest` (extend), new placement tests,
  `SettingsViewModelTest`, settings use-case test if pattern requires.

## Tests / verification

- JVM tests: placement maths (centre hole, corner hole clamp, wide notch,
  no rects, side cutout, beyond-band centre), rect extension backwards
  compatible with `trackerAnchorYpx` cases, `TrackerDesign.fromCode`
  defaults, VM setter/observer.
- `./gradlew test` passes.
- Manual Pixel emulator gate (the failing case):
  1. Default: old pill unchanged (compact + tap-expand).
  2. Settings → cutout design → open limited app under limit: green/orange
     arc rings punch-hole camera, transparent inside, arc advances.
  3. Switch back to pill while tracker visible: pill replaces outline
     without duplicate windows.
  4. Rotate to landscape in outline style: top line at `y=0`.
  5. No-cutout emulator in outline style: full-width top line.
  6. Limit crossing: tracker swaps to blocker in both styles.

## Left to builder

- Exact recreate-vs-updateViewLayout mechanism on style change.
- Exact sync-repo file/key plumbing and i18n copy wording.
- Log dedup shape for placement changes.
- No design changes beyond these decisions.
