# Main-thread freeze fix Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stop Add app and Change daily limit from running PackageManager enumeration on the UI thread.

**Architecture:** Make the platform app-list seam suspend and offload its Android implementation to `Dispatchers.IO`. Add a single-package `AppLabelProvider` seam so limit screens resolve one label instead of scanning every launcher app. Add app loads its list in a coroutine; navigation callbacks stay on Main.

**Tech Stack:** Kotlin Multiplatform, Compose, coroutines 1.10.2, Gradle `:shared:testAndroidHostTest`.

**Spec:** `docs/superpowers/specs/2026-11-30-main-thread-freeze-fix-design.md`

## Global Constraints

- No Compose navigation call may run off Main.
- Blank platform label still falls back to package id; missing package still falls back to package id.
- Existing view-model tests use `UnconfinedTestDispatcher` as Main and expect eager results; keep that property via suspend fakes that do not suspend.
- Do not change which apps are offerable, persistence rules, or UI copy.

## Review Focus

- Cold provider read: UI must show `loading`, not freeze, and publish apps when the read completes — pinned in Task 3.
- Provider throws: `error` state, retryable — pinned in Tasks 1 and 3.
- Label provider throws: retryable `error` state — pinned in Task 2.
- Blank or missing label: package id fallback — pinned in Tasks 1 and 2.
- Pro flavor (`weeklyLimitsEnabled`): same fix on `WeeklyLimitViewModel` — pinned in Task 2.

---

### Task 1: Suspend platform seams and add single-label provider

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/domain/InstalledApps.kt`
- Create: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/domain/AppLabelProvider.kt`
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/apps/InstalledAppsProviderAndroid.kt`
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/apps/AppLabelResolver.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/App.kt`
- Modify: `androidApp/src/main/kotlin/com/septaalfauzan/meotime/AppContainer.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/domain/AppLabelProviderTest.kt`

**Interfaces:**
- Consumes: `InstalledApp`, `InstalledAppsProvider`, `ApplicationInfo`.
- Produces: `suspend fun InstalledAppsProvider.getInstalledApps(): List<InstalledApp>`; `fun interface AppLabelProvider { suspend fun labelFor(packageName: String): String? }`; `fun appLabelProviderFrom(provider: InstalledAppsProvider): AppLabelProvider`; `MeotimeAppDependencies.appLabelProvider: AppLabelProvider`.

- [ ] **Step 1: Write failing tests for fallback label semantics**

In `AppLabelProviderTest.kt`, with `pruned = appLabelProviderFrom(InstalledAppsProvider { listOf(InstalledApp("com.a", "App A"), InstalledApp("com.blank", "  ")) })`, assert via `runTest`: `labelFor("com.a") == "App A"`, `labelFor("com.blank") == null`, `labelFor("com.missing") == null`.

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew :shared:testAndroidHostTest --tests "*AppLabelProviderTest*"`
Expected: compile failure, symbols missing.

- [ ] **Step 3: Implement the seams**

`InstalledApps.kt`: change `getInstalledApps` to `suspend`. `AppLabelProvider.kt`: declare the fun interface and `appLabelProviderFrom` with the existing blank-label rule. `InstalledAppsProviderAndroid.kt`: wrap the existing body in `withContext(Dispatchers.IO) { ... }`. `AppLabelResolver.kt`: add `fun labelFor(packageName): String?` using the existing `applicationInfoOrNull`, `loadLabel`, `toString`, blank-to-null; add `asAppLabelProvider()` returning an `AppLabelProvider` that calls `labelFor` inside `withContext(Dispatchers.IO)`. `App.kt`: add `appLabelProvider` with default `appLabelProviderFrom(installedAppsProvider)`. `AppContainer.kt`: create one `AppLabelResolver`, use it for both `installedAppCheck` and pass `asAppLabelProvider()`.

- [ ] **Step 4: Run to verify pass**

Run: `./gradlew :shared:testAndroidHostTest --tests "*AppLabelProviderTest*"`
Expected: PASS.

- [ ] **Step 5: Commit**

`git add` the six source files and new test; commit `feat: offload platform app reads and add label seam`.

### Task 2: Limit screens use the label seam

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/limit/SetLimitViewModel.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/limit/WeeklyLimitViewModel.kt`
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/navigation/AppNavHost.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/limit/SetLimitViewModelTest.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/limit/WeeklyLimitViewModelTest.kt`

**Interfaces:**
- Consumes: `AppLabelProvider`, `appLabelProviderFrom`.
- Produces: `SetLimitViewModel(..., appLabelProvider: AppLabelProvider = appLabelProviderFrom(installedAppsProvider))` and the same parameter on `WeeklyLimitViewModel`; both call `labelFor` from their existing resolve coroutine.

- [ ] **Step 1: Write failing tests**

In `SetLimitViewModelTest.kt`, extend `newViewModel` with `appLabelProvider: AppLabelProvider = appLabelProviderFrom(installedAppsProvider)` and forward it. Add test `appNameComesFromLabelProviderWithoutFullScan`: a counting `InstalledAppsProvider` that would return `"Wrong"`, an `AppLabelProvider { "Instagram" }`; assert `state.value.appName == "Instagram"` and counting provider calls `== 0`. Add test `labelProviderFailureIsRetryable`: label provider throws; assert `state.value.error` then after switching it to return a label and `retry()` + `advanceUntilIdle()`, assert `!state.value.error`. Mirror both in `WeeklyLimitViewModelTest.kt`.

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew :shared:testAndroidHostTest --tests "*LimitViewModelTest*"`
Expected: compile failure, parameter missing.

- [ ] **Step 3: Implement**

Add the defaulted `appLabelProvider` parameter after `useCases` in both view models. Replace each `appLabel(packageName)` body with `appLabelProvider.labelFor(packageName)?.takeIf { it.isNotBlank() } ?: packageName`, keeping it `private suspend`. In `AppNavHost.kt`, pass `appLabelProvider = deps.appLabelProvider` to both constructions. Keep the surrounding `try/catch`, `CancellationException` rethrow, and write shape unchanged.

- [ ] **Step 4: Run to verify pass**

Run: `./gradlew :shared:testAndroidHostTest --tests "*LimitViewModelTest*"`
Expected: PASS, including existing tests for blank label and flaky provider.

- [ ] **Step 5: Commit**

Commit `fix: resolve limit labels without full app scan`.

### Task 3: Add app loads its list off the UI thread

**Files:**
- Modify: `shared/src/commonMain/kotlin/com/septaalfauzan/meotime/presentation/addapp/AddAppViewModel.kt`
- Test: `shared/src/commonTest/kotlin/com/septaalfauzan/meotime/presentation/addapp/AddAppViewModelTest.kt`

**Interfaces:**
- Consumes: `suspend InstalledAppsProvider.getInstalledApps()`.
- Produces: same public surface (`state`, `select`, `updateQuery`, `confirm`, `retry`); internal `load()` owns provider read, `hasPlatformApps`, icon loading, and observation.

- [ ] **Step 1: Write failing tests**

Add `CompletableDeferred` provider test: `val gate = CompletableDeferred<List<InstalledApp>>()`, `newViewModel(installedAppsProvider = InstalledAppsProvider { gate.await() })`; assert `state.value.loading`; complete with one app, `advanceUntilIdle()`, assert that app is the only `state.value.apps` package. Add provider-failure test: provider throws; assert `state.value.error` and `!state.value.loading`.

- [ ] **Step 2: Run to verify failure**

Run: `./gradlew :shared:testAndroidHostTest --tests "*AddAppViewModelTest*"`
Expected: FAIL — current constructor calls the provider before the gate can be observed.

- [ ] **Step 3: Implement**

Replace constructor property `allInstalled` with a mutable field initialised to `emptyList()`, and `hasPlatformApps` with a mutable field initialised to `false`. Add `loadJob: Job?`. `init { load() }`; `retry()` calls `load()`. `load()` cancels the prior job, sets `loading = apps.isEmpty(), error = false`, then launches `viewModelScope` to call `installedAppsProvider.getInstalledApps()` in a `try` with `CancellationException` rethrown and other exceptions publishing `AddAppUiState(loading = false, error = true)` and returning. On success assign `allInstalled`, `hasPlatformApps = apps.isNotEmpty()`, then call `loadIcons()` and `observe()`. Keep `visibleApps`, `loadIcons`, and `observe` logic otherwise unchanged.

- [ ] **Step 4: Run to verify pass**

Run: `./gradlew :shared:testAndroidHostTest --tests "*AddAppViewModelTest*"`
Expected: PASS, including the existing eager-state tests.

- [ ] **Step 5: Verify full suite and commit**

Run: `./gradlew :shared:testAndroidHostTest`
Expected: PASS. Commit `fix: keep add-app platform read off the UI thread`.
