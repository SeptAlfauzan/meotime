@file:OptIn(ExperimentalCoroutinesApi::class)

package com.septaalfauzan.meotime.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppLabelProviderTest {

    /** Provider-derived fallback must keep the blank-label rule the view models used before. */
    @Test
    fun fallbackLabelProviderUsesNonNullNonBlankLabels() = runTest {
        val provider = appLabelProviderFrom(
            InstalledAppsProvider {
                listOf(
                    InstalledApp("com.a", "App A"),
                    InstalledApp("com.blank", "  "),
                )
            },
        )

        assertEquals("App A", provider.labelFor("com.a"))
        assertNull(provider.labelFor("com.blank"))
        assertNull(provider.labelFor("com.missing"))
    }
}
