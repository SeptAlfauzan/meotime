# Main-thread freeze on Add app / Change daily limit — short design

**Date:** 2026-11-30

## Intent

Opening **Add app** or **Change daily limit** sometimes stalls the UI for seconds. Both paths call `InstalledAppsProvider.getInstalledApps()` synchronously on the main thread: `AddAppViewModel.kt:103` in its constructor, and `SetLimitViewModel.kt:326` / `WeeklyLimitViewModel.kt:406` to resolve a single label. The Android provider enumerates every launcher activity and calls `loadLabel` per app. Cold PackageManager caches make that expensive; warm opens are fast, which is why it is intermittent.

## Goals

- UI thread never performs the launcher enumeration or label load.
- Limit screens stop scanning the whole device to name one package.
- Existing label/error/retry behaviour is preserved.

## Non-goals

- No cache invalidation scheme, no change to what apps are offerable, no visual redesign.
- No multi-second wait reduction guarantee: cold opens still wait for the background read, but show a responsive skeleton.

## Constraints

- Kotlin Multiplatform common code; coroutines 1.10.2 (`gradle/libs.versions.toml:21`). `Dispatchers.IO` available in common code.
- Android `PackageManager` calls are safe off main; Compose navigation callbacks must stay on Main.
- Existing tests create view models with `UnconfinedTestDispatcher` as Main and expect eager resolution; keep that working via suspend fakes that do not suspend.

## Approaches considered

1. **Only retarget `viewModelScope.launch` to `Dispatchers.IO`.** Rejected: Add app has no dispatcher to change (constructor property), and moving `save()`'s `onDone()` navigation off Main risks a crash.
2. **Add single-label seam + offload platform reads.** Chosen: suspend `InstalledAppsProvider`, Android implementation uses `withContext(Dispatchers.IO)`; new `AppLabelProvider` seam with a single-package Android lookup; limit view models consume the label seam; Add app loads its list in a coroutine.
3. **Process-wide installed-app cache.** Rejected for now: adds staleness on install/uninstall without being needed to stop the freeze.

## Design

- `InstalledAppsProvider.getInstalledApps()` becomes `suspend`; Android implementation offloads to `Dispatchers.IO`.
- New `AppLabelProvider { suspend fun labelFor(packageName): String? }`. Android adapter resolves one `ApplicationInfo` and its label on `Dispatchers.IO`. A default implementation derived from `InstalledAppsProvider` keeps non-Android hosts and existing tests working.
- `MeotimeAppDependencies` gains `appLabelProvider`; Android `AppContainer` supplies the single-package implementation.
- `SetLimitViewModel` / `WeeklyLimitViewModel` take `appLabelProvider` (defaulting to the provider-derived fallback) and use `labelFor()` instead of scanning; blank labels still fall back to the package id.
- `AddAppViewModel` loads the platform list in `viewModelScope`, publishes `hasPlatformApps`, then loads icons and observes monitored apps. Provider failure becomes the existing `error` state; `retry()` repeats the whole load.

Builder left to decide: exact internal field names in `AddAppViewModel` and whether `AppLabelResolver` owns the new label method or a separate Android class is used. Both are local choices that do not change behaviour.
