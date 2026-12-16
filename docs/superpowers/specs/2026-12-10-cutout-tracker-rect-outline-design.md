# Cutout Tracker Rect Outline — Short Design

**Date:** 2026-12-10
**Status:** Approved (user approved in chat)
**Scope:** Small change (shared outline geometry + Android extra constant)

## Intent

On Samsung Galaxy A33 5G (Infinity-U waterdrop notch) the cutout outline
tracker renders as an oval/stadium around a teardrop camera — wrong shape.
User chose: draw literal bounding-rect outline instead of chasing true
shape. Android exposes only bounding rects to current code
(`boundingRects` → `left/top/right/bottom`); exact path via
`getCutoutPath()` (API 31+) considered and declined for simplicity.

## Goals / non-goals / anti-goals

- Goal: outline = bounding rect inflated by `2dp` gap + `3dp` stroke,
  sharp corners, on every cutout device.
- Goal: progress still draws clockwise from top-centre via existing
  `PathMeasure` fraction.
- Non-goal: hugging true camera shape (teardrop/circle) — accepted
  trade-off: side gaps beside A33 stem taper, empty bottom corners,
  square corners sticking out on circular punch-holes. Wide notches fit
  naturally.
- Non-goal: changing pill tracker, line-mode fallback, placement gates.
- Anti-goal: `getCutoutPath()` plumbing, sampling, API-level branches.

## Constraints

- `OutlinePadding`/`OutlineStroke` duplicated across modules: shared
  `6dp + 3dp` mirrored by Android `dpToPx(9f)` at three sites. Both must
  change together or window size and painted box diverge.
- Placement maths in `CutoutAnchor.kt` is parameter-driven
  (`boxExtraPx`); only caller values change.
- A33 rect top = 0: rect top stroke sits at screen edge, same as today
  (window clamped `y >= 0`).

## Approaches

- **A — Literal rect outline, `2dp` gap (picked).** Corner radius → 0,
  gap `6dp → 2dp`, total extra `5dp`/side. Simplest, works API 28+.
- **B — Exact path via `getCutoutPath()` (API 31+).** True teardrop on
  A33. Rejected by user: guard + host sampling + offset transform cost.
- **C — Parametric teardrop from rect aspect.** Rejected: guessed curve,
  wrong on circle/pill devices.
- **D — Keep oval, shift box down.** Rejected: oval mismatch remains.

## Decisions

- Shared (`CutoutTrackerOutline.kt`): `OutlinePadding = 2.dp`,
  `OutlineStroke` stays `3.dp`; `cutoutOutlineBoxSize` derives extra
  `5dp`/side. Corner radius `0.dp` (builder call: literal rect; one
  constant to soften if device check looks harsh).
- Android (`OverlayManager.kt`): `dpToPx(9f) → dpToPx(5f)` at all three
  sites (`applyOutlineParams`, `trackerLayoutParams`,
  `currentOutlinePlacementPx`).

## Amendment (user, post-approval, post first implementation)

User superseded two decisions after A33 screenshot review:

- Corner radius `0.dp → 8.dp`, clamped to half the smaller centreline
  dimension (arc branch live again; degenerate canvas still `0`).
- Gap `2dp → 0dp`: `OutlinePadding = 0.dp`, stroke inner edge flush with
  bounding-rect edge. Extra `5dp → 3dp`/side in both modules
  (`dpToPx(5f) → dpToPx(3f)` ×3 sites). Test expectations updated:
  boxes 28→34, 84×28→90×34, 160×32→166×38; radius `8.dp` normal,
  clamped on tiny boxes, `0` degenerate.
- User reported tracker gone at `0dp` gap on A33; trial `1dp` gap:
  `OutlinePadding = 1.dp`, extra `4dp`/side (`dpToPx(4f)` ×3 sites,
  line-mode heights stay `3dp`). Boxes 28→36, 84×28→92×36,
  160×32→168×40.
- User tuning on A33: corner radius `8dp → 32dp` (still clamped to half
  the smaller centreline dimension, so short boxes render as stadium).
- User then set gap back to `0dp` (extra `3dp`/side both modules);
  earlier "tracker gone" at `0dp` traced to Samsung background freeze,
  not geometry — tracker confirmed visible at `1dp`/`32dp` on A33.
- Unchanged: portrait gate, topmost-rect pick, safe-inset gate, screen
  clamp, line mode, pill anchor, progress colours/start point.

## Files touched

- `shared/.../presentation/overlay/CutoutTrackerOutline.kt`
- `androidApp/.../monitoring/OverlayManager.kt`
- `shared/.../CutoutTrackerOutlineMathTest.kt` — box sizes
  (28→38, 84×28→94×38, 160×32→170×42), corner radius `0`, geometry
  centreline expectations.
- `CutoutAnchorTest` — expected unchanged (explicit px params).

## Tests / verification

- `./gradlew :shared:testAndroidHostTest --tests '*.CutoutTrackerOutlineMathTest'`
- `./gradlew :androidApp:testDebugUnitTest --tests '*CutoutAnchorTest'`
- Manual A33 gate: rect outline hugs bounding box, `2dp` clear gap to
  rect edge, no oval; pill and top-line modes unchanged.

## Left to builder

- Corner radius exact value (call above: `0`; soften only if A33 visual
  gate fails usability, report deviation).
- Preview viewport sizes in shared file if shrunken box clips.
