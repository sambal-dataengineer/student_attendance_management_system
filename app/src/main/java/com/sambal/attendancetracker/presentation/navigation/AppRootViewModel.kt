package com.sambal.attendancetracker.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppRootUiState {
    data object Loading : AppRootUiState

    data class Ready(
        val startAtMainShell: Boolean,
        val initialStep: OnboardingStep,
    ) : AppRootUiState
}

@HiltViewModel
class AppRootViewModel
    @Inject
    constructor(
        private val onboardingProgressStore: OnboardingProgressStore,
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<AppRootUiState>(AppRootUiState.Loading)
        val uiState: StateFlow<AppRootUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                // Read once at startup so step updates during onboarding do not reset the NavHost start destination.
                val progress = onboardingProgressStore.progress.first()
                val settings = settingsRepository.getSettings()
                val isSetupActive = settings.setupState == SetupState.ACTIVE
                val initialStep =
                    when {
                        isSetupActive -> OnboardingStep.ALL_SET
                        progress.isBasicsDone && progress.currentStep == OnboardingStep.BASICS_DONE ->
                            OnboardingStep.TIMETABLE_DAY
                        else -> progress.currentStep
                    }
                _uiState.value =
                    AppRootUiState.Ready(
                        startAtMainShell = isSetupActive,
                        initialStep = initialStep,
                    )
            }
        }
    }
