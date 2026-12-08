package com.sambal.attendancetracker.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.PeriodValidationResult
import com.sambal.attendancetracker.domain.model.SettingsValidator
import com.sambal.attendancetracker.domain.model.TargetValidationResult
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val isLoaded: Boolean = false,
    val savedPeriodMinutes: Int = AppSettings.DEFAULT_PERIOD_MINUTES,
    val selectedPresetMinutes: Int? = AppSettings.DEFAULT_PERIOD_MINUTES,
    val isOtherSelected: Boolean = false,
    val customPeriodInput: String = "",
    val periodError: PeriodValidationResult? = null,
    val savedTargetPercent: Int = AppSettings.DEFAULT_TARGET_PERCENT,
    val targetPercent: Int = AppSettings.DEFAULT_TARGET_PERCENT,
    val targetError: TargetValidationResult? = null,
    val demoActionText: DemoActionUiText? = null,
    val isDemoConfirmVisible: Boolean = false,
    val isLoadingDemoData: Boolean = false,
)

sealed interface SettingsEvent {
    data object Saved : SettingsEvent

    data class DemoLoaded(
        val message: String,
    ) : SettingsEvent
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val demoAction: SettingsDemoAction,
    ) : ViewModel() {
        constructor(settingsRepository: SettingsRepository) : this(
            settingsRepository = settingsRepository,
            demoAction = NoOpSettingsDemoAction,
        )

        private val _uiState =
            MutableStateFlow(
                SettingsUiState(demoActionText = demoAction.uiText),
            )
        val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

        private val _events = MutableSharedFlow<SettingsEvent>()
        val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

        init {
            viewModelScope.launch {
                val initial = settingsRepository.getSettings()
                applyLoadedSettings(initial)

                // Keep UI synced if settings change externally without clobbering an invalid custom draft.
                settingsRepository.observeSettings().drop(1).collect { latest ->
                    val current = _uiState.value
                    val hasInvalidCustomDraft = current.isOtherSelected && current.periodError != null
                    if (!hasInvalidCustomDraft) {
                        applyLoadedSettings(latest)
                    } else {
                        _uiState.update {
                            it.copy(
                                savedPeriodMinutes = latest.periodMinutes,
                                savedTargetPercent = latest.targetPercent,
                                targetPercent = latest.targetPercent,
                                targetError = null,
                            )
                        }
                    }
                }
            }
        }

        fun onSelectPreset(minutes: Int) {
            val validation = SettingsValidator.validatePeriodMinutes(minutes)
            if (validation !is PeriodValidationResult.Valid) {
                _uiState.update { it.copy(periodError = validation) }
                return
            }

            _uiState.update {
                it.copy(
                    selectedPresetMinutes = minutes,
                    isOtherSelected = false,
                    periodError = null,
                )
            }
            persistPreferences(
                periodMinutes = validation.minutes,
                targetPercent = _uiState.value.savedTargetPercent,
            )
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
            val validation = SettingsValidator.validatePeriodMinutes(raw)
            when (validation) {
                is PeriodValidationResult.Valid -> {
                    _uiState.update {
                        it.copy(
                            selectedPresetMinutes = null,
                            isOtherSelected = true,
                            customPeriodInput = raw,
                            periodError = null,
                        )
                    }
                    persistPreferences(
                        periodMinutes = validation.minutes,
                        targetPercent = _uiState.value.savedTargetPercent,
                    )
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            selectedPresetMinutes = null,
                            isOtherSelected = true,
                            customPeriodInput = raw,
                            periodError = validation,
                        )
                    }
                }
            }
        }

        fun onTargetPercentChange(
            percent: Int,
            commit: Boolean = true,
        ) {
            val validation = SettingsValidator.validateTargetPercent(percent)
            when (validation) {
                is TargetValidationResult.Valid -> {
                    _uiState.update {
                        it.copy(
                            targetPercent = validation.percent,
                            targetError = null,
                        )
                    }
                    if (commit && validation.percent != _uiState.value.savedTargetPercent) {
                        persistPreferences(
                            periodMinutes = _uiState.value.savedPeriodMinutes,
                            targetPercent = validation.percent,
                        )
                    }
                }
                is TargetValidationResult.OutOfRange -> {
                    _uiState.update {
                        it.copy(
                            targetPercent = percent,
                            targetError = validation,
                        )
                    }
                }
            }
        }

        private fun persistPreferences(
            periodMinutes: Int,
            targetPercent: Int,
        ) {
            viewModelScope.launch {
                val updated =
                    settingsRepository.updatePreferences(
                        periodMinutes = periodMinutes,
                        targetPercent = targetPercent,
                    )
                _uiState.update {
                    it.copy(
                        savedPeriodMinutes = updated.periodMinutes,
                        savedTargetPercent = updated.targetPercent,
                    )
                }
                _events.emit(SettingsEvent.Saved)
            }
        }

        private fun applyLoadedSettings(settings: AppSettings) {
            val isPreset = settings.periodMinutes in SettingsValidator.PERIOD_PRESETS
            _uiState.update {
                it.copy(
                    isLoaded = true,
                    savedPeriodMinutes = settings.periodMinutes,
                    selectedPresetMinutes = if (isPreset) settings.periodMinutes else null,
                    isOtherSelected = !isPreset,
                    customPeriodInput = if (isPreset) "" else settings.periodMinutes.toString(),
                    periodError = null,
                    savedTargetPercent = settings.targetPercent,
                    targetPercent = settings.targetPercent,
                    targetError = null,
                )
            }
        }

        fun onDemoActionClick() {
            if (_uiState.value.demoActionText == null || _uiState.value.isLoadingDemoData) return
            _uiState.update { it.copy(isDemoConfirmVisible = true) }
        }

        fun onDismissDemoConfirm() {
            if (_uiState.value.isLoadingDemoData) return
            _uiState.update { it.copy(isDemoConfirmVisible = false) }
        }

        fun onConfirmLoadDemoData() {
            val demoText = _uiState.value.demoActionText ?: return
            if (_uiState.value.isLoadingDemoData) return

            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        isDemoConfirmVisible = false,
                        isLoadingDemoData = true,
                    )
                }
                try {
                    demoAction.loadDemoData()
                    _events.emit(SettingsEvent.DemoLoaded(demoText.completedMessage))
                } finally {
                    _uiState.update { it.copy(isLoadingDemoData = false) }
                }
            }
        }
    }
