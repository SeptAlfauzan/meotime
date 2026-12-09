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
 * The app-wide setting changed here: language.
 *
 * The default is the app's documented default, not "not read yet": English. The screen has no
 * separate loading or error state because the preference is local and always has an answer — a
 * missing key *is* the default — so rendering a skeleton would invent a wait that does not exist.
 * The state is populated from the observed preference rather than only seeded, so a value written
 * from anywhere else reaches this screen too.
 */
data class SettingsUiState(
    val language: AppLanguage = AppLanguage.EN,
)

/**
 * Reads and writes the app language preference.
 *
 * The write is not applied to [state] optimistically. The preference is observed back from the
 * repository, so the control only moves once the write is visible — a failed write leaves the radio
 * where it was instead of showing a setting the app is not using. The collector swallows read
 * failures and keeps the default, because a preference store that cannot be read must not take the
 * screen down with it.
 */
class SettingsViewModel(
    private val useCases: MeotimeUseCases,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            useCases.observeAppLanguage()
                .catch { }
                .collect { code -> _state.update { it.copy(language = AppLanguage.fromCode(code)) } }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            try {
                useCases.setAppLanguage(language.code)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // The observed preference is the source of truth: a failed write simply never
                // reaches the radio, so there is nothing to roll back and nothing to crash.
            }
        }
    }
}
