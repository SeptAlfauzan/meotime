# Per-App Usage Overlay Setting — Short Design

**Date:** 2026-12-09  
**Status:** Approved (user approved in chat)  
**Scope:** Small change (delta on existing settings/overlay work)

## Intent
Make the dynamic-island usage overlay controllable per monitored app, not globally. Global Settings keeps only language.

## Decisions (user-approved)
- Per-app only (option 2). No global overlay master/kill-switch.
- Global Settings screen becomes **Language-only** (remove Overlay section/toggle). Route/entry stays.
- Default `overlayEnabled = true` for existing and new monitored apps.
- Overlay toggle controls usage-tracker pill only; limit-reached blocking overlay remains enforcement (unchanged).

## Design

### Data
- Add `overlayEnabled: Boolean` to monitored app model/entity, persisted in `monitored_apps`.
- Room migration adds `overlayEnabled INTEGER NOT NULL DEFAULT 1` (existing rows default ON).
- New monitored rows default `overlayEnabled = true`.

### Domain / use cases
- Expose `overlayEnabled` on `MonitoredApp`.
- Add `setAppOverlayEnabled(packageName: String, enabled: Boolean)`; verify by re-read (same pattern as `setMonitoringEnabled`).

### UI
- **Per-app `AppSettingsScreen`**: add “Usage overlay” switch row (same row/switch pattern as Monitoring) with copy from strings. Reflects per-app value; write verified (no optimistic flip).
- **Global `SettingsScreen`**: remove Overlay section and switch; keep header, Language section, footer only. `SettingsViewModel` drops overlay state/action.

### Runtime
- Tracker pill shows only when the active monitored app’s `overlayEnabled` is true.
- Gating checked on tracker decision/open path; when disabled for current app, hide current pill immediately (same behavior as prior global off). Turning on applies on next tracker decision/open.
- Limit-blocking overlay path (`onOverlayDecision` -> `overlayManager.show`) unchanged.

### i18n / strings
- Add per-app usage-overlay labels/descriptions to `AppStrings` (EN/ID), reuse/align with existing overlay wording where appropriate.
- Remove/stop rendering global overlay strings from Settings screen (keys may remain unused or be cleaned up; no dead UI).

## Tests
- Entity/model/migration mapping includes `overlayEnabled` default/round-trip.
- Use case/repo: set/get per-app overlay enabled.
- `AppSettingsViewModel`: loads/toggles overlay enabled.
- Tracker/gate decision: per-app disabled => no pill; enabled => unchanged; limit blocker unaffected.

## Non-goals
- No global overlay master toggle.
- No redesign of per-app settings beyond adding the overlay row.
- No change to limit enforcement.
