package com.sambal.attendancetracker.presentation.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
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
import java.time.Clock
import javax.inject.Inject

data class TodayUiState(
    val isLoaded: Boolean = false,
    val weekday: Int = AppTime.MONDAY,
    val classes: List<SlotDisplayItem> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val clock: Clock,
        semesterRepository: SemesterRepository,
        private val subjectRepository: SubjectRepository,
        private val slotRepository: SlotRepository,
    ) : ViewModel() {
        private val weekdayFlow = MutableStateFlow(clock.currentAppWeekday())

        private val activeSubjectsFlow =
            semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(emptyList())
                } else {
                    subjectRepository.observeActiveSubjects(semester.id)
                }
            }

        private val todaySlotsFlow =
            weekdayFlow.flatMapLatest { weekday ->
                slotRepository.observeSlotsForWeekday(weekday)
            }

        val uiState: StateFlow<TodayUiState> =
            combine(
                weekdayFlow,
                activeSubjectsFlow,
                todaySlotsFlow,
            ) { weekday, subjects, slots ->
                TodayUiState(
                    isLoaded = true,
                    weekday = weekday,
                    classes = slots.toDisplayItems(subjects),
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = TodayUiState(weekday = weekdayFlow.value),
            )

        fun refreshToday() {
            weekdayFlow.value = clock.currentAppWeekday()
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
