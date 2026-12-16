# Per-App Usage Overlay Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make the usage-overlay (dynamic-island tracker pill) setting per monitored app, and remove the global overlay toggle from Settings (Settings becomes language-only).

**Architecture:** Add `overlayEnabled` (default `true`) to the monitored-app row/model/repo and gate tracker emission/showing by that per-app flag. Keep the limit-blocking overlay path untouched. Reuse existing AppSettings monitoring-toggle patterns (verified write + re-read) and existing i18n/theme components.

**Tech Stack:** Kotlin Multiplatform, Compose Multiplatform, Room (KMP), coroutines/Flow, kotlinx-datetime, kotlin.test.

**Spec:** `docs/superpowers/specs/2026-12-09-per-app-usage-overlay-design.md`

## Global Constraints

- Per-app only: no global overlay master/kill-switch.
- Global Settings screen becomes Language-only (remove Overlay section/toggle); route/entry stays.
- Default `overlayEnabled = true` for existing and new monitored apps.
- Overlay toggle controls usage-tracker pill only; limit-reached blocking overlay remains enforcement (unchanged).
- Do not rename/break existing per-app `AppSettingsScreen` route/behavior.
- Reuse existing Meotime theme/tokens/components; no new visual system.
- Persist per-app setting in Room `monitored_apps` (not sync key-value store).
- Keep EN/ID app-wide i18n (`LocalAppStrings`).

## Review Focus

- Existing DB upgraded v4->v5 keeps monitored rows and defaults `overlayEnabled` to `true` (no silent pill loss).
- Toggling overlay off for the currently-open monitored app hides the tracker pill but does **not** suppress the limit-blocking overlay.
- Per-app overlay off blocks tracker for that app only; other monitored apps still show tracker when opened.
- AppSettings overlay toggle is not optimistic (failed write leaves UI on actual value).
- Global Settings no longer exposes overlay control and global `usageOverlayEnabled` pref no longer gates runtime.

---

## File Structure

- Modify: `shared/src/commonMain/kotlin/.../data/local/entity/MonitoredAppEntity.kt` — add `overlayEnabled` field (default true).
- Modify: `shared/src/commonMain/kotlin/.../data/local/MonitoredAppDao.kt` — add `setOverlayEnabled(...)` query.
- Modify: `shared/src/commonMain/kotlin/.../data/local/MeotimeMigrations.kt` — add `MIGRATION_4_5_SQL`.
- Modify: `shared/src/androidMain/kotlin/.../data/local/MeotimeMigrations.android.kt` and `shared/src/iosMain/kotlin/.../data/local/MeotimeMigrations.ios.kt` — add `MIGRATION_4_5`.
- Modify: `shared/src/androidMain/kotlin/.../data/local/PlatformDatabase.android.kt` and `shared/src/iosMain/kotlin/.../data/local/PlatformDatabase.ios.kt` — register migration 4_5.
- Modify: `shared/src/commonMain/kotlin/.../data/local/MeotimeDatabase.kt` — bump version to 5.
- Modify: `shared/src/commonMain/kotlin/.../domain/model/MonitoredApp.kt` — add `overlayEnabled`.
- Modify: `shared/src/commonMain/kotlin/.../data/repository/ScreenTimeRepository.kt` and `ScreenTimeRepositoryImpl.kt` — map/persist `overlayEnabled`, add `setAppOverlayEnabled`.
- Modify: `shared/src/commonMain/kotlin/.../domain/useCase/MeotimeUseCases.kt` — add `setAppOverlayEnabled`; remove global usage-overlay pref methods.
- Modify: `shared/src/commonMain/kotlin/.../monitoring/SessionSnapshot.kt` — add `overlayEnabled` (default true).
- Modify: `shared/src/commonMain/kotlin/.../monitoring/MonitoringCore.kt` — carry per-app overlay flag; emit tracker decision only when enabled.
- Modify: `androidApp/src/main/kotlin/.../AppContainer.kt` — remove global pref gate; gate tracker by snapshot.overlayEnabled + service-stop gate; hide current tracker when app's overlay becomes disabled.
- Modify: `shared/src/commonMain/kotlin/.../monitoring/UsageTrackerGate.kt` — keep service stop/resume (overlay-pref responsibility removed); simplify or repurpose.
- Modify: `shared/src/commonMain/kotlin/.../presentation/appsettings/AppSettingsViewModel.kt` and `AppSettingsScreen.kt` — overlay toggle row/state/action.
- Modify: `shared/src/commonMain/kotlin/.../presentation/settings/SettingsViewModel.kt` and `SettingsScreen.kt` — language-only.
- Modify: `shared/src/commonMain/kotlin/.../presentation/i18n/AppStrings.kt` — add per-app overlay strings; adjust settings copy if needed.
- Test: `shared/src/commonTest/kotlin/.../presentation/settings/SettingsViewModelTest.kt` — update for language-only VM.
- Tests: `.../domain/useCase/SettingsPrefsUseCasesTest.kt` (remove global overlay cases / adapt), `.../presentation/appsettings/AppSettingsViewModelTest.kt`, `.../monitoring/UsageTrackerGateTest.kt` and/or core/container-relevant unit tests, repo/dao tests as existing patterns allow.

### Task 1: Per-app overlay field + DB migration

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/data/local/entity/MonitoredAppEntity.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/domain/model/MonitoredApp.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/data/local/MonitoredAppDao.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/data/local/MeotimeMigrations.kt`
- Modify: `shared/src/androidMain/kotlin/com/septaalfauzan/meotime/data/local/MeotimeMigrations.android.kt`
- Modify: `shared/src/iosMain/kotlin/com/septaalfauzan/meotime/data/local/MeotimeMigrations.ios.kt`
- Modify: `shared/src/androidMain/kotlin/com/septaalfauzan/meotime/data/local/PlatformDatabase.android.kt`
- Modify: `shared/src/iosMain/kotlin/com/septaalfauzan/meotime/data/local/PlatformDatabase.ios.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/data/local/MeotimeDatabase.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/data/repository/ScreenTimeRepository.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/data/repository/ScreenTimeRepositoryImpl.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/data/repository/ScreenTimeRepositoryImplTest.kt` (or nearest existing repo test; create only if needed)

**Interfaces:**
- `MonitoredAppEntity(..., val overlayEnabled: Boolean = true)`
- `MonitoredApp(..., val overlayEnabled: Boolean = true)`
- `MonitoredAppDao.setOverlayEnabled(packageName: String, enabled: Boolean, updatedAt: Long)`
- `ScreenTimeRepository.setAppOverlayEnabled(packageName: String, enabled: Boolean)`
- DB version = 5; `MIGRATION_4_5_SQL = listOf("ALTER TABLE `monitored_apps` ADD COLUMN `overlayEnabled` INTEGER NOT NULL DEFAULT 1")`

- [ ] **Step 1: Write failing test** for repo mapping/default: new/inserted app has `overlayEnabled == true`; `setAppOverlayEnabled(pkg,false)` persists and re-read shows false. Use existing fake/real repo test pattern in codebase.
- [ ] **Step 2: Run test to verify fail.**
- [ ] **Step 3: Implement field/migration/dao/repo mapping** (defaults true; include overlayEnabled in toDomain and insert paths as needed).
- [ ] **Step 4: Run tests to verify pass.**
- [ ] **Step 5: Commit** (`feat: add per-app overlay enabled field`)

### Task 2: Use case + app settings VM for per-app overlay

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/domain/useCase/MeotimeUseCases.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/appsettings/AppSettingsViewModel.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/appsettings/AppSettingsViewModelTest.kt`
- Modify: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/domain/useCase/SettingsPrefsUseCasesTest.kt` (remove/replace global overlay pref cases)

**Interfaces:**
- `MeotimeUseCases.setAppOverlayEnabled(packageName: String, enabled: Boolean)`
- `AppSettingsUiState` gains overlay state fields mirroring monitoring-toggle pattern (`updatingOverlay`, `overlayUpdateFailed`, `requestedOverlayEnabled` or equivalent) and/or reads from app.overlayEnabled.
- `AppSettingsViewModel.setOverlayEnabled(enabled: Boolean)` verifies by re-read like `setMonitoringEnabled`.

- [ ] **Step 1: Write failing VM tests** (loads overlayEnabled default true; toggling false updates after verified read; failed write leaves overlayEnabled unchanged and reports failure).
- [ ] **Step 2: Run tests to verify fail.**
- [ ] **Step 3: Implement use case + VM logic** (non-optimistic, re-read verify). Remove global `observeUsageOverlayEnabled`/`setUsageOverlayEnabled` from `MeotimeUseCases` and update `SettingsPrefsUseCasesTest` to only cover language pref.
- [ ] **Step 4: Run tests to verify pass.**
- [ ] **Step 5: Commit** (`feat: add per-app overlay toggle state`)

### Task 3: App settings UI + global settings language-only

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/appsettings/AppSettingsScreen.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsScreen.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsViewModel.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/i18n/AppStrings.kt`
- Modify: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/settings/SettingsViewModelTest.kt`

**Interfaces:**
- `AppSettingsScreen` shows an "Usage overlay" switch row (title/description from strings) bound to app overlay state; calls `viewModel.setOverlayEnabled`.
- `SettingsScreen` renders only Language section (+ header/footer/back). `SettingsViewModel` state becomes language-only.

- [ ] **Step 1: Add/adjust string keys** for per-app overlay row (EN/ID). Keep semantics clear and reuse existing wording style.
- [ ] **Step 2: Implement UI/VM changes** (AppSettings overlay row; remove global overlay section/actions).
- [ ] **Step 3: Update/compile tests** (`./gradlew :shared:testAndroidHostTest --tests ...AppSettingsViewModelTest --tests ...SettingsViewModelTest`) to verify.
- [ ] **Step 4: Commit** (`feat: move usage overlay setting to app screen`)

### Task 4: Runtime per-app gating

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/monitoring/SessionSnapshot.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/monitoring/MonitoringCore.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/monitoring/UsageTrackerGate.kt`
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/AppContainer.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/monitoring/UsageTrackerGateTest.kt`
- Test: monitoring/core tests touching SessionSnapshot/decision (`shared/src/commonTest/.../monitoring/*` as needed)

**Interfaces:**
- `SessionSnapshot(..., val overlayEnabled: Boolean = true)`
- `UsageTrackerGate` remains service-stop gate (`isEnabled()/stopTracking()/resumeTracking()`); global overlay-pref method removed.
- AppContainer opens tracker only when service gate allows AND snapshot.overlayEnabled is true. When monitored app overlay becomes disabled for the currently tracked package, hide tracker immediately. Limit-blocking overlay path unchanged.

- [ ] **Step 1: Write failing tests** (snapshot/decision/gate): disabled per-app overlay -> no tracker open; enabled -> opens; service stop still suppresses.
- [ ] **Step 2: Run tests to verify fail.**
- [ ] **Step 3: Implement core/container/gate changes**. Track current package in AppContainer (`@Volatile private var trackedPackage: String? = null`), clear on close, observe `useCases.observeMonitoredApps()` and hide when tracked app overlayEnabled becomes false.
- [ ] **Step 4: Run tests to verify pass.**
- [ ] **Step 5: Commit** (`feat: gate usage tracker per monitored app`)

### Task 5: Verification

**Files:**
- No code changes expected (fix only if failures).

- [ ] **Step 1: Run focused tests** for touched areas.
- [ ] **Step 2: Run `./gradlew :shared:testAndroidHostTest`.**
- [ ] **Step 3: Run `./gradlew :androidApp:assembleDebug`.**
- [ ] **Step 4: Confirm manual acceptance points** (per-app toggle present, global settings language-only, limit blocker unaffected) in report.

## Notes for implementer

- `MonitoringCore` creates session from `repository.getMonitoredApp()`; carry `app.overlayEnabled` into `Session`/`SessionSnapshot`.
- Do not block limit ticking/enforcement when overlay is off; only skip tracker decision emission/show.
- `SettingsScreen` currently imports/uses overlay row/switch; remove cleanly.
- Keep `AppSettingsScreen` route/name unchanged.
- Update any tests constructing `SessionSnapshot` for new param (default keeps most safe).
