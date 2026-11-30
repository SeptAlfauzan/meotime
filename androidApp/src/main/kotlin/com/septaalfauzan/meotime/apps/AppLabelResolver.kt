package com.septaalfauzan.meotime.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.septaalfauzan.meotime.domain.AppLabelProvider
import com.septaalfauzan.meotime.domain.InstalledAppCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resolves one package at a time. Kept apart from [InstalledAppsProviderAndroid] because the
 * dashboard only needs "does this row still point at something real?", and enumerating every
 * launcher activity to answer that would be wasted work on a cold start.
 */
class AppLabelResolver(private val context: Context) {

    /**
     * Whether the package still points at something on the device. The only question the
     * presentation layer asks of this class: the dashboard resolves it per row, and an app's own
     * settings screen resolves it for that one app, so a monitored row survives an uninstall.
     *
     * The app-settings screen still titles itself with the label stored on the monitored row, the
     * same string `MonitoringCore` puts in the overlay: a deep link names the app exactly as the
     * overlay did. The live label below is only for the limit editor, which has no row to read
     * when the app is not monitored yet.
     */
    fun isInstalled(packageName: String): Boolean = applicationInfoOrNull(packageName) != null

    /**
     * Live label for one package, or `null` when uninstalled, blank, or the host itself.
     *
     * The label comes from the launcher activity, the same source `InstalledAppsProviderAndroid`
     * uses for the add-app list. An application-level label can differ when an activity overrides
     * it; using that here would make the limit editor persist a name the user never picked.
     */
    fun labelFor(packageName: String): String? {
        if (packageName == context.packageName) return null
        val packageManager = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(packageName)
        return launchableActivities(packageManager, launcherIntent)
            .mapNotNull { it.activityInfo }
            .firstOrNull()
            ?.loadLabel(packageManager)
            ?.toString()
            ?.takeIf { it.isNotBlank() }
    }

    /** Adapts this resolver to the `fun interface` the presentation layer depends on. */
    fun asInstalledAppCheck(): InstalledAppCheck = InstalledAppCheck { packageName ->
        isInstalled(packageName)
    }

    /** Single-package label lookup, offloaded because `loadLabel` is a blocking platform read. */
    fun asAppLabelProvider(): AppLabelProvider = AppLabelProvider { packageName ->
        withContext(Dispatchers.IO) { labelFor(packageName) }
    }

    /**
     * An uninstalled app is a normal state here, not an error: a monitored app can disappear any
     * time and the dashboard has to keep rendering its row. `NameNotFoundException` is therefore
     * the answer for "gone", and nothing else is swallowed.
     */
    private fun applicationInfoOrNull(packageName: String): ApplicationInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getApplicationInfo(packageName, 0)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}
