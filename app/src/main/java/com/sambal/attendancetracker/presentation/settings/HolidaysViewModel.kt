package com.sambal.attendancetracker.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.Holiday
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.MarkHolidayResult
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.RemoveHolidayResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class HolidaysUiState(
    val isLoaded: Boolean = false,
    val today: LocalDate = LocalDate.MIN,
    val minSelectableDate: LocalDate = LocalDate.MIN,
    val maxSelectableDate: LocalDate = LocalDate.MAX,
    val todayHasAnswers: Boolean = false,
    val upcomingHolidays: List<Holiday> = emptyList(),
    val pastHolidays: List<Holiday> = emptyList(),
    val confirmRemoveDate: LocalDate? = null,
    val isWorking: Boolean = false,
)

sealed interface HolidaysEvent {
    data class ShowMarked(
        val date: LocalDate,
        val alreadyMarked: Boolean,
    ) : HolidaysEvent

    data object ShowLockedPast : HolidaysEvent

    data object ShowLockedAnswered : HolidaysEvent

    data class ShowRemoved(
        val date: LocalDate,
    ) : HolidaysEvent
}

@HiltViewModel
class HolidaysViewModel
    @Inject
    constructor(
        private val clock: Clock,
        holidayRepository: HolidayRepository,
        checkInRepository: CheckInRepository,
        private val markHoliday: MarkHoliday,
        private val removeHoliday: RemoveHoliday,
    ) : ViewModel() {
        private val confirmRemoveDateFlow = MutableStateFlow<LocalDate?>(null)
        private val isWorkingFlow = MutableStateFlow(false)
        private val eventsChannel = Channel<HolidaysEvent>(Channel.BUFFERED)
        val events: Flow<HolidaysEvent> = eventsChannel.receiveAsFlow()

        private val today = clock.currentAppDate()

        val uiState: StateFlow<HolidaysUiState> =
            combine(
                holidayRepository.observeAll(),
                checkInRepository.observeForDate(today),
                confirmRemoveDateFlow,
                isWorkingFlow,
            ) { holidays, todayCheckIns, confirmRemoveDate, isWorking ->
                val currentToday = clock.currentAppDate()
                val todayHasAnswers =
                    todayCheckIns.any { it.answer != null && it.answer != Answer.HOLIDAY }
                val upcoming =
                    holidays
                        .filter { !it.holidayDate.isBefore(currentToday) }
                        .sortedBy { it.holidayDate }
                val past =
                    holidays
                        .filter { it.holidayDate.isBefore(currentToday) }
                        .sortedByDescending { it.holidayDate }
                HolidaysUiState(
                    isLoaded = true,
                    today = currentToday,
                    minSelectableDate = if (todayHasAnswers) currentToday.plusDays(1) else currentToday,
                    maxSelectableDate = LocalDate.of(currentToday.year + MAX_YEARS_AHEAD, DECEMBER, DECEMBER_END),
                    todayHasAnswers = todayHasAnswers,
                    upcomingHolidays = upcoming,
                    pastHolidays = past,
                    confirmRemoveDate = confirmRemoveDate,
                    isWorking = isWorking,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = initialUiState(),
            )

        private fun initialUiState(): HolidaysUiState {
            val currentToday = clock.currentAppDate()
            return HolidaysUiState(
                today = currentToday,
                minSelectableDate = currentToday,
                maxSelectableDate = LocalDate.of(currentToday.year + MAX_YEARS_AHEAD, DECEMBER, DECEMBER_END),
            )
        }

        fun onAddHolidayDate(date: LocalDate) {
            if (isWorkingFlow.value) return
            viewModelScope.launch {
                isWorkingFlow.value = true
                try {
                    when (val result = markHoliday(date)) {
                        is MarkHolidayResult.Marked ->
                            eventsChannel.send(
                                HolidaysEvent.ShowMarked(
                                    date = result.date,
                                    alreadyMarked = result.alreadyMarked,
                                ),
                            )
                        MarkHolidayResult.LockedPast ->
                            eventsChannel.send(HolidaysEvent.ShowLockedPast)
                        MarkHolidayResult.LockedAnswered ->
                            eventsChannel.send(HolidaysEvent.ShowLockedAnswered)
                    }
                } finally {
                    isWorkingFlow.value = false
                }
            }
        }

        fun onRequestRemove(date: LocalDate) {
            if (date.isBefore(clock.currentAppDate())) {
                viewModelScope.launch {
                    eventsChannel.send(HolidaysEvent.ShowLockedPast)
                }
                return
            }
            confirmRemoveDateFlow.value = date
        }

        fun onDismissRemoveDialog() {
            confirmRemoveDateFlow.value = null
        }

        fun onConfirmRemove() {
            val date = confirmRemoveDateFlow.value ?: return
            if (isWorkingFlow.value) return
            confirmRemoveDateFlow.value = null
            viewModelScope.launch {
                isWorkingFlow.value = true
                try {
                    when (removeHoliday(date)) {
                        is RemoveHolidayResult.Removed ->
                            eventsChannel.send(HolidaysEvent.ShowRemoved(date))
                        RemoveHolidayResult.LockedPast ->
                            eventsChannel.send(HolidaysEvent.ShowLockedPast)
                        RemoveHolidayResult.LockedAnswered ->
                            eventsChannel.send(HolidaysEvent.ShowLockedAnswered)
                    }
                } finally {
                    isWorkingFlow.value = false
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
            const val MAX_YEARS_AHEAD = 2
            const val DECEMBER = 12
            const val DECEMBER_END = 31
        }
    }
