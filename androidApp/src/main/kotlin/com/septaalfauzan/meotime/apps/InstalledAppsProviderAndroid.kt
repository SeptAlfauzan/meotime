package com.septaalfauzan.meotime.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import com.septaalfauzan.meotime.domain.InstalledApp
import com.septaalfauzan.meotime.domain.InstalledAppsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Launcher-visible apps, which is the closest thing Android offers to "apps the user can limit":
 * the monitoring service can only ever see an app that was started somehow, and a
 * non-launchable app is not something a user picks on the add-app screen.
 *
 * Meotime itself is filtered out, and one entry is kept per package so a device with several
 * launcher activities for the same app (some launchers) does not produce duplicates.
 */
class InstalledAppsProviderAndroid(private val context: Context) : InstalledAppsProvider {

    override suspend fun getInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        launchableActivities(packageManager, launcherIntent)
            .mapNotNull { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
                val packageName = activityInfo.packageName
                if (packageName == context.packageName) return@mapNotNull null
                val appName = activityInfo.loadLabel(packageManager).toString()
                InstalledApp(packageName = packageName, appName = appName)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName }
    }
}

/** Shared by the full add-app list and the one-package label lookup so both read the same label. */
internal fun launchableActivities(
    packageManager: PackageManager,
    intent: Intent,
): List<ResolveInfo> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(intent, 0)
    }
