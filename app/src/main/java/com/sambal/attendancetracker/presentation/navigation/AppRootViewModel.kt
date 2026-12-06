package com.sambal.attendancetracker.presentation.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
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
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<AppRootUiState>(AppRootUiState.Loading)
        val uiState: StateFlow<AppRootUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                // Read once at startup so step updates during onboarding do not reset the NavHost start destination.
                val progress = onboardingProgressStore.progress.first()
                _uiState.value =
                    AppRootUiState.Ready(
                        startAtMainShell = progress.isBasicsDone,
                        initialStep = progress.currentStep,
                    )
            }
        }
    }
