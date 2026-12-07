package com.sambal.attendancetracker.presentation.timetable

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.currentAppWeekday
import com.sambal.attendancetracker.presentation.components.SlotDisplayItem
import com.sambal.attendancetracker.presentation.components.toDisplayItems
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

private const val KEY_SELECTED_WEEKDAY = "timetable_selected_weekday"
private const val KEY_IS_FULL_WEEK = "timetable_is_full_week"

data class TimetableUiState(
    val isLoaded: Boolean = false,
    val selectedWeekday: Int = AppTime.MONDAY,
    val isFullWeek: Boolean = false,
    val slotsByWeekday: Map<Int, List<SlotDisplayItem>> = emptyMap(),
    val hasAnyClasses: Boolean = false,
    val selectedSlotForActions: SlotDisplayItem? = null,
    val slotPendingDelete: SlotDisplayItem? = null,
)

private data class TimetableControlsState(
    val selectedWeekday: Int,
    val isFullWeek: Boolean,
    val selectedSlotForActions: SlotDisplayItem?,
    val slotPendingDelete: SlotDisplayItem?,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TimetableViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        clock: Clock,
        semesterRepository: SemesterRepository,
        private val subjectRepository: SubjectRepository,
        private val slotRepository: SlotRepository,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        private val initialWeekday =
            (savedStateHandle.get<Int>(KEY_SELECTED_WEEKDAY) ?: clock.currentAppWeekday())
                .coerceIn(AppTime.MONDAY, AppTime.SUNDAY)
        private val initialFullWeek = savedStateHandle.get<Boolean>(KEY_IS_FULL_WEEK) ?: false

        private val controls =
            MutableStateFlow(
                TimetableControlsState(
                    selectedWeekday = initialWeekday,
                    isFullWeek = initialFullWeek,
                    selectedSlotForActions = null,
                    slotPendingDelete = null,
                ),
            )

        private val activeSubjectsFlow =
            semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(emptyList())
                } else {
                    subjectRepository.observeActiveSubjects(semester.id)
                }
            }

        val uiState: StateFlow<TimetableUiState> =
            combine(
                controls,
                activeSubjectsFlow,
                slotRepository.observeActiveSlots(),
            ) { controlState, subjects, slots ->
                val grouped =
                    (AppTime.MONDAY..AppTime.SUNDAY).associateWith { day ->
                        slots.filter { it.weekday == day }.toDisplayItems(subjects)
                    }
                TimetableUiState(
                    isLoaded = true,
                    selectedWeekday = controlState.selectedWeekday,
                    isFullWeek = controlState.isFullWeek,
                    slotsByWeekday = grouped,
                    hasAnyClasses = grouped.values.any { it.isNotEmpty() },
                    selectedSlotForActions = controlState.selectedSlotForActions,
                    slotPendingDelete = controlState.slotPendingDelete,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue =
                    TimetableUiState(
                        selectedWeekday = controls.value.selectedWeekday,
                        isFullWeek = controls.value.isFullWeek,
                    ),
            )

        fun onSelectWeekday(weekday: Int) {
            if (weekday !in AppTime.MONDAY..AppTime.SUNDAY) return
            savedStateHandle[KEY_SELECTED_WEEKDAY] = weekday
            controls.update { it.copy(selectedWeekday = weekday) }
        }

        fun onToggleFullWeek(fullWeek: Boolean) {
            savedStateHandle[KEY_IS_FULL_WEEK] = fullWeek
            controls.update { it.copy(isFullWeek = fullWeek) }
        }

        fun onSlotTapped(item: SlotDisplayItem) {
            controls.update { it.copy(selectedSlotForActions = item) }
        }

        fun onDismissActionSheet() {
            controls.update { it.copy(selectedSlotForActions = null) }
        }

        fun onRequestDelete(item: SlotDisplayItem) {
            controls.update {
                it.copy(
                    selectedSlotForActions = null,
                    slotPendingDelete = item,
                )
            }
        }

        fun onDismissDeleteDialog() {
            controls.update { it.copy(slotPendingDelete = null) }
        }

        fun onConfirmDelete() {
            val target = controls.value.slotPendingDelete ?: return
            controls.update { it.copy(slotPendingDelete = null) }
            viewModelScope.launch {
                slotRepository.archiveSlot(target.id)
                alarmScheduler.rescheduleNextAlarm()
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
