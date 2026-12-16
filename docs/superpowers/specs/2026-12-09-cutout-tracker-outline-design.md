# Cutout Tracker Outline — Short Design

**Date:** 2026-12-09
**Status:** Approved (user approved in chat)
**Scope:** Small change (new shared composable only)

## Intent

Experiment with an alternative usage-tracker presentation on branch
`feat/app-usage-overlay-experiment`: the tracker follows the camera cutout shape
instead of sitting in a separate black pill. The current tracker stays exactly
as it is, so a future user-facing switch between old and new designs remains
possible.

## Goals / non-goals / anti-goals

- Goal: new outline-only tracker composable. On cutout phones, progress runs
  along an outline following the cutout bounds, transparent inside so camera
  and app underneath stay visible.
- Goal: on no-cutout phones, tracker is a full-width progress line flush at
  the physical screen top, still visible.
- Goal: no detail in v1 — no app icon, usage text, percent text, or expanded
  panel. Single-state visual, progress only.
- Non-goal: modifying the current tracker (`UsageTrackerOverlayScreen`),
  blocker (`OverlayScreen`), controller, or monitoring logic.
- Non-goal: host wiring in v1 — no `OverlayManager` window/anchor changes, no
  settings switch or persistence yet. New composable is preview-verified only;
  app behaviour unchanged.
- Anti-goal: black pill merged around the cutout (Dynamic Island style).
- Anti-goal: virtual capsule below the status bar with usage text inside
  (explicitly rejected by user).
- Anti-goal: any shipped behaviour change before a later wiring step.

## Constraints

- New composable lives in shared `commonMain`, so it cannot take
  `android.graphics.Rect`/`DisplayCutout`. Geometry arrives as a small
  platform-agnostic Dp size; null means no-cutout line mode.
- Android exposes cutout bounding rects only, not the true shape path.
  Corner radius is derived from bounds (`min(width, height) / 2`): square
  bounds → circle, wide bounds → capsule/stadium, wide notch → stadium
  approximation. Accepted approximation.
- `TrackerFrame` (`shared/.../monitoring/UsageTrackerController.kt:12`)
  supplies `percent` and `nearLimit`; v1 uses only those two fields.
  `expanded` is ignored visually.
- Old palette object is file-private in
  `UsageTrackerOverlayScreen.kt:251`. New file defines its own colour
  constants with the same values; old file untouched.

## Approaches

- **A — Island-merge:** black tracker centred on cutout, camera embedded in
  black area, content split around hole. Rejected by user.
- **B — Outline-only around cutout (picked):** coloured progress stroke
  traces cutout bounds, interior transparent. No-cutout fallback is a
  full-width progress line at the screen top (picked over virtual
  capsule/circle and attached-at-top fake notch).
- **C — Shape-morph compact only:** compact becomes cutout-shaped blob,
  expanded stays old rectangle. Rejected: loses readable content space on
  small punch-holes, and v1 carries no detail content anyway.

## Design

- New file `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/overlay/CutoutTrackerOutline.kt`,
  package `presentation.overlay`, beside the old tracker.
- API (builder settles exact names/defaults): `TrackerFrame`, nullable
  cutout size in Dp (`width`/`height`), tap callback kept for future
  drop-in parity but with no visual state change in v1, `Modifier`.
- Colours duplicated from old palette values: safe `#30D158`, near-limit
  `#FF9F0A`, track white 18%. No app-theme colours.
- Cutout mode: box sized to cutout bounds + padding (builder call: 6dp),
  transparent background. Canvas draws the full outline track, then the
  progress segment along the same path starting at top-centre, clockwise,
  length = `percent` of perimeter. Stroke 3dp (builder call).
- No-cutout mode (`null` geometry): height = line thickness (builder call:
  3dp), width fills available width. Faint full-width track, filled portion
  from the left edge proportional to `percent`. Composable draws at its own
  top; host contract for later wiring is a full-width window at `y = 0`.
- Accessibility: minimal semantics only — percent-of-limit description
  (existing string used by old ring). No visual text.
- Previews in the same file, mirroring old-tracker preview style:
  punch-hole circle, pill capsule, wide notch, no-cutout full-width line.

## Files touched

- New: `shared/.../presentation/overlay/CutoutTrackerOutline.kt` (+ this spec).
- Untouched: `UsageTrackerOverlayScreen.kt`, `OverlayManager.kt`,
  `UsageTrackerController.kt`, settings, blocker.

## Tests / verification

- Repo test/compile task passes (exact command in plan).
- Four previews render as described; no-cutout line fills preview width.
- No on-device verification in v1 (not wired). Later wiring step must verify
  cutout alignment on a punch-hole phone and full-width line at `y = 0` on a
  no-cutout emulator.

## Left to builder

- Path-segment mechanism for drawing partial perimeter progress from
  top-centre.
- Exact API names/defaults, padding/stroke constants within the calls above,
  preview frame helper.
- No design changes beyond these decisions.
