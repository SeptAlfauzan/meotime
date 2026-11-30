package com.septaalfauzan.meotime.domain

/**
 * Resolves one package's live display label without enumerating the whole device.
 *
 * A blank or unavailable label is `null`, not the package id: the fallback to the stable key
 * belongs to the caller, which can apply its own rule without a second platform read.
 */
fun interface AppLabelProvider {
    suspend fun labelFor(packageName: String): String?
}

/**
 * Fallback for hosts that have no single-package label seam. It reuses the existing full app
 * list, so it is deliberately not the implementation used on Android: the limit screen would
 * scan every launcher app just to name one. It keeps non-Android hosts and tests working with
 * the same blank-label rule the view models applied before the seam existed.
 */
fun appLabelProviderFrom(installedAppsProvider: InstalledAppsProvider): AppLabelProvider =
    AppLabelProvider { packageName ->
        installedAppsProvider.getInstalledApps()
            .firstOrNull { it.packageName == packageName }
            ?.appName
            ?.takeIf { it.isNotBlank() }
    }
