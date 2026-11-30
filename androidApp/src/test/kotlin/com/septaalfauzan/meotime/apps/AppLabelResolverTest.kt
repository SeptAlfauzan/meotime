@file:OptIn(ExperimentalCoroutinesApi::class)
@file:Suppress("DEPRECATION")

package com.septaalfauzan.meotime.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals

private const val PACKAGE = "com.example.labelled"
private const val ACTIVITY_LABEL = "Launcher name"
private const val APPLICATION_LABEL = "Application name"

/** The limit editor's label must be the one the add-app list showed when the user picked the app. */
@RunWith(RobolectricTestRunner::class)
class AppLabelResolverTest {

    @Test
    fun labelForUsesTheLauncherActivityLabelLikeTheAddAppList() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val packageManager = context.packageManager
        val shadows = shadowOf(packageManager)

        val applicationInfo = ApplicationInfo().apply {
            packageName = PACKAGE
            nonLocalizedLabel = APPLICATION_LABEL
        }
        shadows.addPackage(PackageInfo().apply {
            packageName = PACKAGE
            this.applicationInfo = applicationInfo
        })

        val resolveInfo = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = PACKAGE
                name = "LauncherActivity"
                nonLocalizedLabel = ACTIVITY_LABEL
                this.applicationInfo = applicationInfo
            }
        }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        shadows.addResolveInfoForIntent(launcher, resolveInfo)
        shadows.addResolveInfoForIntent(Intent(launcher).setPackage(PACKAGE), resolveInfo)

        val addAppLabel = InstalledAppsProviderAndroid(context).getInstalledApps()
            .single { it.packageName == PACKAGE }.appName
        val limitLabel = AppLabelResolver(context).labelFor(PACKAGE)

        assertEquals(ACTIVITY_LABEL, addAppLabel)
        assertEquals(addAppLabel, limitLabel)
    }
}
