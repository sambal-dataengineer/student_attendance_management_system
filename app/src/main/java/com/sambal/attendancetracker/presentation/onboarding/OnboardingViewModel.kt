package com.sambal.attendancetracker.presentation.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.PeriodValidationResult
import com.sambal.attendancetracker.domain.model.SettingsValidator
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.TargetValidationResult
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val isLoaded: Boolean = false,
    val selectedPresetMinutes: Int? = AppSettings.DEFAULT_PERIOD_MINUTES,
    val isOtherSelected: Boolean = false,
    val customPeriodInput: String = "",
    val periodError: PeriodValidationResult? = null,
    val targetPercent: Int = AppSettings.DEFAULT_TARGET_PERCENT,
    val targetError: TargetValidationResult? = null,
    val isSaving: Boolean = false,
)

sealed interface OnboardingNavEvent {
    data class ToStep(
        val step: OnboardingStep,
    ) : OnboardingNavEvent
}

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val semesterRepository: SemesterRepository,
        private val onboardingProgressStore: OnboardingProgressStore,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(OnboardingUiState())
        val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

        private val _navEvents = MutableSharedFlow<OnboardingNavEvent>()
        val navEvents: SharedFlow<OnboardingNavEvent> = _navEvents.asSharedFlow()

        init {
            viewModelScope.launch {
                val settings = settingsRepository.getSettings()
                val isPreset = settings.periodMinutes in SettingsValidator.PERIOD_PRESETS
                _uiState.update { state ->
                    state.copy(
                        isLoaded = true,
                        selectedPresetMinutes = if (isPreset) settings.periodMinutes else null,
                        isOtherSelected = !isPreset,
                        customPeriodInput = if (isPreset) "" else settings.periodMinutes.toString(),
                        targetPercent = settings.targetPercent,
                    )
                }
            }
        }

        fun onWelcomeContinue() {
            if (_uiState.value.isSaving) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true) }
                onboardingProgressStore.setCurrentStep(OnboardingStep.PERIOD_LENGTH)
                _uiState.update { it.copy(isSaving = false) }
                _navEvents.emit(OnboardingNavEvent.ToStep(OnboardingStep.PERIOD_LENGTH))
            }
        }

        fun onSelectPreset(minutes: Int) {
            _uiState.update {
                it.copy(
                    selectedPresetMinutes = minutes,
                    isOtherSelected = false,
                    periodError = null,
                )
            }
        }

        fun onSelectOther() {
            _uiState.update {
                it.copy(
                    selectedPresetMinutes = null,
                    isOtherSelected = true,
                    periodError = null,
                )
            }
        }

        fun onCustomPeriodInputChange(raw: String) {
            val validation =
                if (raw.isEmpty()) {
                    null
                } else {
                    SettingsValidator.validatePeriodMinutes(raw) as? PeriodValidationResult.OutOfRange
                        ?: SettingsValidator.validatePeriodMinutes(raw) as? PeriodValidationResult.NotANumber
                }
            _uiState.update {
                it.copy(
                    selectedPresetMinutes = null,
                    isOtherSelected = true,
                    customPeriodInput = raw,
                    periodError = validation,
                )
            }
        }

        fun onPeriodNext() {
            val state = _uiState.value
            if (state.isSaving) return
            val validation = validateCurrentPeriod(state)
            if (validation !is PeriodValidationResult.Valid) {
                _uiState.update { it.copy(periodError = validation) }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, periodError = null) }
                val safeTarget =
                    when (val targetResult = SettingsValidator.validateTargetPercent(state.targetPercent)) {
                        is TargetValidationResult.Valid -> targetResult.percent
                        is TargetValidationResult.OutOfRange -> AppSettings.DEFAULT_TARGET_PERCENT
                    }
                settingsRepository.updatePreferences(
                    periodMinutes = validation.minutes,
                    targetPercent = safeTarget,
                )
                onboardingProgressStore.setCurrentStep(OnboardingStep.TARGET_PERCENT)
                _uiState.update { it.copy(isSaving = false) }
                _navEvents.emit(OnboardingNavEvent.ToStep(OnboardingStep.TARGET_PERCENT))
            }
        }

        fun onTargetPercentChange(percent: Int) {
            val validation = SettingsValidator.validateTargetPercent(percent)
            _uiState.update {
                it.copy(
                    targetPercent = percent,
                    targetError = validation as? TargetValidationResult.OutOfRange,
                )
            }
        }

        fun onTargetNext() {
            val state = _uiState.value
            if (state.isSaving) return
            val targetValidation = SettingsValidator.validateTargetPercent(state.targetPercent)
            if (targetValidation !is TargetValidationResult.Valid) {
                _uiState.update { it.copy(targetError = targetValidation) }
                return
            }

            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, targetError = null) }
                val periodMinutes =
                    when (val periodValidation = validateCurrentPeriod(state)) {
                        is PeriodValidationResult.Valid -> periodValidation.minutes
                        else -> settingsRepository.getSettings().periodMinutes
                    }
                settingsRepository.updatePreferences(
                    periodMinutes = periodMinutes,
                    targetPercent = targetValidation.percent,
                )
                onboardingProgressStore.setCurrentStep(OnboardingStep.BASICS_DONE)
                _uiState.update { it.copy(isSaving = false) }
                _navEvents.emit(OnboardingNavEvent.ToStep(OnboardingStep.BASICS_DONE))
            }
        }

        fun onBasicsDoneContinue() {
            if (_uiState.value.isSaving) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true) }
                semesterRepository.getOrCreateCurrentSemester()
                settingsRepository.updateSetupProgress(
                    setupState = SetupState.IN_PROGRESS,
                    setupNextWeekday = AppTime.MONDAY,
                )
                onboardingProgressStore.markBasicsDone()
                _uiState.update { it.copy(isSaving = false) }
                _navEvents.emit(OnboardingNavEvent.ToStep(OnboardingStep.TIMETABLE_DAY))
            }
        }

        fun onStepBack(currentStep: OnboardingStep) {
            val previous = currentStep.previousOrNull() ?: return
            viewModelScope.launch {
                onboardingProgressStore.setCurrentStep(previous)
            }
        }

        private fun validateCurrentPeriod(state: OnboardingUiState): PeriodValidationResult =
            if (state.isOtherSelected) {
                SettingsValidator.validatePeriodMinutes(state.customPeriodInput)
            } else {
                state.selectedPresetMinutes?.let { SettingsValidator.validatePeriodMinutes(it) }
                    ?: PeriodValidationResult.Empty
            }
    }
