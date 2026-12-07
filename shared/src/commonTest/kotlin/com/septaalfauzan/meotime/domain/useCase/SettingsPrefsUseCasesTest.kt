package com.septaalfauzan.meotime.domain.useCase

import com.septaalfauzan.meotime.FakeRepository
import com.septaalfauzan.meotime.FakeTodayKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SettingsPrefsUseCasesTest {

    private fun useCases(repository: FakeRepository = FakeRepository()) =
        MeotimeUseCases(repository, FakeTodayKey("2026-12-07"))

    @Test
    fun observeUsageOverlayEnabledDefaultsToTrueWhenMissing() = runTest {
        val useCases = useCases()

        assertTrue(useCases.observeUsageOverlayEnabled().first())
    }

    @Test
    fun observeUsageOverlayEnabledEmitsFalseWhenStoredFalse() = runTest {
        val repository = FakeRepository().apply { syncValues["usageOverlayEnabled"] = "false" }
        val useCases = useCases(repository)

        assertFalse(useCases.observeUsageOverlayEnabled().first())
    }

    @Test
    fun observeAppLanguageDefaultsToEnWhenMissing() = runTest {
        val useCases = useCases()

        assertEquals("en", useCases.observeAppLanguage().first())
    }

    @Test
    fun observeAppLanguageEmitsIdWhenStoredId() = runTest {
        val repository = FakeRepository().apply { syncValues["appLanguage"] = "id" }
        val useCases = useCases(repository)

        assertEquals("id", useCases.observeAppLanguage().first())
    }

    @Test
    fun setUsageOverlayEnabledWritesExpectedKeyAndValue() = runTest {
        val repository = FakeRepository()
        val useCases = useCases(repository)

        useCases.setUsageOverlayEnabled(false)

        assertEquals("false", repository.syncValues["usageOverlayEnabled"])
    }

    @Test
    fun setAppLanguageWritesExpectedKeyAndValue() = runTest {
        val repository = FakeRepository()
        val useCases = useCases(repository)

        useCases.setAppLanguage("id")

        assertEquals("id", repository.syncValues["appLanguage"])
    }
}
