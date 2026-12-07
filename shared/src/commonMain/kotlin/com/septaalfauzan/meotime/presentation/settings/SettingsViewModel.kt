package com.septaalfauzan.meotime.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.septaalfauzan.meotime.domain.useCase.MeotimeUseCases
import com.septaalfauzan.meotime.presentation.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The app-wide settings the user can change here.
 *
 * The defaults are the app's documented defaults, not "not read yet": overlay on and English. The
 * screen has no separate loading or error state because the preferences are local and always have
 * an answer — a missing key *is* the default — so rendering a skeleton would invent a wait that
 * does not exist. The state is still populated from the observed preferences rather than only
 * seeded, so a value written from anywhere else reaches this screen too.
 */
data class SettingsUiState(
    val overlayEnabled: Boolean = true,
    val language: AppLanguage = AppLanguage.EN,
)

/**
 * Reads and writes the two global preferences.
 *
 * The writes are not applied to [state] optimistically. The preference is observed back from the
 * repository, so the control only moves once the write is visible — a failed write leaves the
 * switch or radio where it was instead of showing a setting the app is not using. Both collectors
 * swallow read failures and keep the defaults, because a preference store that cannot be read must
 * not take the screen down with it.
 */
class SettingsViewModel(
    private val useCases: MeotimeUseCases,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            useCases.observeUsageOverlayEnabled()
                .catch { }
                .collect { enabled -> _state.update { it.copy(overlayEnabled = enabled) } }
        }
        viewModelScope.launch {
            useCases.observeAppLanguage()
                .catch { }
                .collect { code -> _state.update { it.copy(language = AppLanguage.fromCode(code)) } }
        }
    }

    fun setOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                useCases.setUsageOverlayEnabled(enabled)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // The observed preference is the source of truth: a failed write simply never
                // reaches the switch, so there is nothing to roll back and nothing to crash.
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            try {
                useCases.setAppLanguage(language.code)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // Same contract as the overlay write: stay on the language the app is using.
            }
        }
    }
}
