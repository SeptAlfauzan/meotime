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
 * The app-wide settings changed here: language and tracker design.
 *
 * The defaults are the app's documented defaults, not "not read yet": English
 * and the classic pill tracker. The screen has no separate loading or error
 * state because the preferences are local and always have an answer — a
 * missing key *is* the default — so rendering a skeleton would invent a wait
 * that does not exist. The state is populated from the observed preferences
 * rather than only seeded, so a value written from anywhere else reaches
 * this screen too.
 */
data class SettingsUiState(
    val language: AppLanguage = AppLanguage.EN,
    val trackerDesign: TrackerDesign = TrackerDesign.PILL,
)

/**
 * Reads and writes the app language and tracker-design preferences.
 *
 * The writes are not applied to [state] optimistically. The preferences are
 * observed back from the repository, so a control only moves once the write
 * is visible — a failed write leaves the radio where it was instead of
 * showing a setting the app is not using. The collectors swallow read
 * failures and keep the defaults, because a preference store that cannot be
 * read must not take the screen down with it.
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
        viewModelScope.launch {
            useCases.observeTrackerDesign()
                .catch { }
                .collect { design -> _state.update { it.copy(trackerDesign = design) } }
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

    fun setTrackerDesign(design: TrackerDesign) {
        viewModelScope.launch {
            try {
                useCases.setTrackerDesign(design)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                // The observed preference is the source of truth: a failed write simply never
                // reaches the radio, so there is nothing to roll back and nothing to crash.
            }
        }
    }
}
