package com.sambal.attendancetracker.presentation.checkin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.calendar.CalendarMonthRange
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.usecase.CalendarDayData
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class HistoryCalendarUiState(
    val isLoaded: Boolean = false,
    val today: LocalDate = LocalDate.MIN,
    val visibleMonth: YearMonth = YearMonth.of(DEFAULT_YEAR, 1),
    val monthRange: CalendarMonthRange =
        CalendarMonthRange(
            startMonth = YearMonth.of(DEFAULT_YEAR, 1),
            endMonth = YearMonth.of(DEFAULT_YEAR, 2),
        ),
    val canGoPrevious: Boolean = false,
    val canGoNext: Boolean = false,
    val days: List<CalendarDayData> = emptyList(),
    val selectedDay: CalendarDayData? = null,
) {
    private companion object {
        const val DEFAULT_YEAR = 2026
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryCalendarViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        clock: Clock,
        observeCalendarBounds: ObserveCalendarBounds,
        private val observeCalendarMonth: ObserveCalendarMonth,
    ) : ViewModel() {
        private val initialMonth: YearMonth =
            savedStateHandle
                .get<String>(KEY_SELECTED_MONTH)
                ?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
                ?: YearMonth.from(clock.currentAppDate())

        private val selectedMonthFlow = MutableStateFlow(initialMonth)
        private val selectedDateFlow =
            MutableStateFlow(
                savedStateHandle
                    .get<String>(KEY_SELECTED_DATE)
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            )

        private val visibleMonthFlow =
            combine(observeCalendarBounds(), selectedMonthFlow) { (_, range), requestedMonth ->
                range.clamp(requestedMonth)
            }.distinctUntilChanged()

        private val monthDataFlow =
            visibleMonthFlow.flatMapLatest { month ->
                observeCalendarMonth(month)
            }

        val uiState: StateFlow<HistoryCalendarUiState> =
            combine(monthDataFlow, selectedDateFlow) { monthData, selectedDate ->
                val selectedDay =
                    selectedDate?.let { date ->
                        monthData.days.firstOrNull { it.date == date }
                    }
                HistoryCalendarUiState(
                    isLoaded = true,
                    today = monthData.today,
                    visibleMonth = monthData.month,
                    monthRange = monthData.monthRange,
                    canGoPrevious = monthData.monthRange.canGoPrevious(monthData.month),
                    canGoNext = monthData.monthRange.canGoNext(monthData.month),
                    days = monthData.days,
                    selectedDay = selectedDay,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = HistoryCalendarUiState(visibleMonth = initialMonth),
            )

        fun onSelectPage(pageIndex: Int) {
            val state = uiState.value
            if (!state.isLoaded) return
            if (pageIndex !in 0 until state.monthRange.monthCount) return
            updateSelectedMonth(state.monthRange.monthAt(pageIndex))
        }

        fun onPreviousMonth() {
            val state = uiState.value
            if (!state.isLoaded || !state.canGoPrevious) return
            updateSelectedMonth(state.visibleMonth.minusMonths(1))
        }

        fun onNextMonth() {
            val state = uiState.value
            if (!state.isLoaded || !state.canGoNext) return
            updateSelectedMonth(state.visibleMonth.plusMonths(1))
        }

        fun onDayTapped(date: LocalDate) {
            savedStateHandle[KEY_SELECTED_DATE] = date.toString()
            selectedDateFlow.value = date
        }

        fun onDismissDaySheet() {
            savedStateHandle.remove<String>(KEY_SELECTED_DATE)
            selectedDateFlow.value = null
        }

        private fun updateSelectedMonth(month: YearMonth) {
            val clamped =
                if (uiState.value.isLoaded) {
                    uiState.value.monthRange.clamp(month)
                } else {
                    month
                }
            if (clamped != selectedMonthFlow.value) {
                savedStateHandle[KEY_SELECTED_MONTH] = clamped.toString()
                selectedMonthFlow.value = clamped
                // Clear any open sheet from the previous month when switching months.
                onDismissDaySheet()
            }
        }

        private companion object {
            const val KEY_SELECTED_MONTH = "selected_month"
            const val KEY_SELECTED_DATE = "selected_date"
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
