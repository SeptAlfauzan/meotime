package com.septaalfauzan.meotime.presentation.settings

import com.septaalfauzan.meotime.FakeRepository
import com.septaalfauzan.meotime.FakeTodayKey
import com.septaalfauzan.meotime.data.repository.ScreenTimeRepository
import com.septaalfauzan.meotime.domain.useCase.MeotimeUseCases
import com.septaalfauzan.meotime.presentation.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The settings read and write the same sync keys as the rest of the app, so the fake has to be
 * reactive: [FakeRepository] hands every collector a snapshot, which would make "the view model
 * keeps observing" untestable. This wrapper keeps the delegate's behaviour everywhere else and
 * backs the two settings keys with one hot flow.
 */
private class ReactiveSyncRepository : ScreenTimeRepository by FakeRepository() {
    val values = MutableStateFlow<Map<String, String>>(emptyMap())
    var failWrites = false

    override fun observeSyncValue(key: String): Flow<String?> = values.map { it[key] }

    override suspend fun putSyncValue(key: String, value: String) {
        if (failWrites) throw IllegalStateException("simulated Room failure")
        values.update { it + (key to value) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val repository = ReactiveSyncRepository()
    private val useCases = MeotimeUseCases(repository, FakeTodayKey("2026-12-07"))

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newViewModel(): SettingsViewModel = SettingsViewModel(useCases)

    @Test
    fun defaultsToOverlayOnAndEnglish() {
        val viewModel = newViewModel()

        assertEquals(SettingsUiState(overlayEnabled = true, language = AppLanguage.EN), viewModel.state.value)
    }

    @Test
    fun reflectsStoredValues() {
        repository.values.value = mapOf(
            "usageOverlayEnabled" to "false",
            "appLanguage" to "id",
        )

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.overlayEnabled)
        assertEquals(AppLanguage.ID, viewModel.state.value.language)
    }

    @Test
    fun keepsObservingStoredValues() = runTest {
        val viewModel = newViewModel()

        repository.values.value = mapOf("usageOverlayEnabled" to "false")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.overlayEnabled)
    }

    @Test
    fun unknownStoredLanguageFallsBackToEnglish() {
        repository.values.value = mapOf("appLanguage" to "fr")

        val viewModel = newViewModel()

        assertEquals(AppLanguage.EN, viewModel.state.value.language)
    }

    @Test
    fun setOverlayEnabledPersistsTheValue() = runTest {
        val viewModel = newViewModel()

        viewModel.setOverlayEnabled(false)
        advanceUntilIdle()

        assertEquals("false", repository.values.value["usageOverlayEnabled"])
        assertFalse(viewModel.state.value.overlayEnabled)
    }

    @Test
    fun setLanguagePersistsTheCode() = runTest {
        val viewModel = newViewModel()

        viewModel.setLanguage(AppLanguage.ID)
        advanceUntilIdle()

        assertEquals("id", repository.values.value["appLanguage"])
        assertEquals(AppLanguage.ID, viewModel.state.value.language)
    }

    @Test
    fun enablingTheOverlayPersistsTrue() = runTest {
        repository.values.value = mapOf("usageOverlayEnabled" to "false")
        val viewModel = newViewModel()

        viewModel.setOverlayEnabled(true)
        advanceUntilIdle()

        assertEquals("true", repository.values.value["usageOverlayEnabled"])
        assertTrue(viewModel.state.value.overlayEnabled)
    }

    /**
     * A failed write must leave the controls where they were instead of crashing the scope or
     * showing a preference the app is not using. The observed value is the only source of truth.
     */
    @Test
    fun failedWritesLeaveTheStateUnchanged() = runTest {
        val viewModel = newViewModel()
        repository.failWrites = true

        viewModel.setOverlayEnabled(false)
        viewModel.setLanguage(AppLanguage.ID)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.overlayEnabled)
        assertEquals(AppLanguage.EN, viewModel.state.value.language)
    }
}
