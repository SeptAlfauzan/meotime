# Tracker Pill Dynamic Island Cutout Anchor — Short Design

**Date:** 2026-12-09
**Status:** Approved (user approved in chat)
**Scope:** Small change (Android overlay host only)

## Intent

Mimic iOS Dynamic Island placement for the usage tracker pill: compact black pill centred vertically on the punch-hole camera, so the camera dot sits inside the black pill. Expanded pill keeps the compact top edge and grows downward, camera near the top inside the black area. Today pill Y is a fixed `10dp` from its window frame top (`OverlayManager.kt:292`), unrelated to camera position.

## Goals / non-goals / anti-goals

- Goal: on top-edge punch-hole devices in portrait, compact pill vertical centre == camera centre; hole visually inside pill.
- Goal: expand/collapse keeps top edge fixed (no upward jump/clamp shift).
- Goal: no-cutout devices keep today's visual position.
- Non-goal: new expand/collapse morph animation. Current instant window resize + content switch stays (`OverlayManager.kt:198-210`, `UsageTrackerOverlayScreen.kt:87`).
- Non-goal: X positioning. Pill stays `CENTER_HORIZONTAL` (Approach A1 — user picked "A" over A1/A2 recommendation; confirm at approval).
- Non-goal: blocker overlay, tracker content/layout redesign, monitoring/controller changes.
- Anti-goal: pill disappearing/clipped off-screen on notch devices; per-tick `updateViewLayout` churn or log spam when anchor Y unchanged; behaviour change on no-cutout devices.

## Approaches

- **A1 — Anchor Y on cutout rect, top-anchored expansion (picked).** Exact `DisplayCutout.boundingRects` centre (API 28+, minSdk 28 in `gradle/libs.versions.toml:4`). Faithful island on centre-hole phones (Pixel, most Samsung).
- **A2 — A1 plus X centred on camera `centerX`.** Rejected for now: corner-hole phones push 250/358dp pill off screen edge, needs clamping that negates benefit; original ask was Y only.
- **B — Centre each state on camera.** Rejected: expanded `centerY − 55dp` is negative on most phones → clamps to top → pill jumps up on tap.
- **C — Safe-inset approximation.** Rejected: centre unknown from insets alone (floating holes don't touch top edge); B/A1 source costs no more.
- **D — Sit below cutout.** Rejected: camera visible above pill; contradicts Dynamic Island intent.

## Design

Files: `androidApp/.../monitoring/OverlayManager.kt` only, plus JVM unit test if pure helper extracted (see Tests). `shared` composable untouched unless on-device check (§ Tests 6) fails.

### Anchor math

- Candidate rect: top-edge cutout only — cutout contributes a top safe inset in current orientation, rect closest to top edge. Side/bottom cutouts (e.g. landscape hole on long edge) and absent cutout do not qualify.
- Compact anchor Y (physical px from screen top): `rect.centerY() − dpToPx(20f)` (half of 40dp compact height, `OverlayManager.kt:283`), clamped `>= 0`.
- Expanded: same Y as compact. Height/width logic unchanged (`OverlayManager.kt:203-204`).
- Fallback (no qualifying cutout): today's visual top — frame top + `10dp` — preserved pixel-equivalent after baseline change below.
- Notch/wide rects: clamping keeps pill on screen; island effect partial. Accepted known tradeoff; punch-hole is target case.

### Coordinate baseline

- Rect coordinates are display space; tracker `y` today is relative to a frame that excludes the status bar (no `FLAG_LAYOUT_IN_SCREEN` on tracker params, `OverlayManager.kt:287-288`; blocker has it at `OverlayManager.kt:113-114`).
- Invariant: computed `y` must place pill physical top at `rect.centerY() − 20dp` on device. Preferred mechanism: add `FLAG_LAYOUT_IN_SCREEN` to tracker params so `y` is physical-from-top, and express fallback as physical equivalent of today's top. Builder verifies equivalence on no-cutout emulator (§ Tests 3) — if preferred mechanism shifts fallback or touch behaviour, builder falls back to offset conversion and reports deviation in plan/PR description.

### Cutout source and recompute triggers

- Source must work API 28–37 from overlay/service context before/at window creation (no Activity). Builder picks exact path (`Display.getCutout()`, attached view `rootWindowInsets`, or `WindowManager` metrics) satisfying coordinate-space invariant above and project lint/deprecation bar.
- Apply at: tracker creation (`trackerLayoutParams`, `OverlayManager.kt:281-295`), and whenever anchor inputs change while visible — expand/collapse resize path and rotation/configuration change. Existing 1s publish ticks reach `renderTrackerOnMain` (`OverlayManager.kt:186`); recomputing there and calling `updateViewLayout` only when Y changed satisfies rotation within one tick with zero churn when unchanged. Config-callback trigger also acceptable.
- Log anchor-or-fallback decision at creation and on Y change only (existing `MeotimeOverlay` tag), never per tick.

### Content vs hole check

- Compact time text is left-aligned in remaining row space (`UsageTrackerOverlayScreen.kt:147-154`); camera X (screen centre) should land in empty text–ring gap. Expanded headline sits ~35dp below expanded top vs hole bottom ~26–28dp below top when top-anchored. Both verified on device (§ Tests 1, 6); large font scale is risk case. No composable change in scope unless check fails — then stop and report, layout tweak becomes follow-up decision.

## Tests / verification

- JVM unit tests for extracted pure anchor helper (if extracted — recommended, no `WindowManager` in test): centre math both rotations of rect, clamp at 0, fallback with no rect, fallback for side cutout (top inset 0).
- `./gradlew test` passes.
- No `androidTest` source set for `OverlayManager`/`WindowManager`; manual on-device/emulator verification is the gate:
  1. Punch-hole portrait: compact pill centred on camera (hole inside black pill near vertical centre); tap → expanded same top edge, grows down, camera near top, headline clear of hole; collapse → compact same top.
  2. Rotation portrait↔landscape with pill visible: landscape falls back to top position; returning to portrait restores island anchor.
  3. No-cutout emulator: pill position visually matches pre-change build.
  4. Limit crossing still swaps pill → blocker; hide/blocker paths unchanged.
  5. Notch device if available: pill on-screen, clamped, no crash/disappearance.
  6. Large font scale compact + expanded: no text under camera hole.

## Left to builder

- Exact cutout source API path and rect-selection rule embodying "top-edge only" invariant.
- Baseline mechanism (preferred `FLAG_LAYOUT_IN_SCREEN`) and fallback physical equivalence proof.
- Recompute trigger mechanism (per-tick check vs config callback), no-churn guard.
- Helper extraction shape and log wording.

## Revision — B shift-down camera anchor (supersedes centred compact pill above)

- User decision (chat): shift pill down; camera cutout stays on pill area but at most-top position of black pill. Accessibility-overlay route to touch over SystemUI rejected as too heavy (new service, onboarding, Play declaration).
- Reason: centred pill (bottom = hole centre + 20dp) lies wholly inside status-bar/notification-shade touch zone on devices whose status window bottom ≥ pill bottom (emulator: StatusBar frame [0,0][1080,110], pill [212,2][868,107]) — tap-to-expand dead, SystemUI above `TYPE_APPLICATION_OVERLAY` always wins touches there.
- Revised anchor: `y = rect.centerY − 8dp` (camera centre 8dp below pill top edge, hole top near pill top edge), clamped ≥ 0. Expanded keeps same top (camera upper area, content below — no headline overlap). Fallback, portrait/top-edge gating, recompute, and no-churn rules unchanged.
- Effect: pill bottom = centre + 32dp; strip below status window (≈ hole bottom) becomes touchable on typical phones (~22dp) and emulator (~11dp).
