package com.sambal.attendancetracker.presentation.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidationResult
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidator
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.presentation.components.SlotDisplayItem
import com.sambal.attendancetracker.presentation.components.toDisplayItems
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingTimetableUiState(
    val isLoaded: Boolean = false,
    val currentSetupWeekday: Int = AppTime.MONDAY,
    val isEditingDayFromSummary: Boolean = false,
    val slotsByWeekday: Map<Int, List<SlotDisplayItem>> = emptyMap(),
    val subjects: List<SubjectWithBalance> = emptyList(),
    val openingSubjectIndex: Int = 0,
    val openingAttendedInput: String = "",
    val openingTotalInput: String = "",
    val openingError: OpeningBalanceValidationResult? = null,
    val isSaving: Boolean = false,
) {
    val currentDaySlots: List<SlotDisplayItem>
        get() = slotsByWeekday[currentSetupWeekday].orEmpty()

    val currentOpeningSubject: SubjectWithBalance?
        get() = subjects.getOrNull(openingSubjectIndex)
}

sealed interface OnboardingTimetableNavEvent {
    data class ToStep(
        val step: OnboardingStep,
    ) : OnboardingTimetableNavEvent

    data object ToMainShell : OnboardingTimetableNavEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnboardingTimetableViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val semesterRepository: SemesterRepository,
        private val onboardingProgressStore: OnboardingProgressStore,
        private val subjectRepository: SubjectRepository,
        private val slotRepository: SlotRepository,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(OnboardingTimetableUiState())
        val uiState: StateFlow<OnboardingTimetableUiState> = _uiState.asStateFlow()

        private val _navEvents = MutableSharedFlow<OnboardingTimetableNavEvent>()
        val navEvents: SharedFlow<OnboardingTimetableNavEvent> = _navEvents.asSharedFlow()

        init {
            viewModelScope.launch {
                val settings = settingsRepository.getSettings()
                semesterRepository.getOrCreateCurrentSemester()
                _uiState.update { state ->
                    state.copy(
                        isLoaded = true,
                        currentSetupWeekday = settings.setupNextWeekday,
                    )
                }
            }
            observeTimetableState()
        }

        private fun observeTimetableState() {
            val activeSubjectsFlow =
                semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                    if (semester == null) {
                        flowOf(emptyList())
                    } else {
                        subjectRepository.observeActiveSubjects(semester.id)
                    }
                }
            viewModelScope.launch {
                combine(activeSubjectsFlow, slotRepository.observeActiveSlots()) { subjects, slots ->
                    subjects to slots
                }.collect { (subjects, slots) ->
                    val grouped =
                        (AppTime.MONDAY..AppTime.SUNDAY).associateWith { day ->
                            slots.filter { it.weekday == day }.toDisplayItems(subjects)
                        }
                    _uiState.update { state ->
                        val clampedIndex =
                            if (subjects.isEmpty()) 0 else state.openingSubjectIndex.coerceIn(0, subjects.lastIndex)
                        val subject = subjects.getOrNull(clampedIndex)
                        val balance = subject?.openingBalance
                        val shouldPrefill =
                            state.openingSubjectIndex != clampedIndex ||
                                (state.openingAttendedInput.isEmpty() && state.openingTotalInput.isEmpty())
                        state.copy(
                            slotsByWeekday = grouped,
                            subjects = subjects,
                            openingSubjectIndex = clampedIndex,
                            openingAttendedInput =
                                if (shouldPrefill && balance != null && balance.totalPeriods > 0) {
                                    balance.attendedPeriods.toString()
                                } else {
                                    state.openingAttendedInput
                                },
                            openingTotalInput =
                                if (shouldPrefill && balance != null && balance.totalPeriods > 0) {
                                    balance.totalPeriods.toString()
                                } else {
                                    state.openingTotalInput
                                },
                        )
                    }
                }
            }
        }

        fun onCompleteDay(restOfWeekNoClasses: Boolean = false) {
            val state = _uiState.value
            if (state.isSaving) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true) }
                if (state.isEditingDayFromSummary) {
                    onboardingProgressStore.setCurrentStep(OnboardingStep.TIMETABLE_SUMMARY)
                    _uiState.update { it.copy(isSaving = false, isEditingDayFromSummary = false) }
                    _navEvents.emit(OnboardingTimetableNavEvent.ToStep(OnboardingStep.TIMETABLE_SUMMARY))
                } else if (restOfWeekNoClasses || state.currentSetupWeekday >= AppTime.SUNDAY) {
                    settingsRepository.updateSetupProgress(
                        setupState = SetupState.IN_PROGRESS,
                        setupNextWeekday = AppTime.SUNDAY,
                    )
                    onboardingProgressStore.setCurrentStep(OnboardingStep.TIMETABLE_SUMMARY)
                    _uiState.update { it.copy(isSaving = false) }
                    _navEvents.emit(OnboardingTimetableNavEvent.ToStep(OnboardingStep.TIMETABLE_SUMMARY))
                } else {
                    val nextDay = state.currentSetupWeekday + 1
                    settingsRepository.updateSetupProgress(
                        setupState = SetupState.IN_PROGRESS,
                        setupNextWeekday = nextDay,
                    )
                    _uiState.update { it.copy(isSaving = false, currentSetupWeekday = nextDay) }
                }
            }
        }

        fun onEditDayFromSummary(weekday: Int) {
            if (weekday !in AppTime.MONDAY..AppTime.SUNDAY || _uiState.value.isSaving) return
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        currentSetupWeekday = weekday,
                        isEditingDayFromSummary = true,
                    )
                }
                onboardingProgressStore.setCurrentStep(OnboardingStep.TIMETABLE_DAY)
                _navEvents.emit(OnboardingTimetableNavEvent.ToStep(OnboardingStep.TIMETABLE_DAY))
            }
        }

        fun onSummaryLooksGood() {
            val state = _uiState.value
            if (state.isSaving) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true) }
                val nextStep =
                    if (state.subjects.isNotEmpty()) {
                        _uiState.update { it.withOpeningSubject(index = 0) }
                        OnboardingStep.OPENING_COUNTS
                    } else {
                        OnboardingStep.ALL_SET
                    }
                onboardingProgressStore.setCurrentStep(nextStep)
                _uiState.update { it.copy(isSaving = false) }
                _navEvents.emit(OnboardingTimetableNavEvent.ToStep(nextStep))
            }
        }

        fun onOpeningInputsChange(
            attended: String,
            total: String,
        ) {
            _uiState.update {
                it.copy(
                    openingAttendedInput = attended,
                    openingTotalInput = total,
                    openingError = null,
                )
            }
        }

        fun onOpeningSaveNext() {
            val state = _uiState.value
            val subject = state.currentOpeningSubject
            if (subject == null || state.isSaving) return

            val validation =
                OpeningBalanceValidator.validate(
                    rawAttended = state.openingAttendedInput,
                    rawTotal = state.openingTotalInput,
                    allowBothBlank = false,
                )
            if (validation !is OpeningBalanceValidationResult.Valid) {
                _uiState.update { it.copy(openingError = validation) }
            } else {
                viewModelScope.launch {
                    _uiState.update { it.copy(isSaving = true, openingError = null) }
                    subjectRepository.upsertOpeningBalance(
                        subjectId = subject.subject.id,
                        attendedPeriods = validation.attended,
                        totalPeriods = validation.total,
                    )
                    onOpeningSkip(skipAll = false)
                }
            }
        }

        fun onOpeningSkip(skipAll: Boolean = false) {
            val state = _uiState.value
            val nextIndex = state.openingSubjectIndex + 1
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, openingError = null) }
                if (!skipAll && nextIndex < state.subjects.size) {
                    _uiState.update { it.withOpeningSubject(nextIndex).copy(isSaving = false) }
                } else {
                    onboardingProgressStore.setCurrentStep(OnboardingStep.ALL_SET)
                    _uiState.update { it.copy(isSaving = false) }
                    _navEvents.emit(OnboardingTimetableNavEvent.ToStep(OnboardingStep.ALL_SET))
                }
            }
        }

        fun onAllSetFinish() {
            if (_uiState.value.isSaving) return
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true) }
                // Only mark setup ACTIVE here so check-ins stay disabled until confirmation.
                settingsRepository.updateSetupProgress(
                    setupState = SetupState.ACTIVE,
                    setupNextWeekday = AppTime.SUNDAY,
                )
                onboardingProgressStore.markSetupComplete()
                alarmScheduler.rescheduleNextAlarm()
                _uiState.update { it.copy(isSaving = false) }
                _navEvents.emit(OnboardingTimetableNavEvent.ToMainShell)
            }
        }

        fun onBackPressed(
            currentStep: OnboardingStep,
            onNavigateToStep: (OnboardingStep) -> Unit,
        ) {
            val state = _uiState.value
            if (state.isSaving) return
            when (currentStep) {
                OnboardingStep.TIMETABLE_DAY -> handleTimetableDayBack(state, onNavigateToStep)
                OnboardingStep.TIMETABLE_SUMMARY -> navigateBackToStep(OnboardingStep.TIMETABLE_DAY, onNavigateToStep)
                OnboardingStep.OPENING_COUNTS ->
                    if (state.openingSubjectIndex > 0) {
                        _uiState.update { it.withOpeningSubject(state.openingSubjectIndex - 1) }
                    } else {
                        navigateBackToStep(OnboardingStep.TIMETABLE_SUMMARY, onNavigateToStep)
                    }
                OnboardingStep.ALL_SET -> {
                    val target =
                        if (state.subjects.isEmpty()) {
                            OnboardingStep.TIMETABLE_SUMMARY
                        } else {
                            _uiState.update { it.withOpeningSubject(state.subjects.lastIndex) }
                            OnboardingStep.OPENING_COUNTS
                        }
                    navigateBackToStep(target, onNavigateToStep)
                }
                else -> Unit
            }
        }

        private fun handleTimetableDayBack(
            state: OnboardingTimetableUiState,
            onNavigateToStep: (OnboardingStep) -> Unit,
        ) {
            if (state.isEditingDayFromSummary) {
                _uiState.update { it.copy(isEditingDayFromSummary = false) }
                navigateBackToStep(OnboardingStep.TIMETABLE_SUMMARY, onNavigateToStep)
            } else if (state.currentSetupWeekday > AppTime.MONDAY) {
                val previousDay = state.currentSetupWeekday - 1
                viewModelScope.launch {
                    settingsRepository.updateSetupProgress(
                        setupState = SetupState.IN_PROGRESS,
                        setupNextWeekday = previousDay,
                    )
                    _uiState.update { it.copy(currentSetupWeekday = previousDay) }
                }
            } else {
                navigateBackToStep(OnboardingStep.BASICS_DONE, onNavigateToStep)
            }
        }

        private fun navigateBackToStep(
            targetStep: OnboardingStep,
            onNavigateToStep: (OnboardingStep) -> Unit,
        ) {
            viewModelScope.launch {
                onboardingProgressStore.setCurrentStep(targetStep)
            }
            onNavigateToStep(targetStep)
        }
    }

private fun OnboardingTimetableUiState.withOpeningSubject(index: Int): OnboardingTimetableUiState {
    val balance =
        subjects
            .getOrNull(index)
            ?.openingBalance
    return copy(
        openingSubjectIndex = index,
        openingAttendedInput =
            if (balance != null && balance.totalPeriods > 0) balance.attendedPeriods.toString() else "",
        openingTotalInput =
            if (balance != null && balance.totalPeriods > 0) balance.totalPeriods.toString() else "",
        openingError = null,
    )
}
