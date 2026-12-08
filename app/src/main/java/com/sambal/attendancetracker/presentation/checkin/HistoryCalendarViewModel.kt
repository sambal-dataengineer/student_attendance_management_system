package com.sambal.attendancetracker.presentation.checkin

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.calendar.CalendarClassRecord
import com.sambal.attendancetracker.domain.calendar.CalendarMonthRange
import com.sambal.attendancetracker.domain.calendar.answerWindow
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.CalendarDayData
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.ChangeAnswerResult
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.MarkHolidayResult
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.RemoveHolidayResult
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.domain.usecase.UndoResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

sealed interface HistoryCalendarEvent {
    data object ShowUndoSnackbar : HistoryCalendarEvent

    data class ShowAlreadyAnswered(
        val existingAnswer: Answer,
    ) : HistoryCalendarEvent

    data object ShowHolidayRejected : HistoryCalendarEvent

    data object ShowNothingToUndo : HistoryCalendarEvent

    data class ShowHolidayMarked(
        val date: LocalDate,
        val alreadyMarked: Boolean,
    ) : HistoryCalendarEvent

    data class ShowHolidayRemoved(
        val date: LocalDate,
    ) : HistoryCalendarEvent

    data object ShowHolidayLockedPast : HistoryCalendarEvent

    data object ShowHolidayLockedAnswered : HistoryCalendarEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryCalendarViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val clock: Clock,
        observeCalendarBounds: ObserveCalendarBounds,
        private val observeCalendarMonth: ObserveCalendarMonth,
        private val ensureCheckIns: EnsureCheckIns,
        private val answerCheckIn: AnswerCheckIn,
        private val changeAnswer: ChangeAnswer,
        private val undoLastAnswer: UndoLastAnswer,
        private val markHoliday: MarkHoliday,
        private val removeHoliday: RemoveHoliday,
        private val notificationCanceller: CheckInNotificationCanceller,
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
        private val refreshTickFlow = MutableStateFlow(0)
        private val eventsChannel = Channel<HistoryCalendarEvent>(Channel.BUFFERED)
        val events: Flow<HistoryCalendarEvent> = eventsChannel.receiveAsFlow()

        private val visibleMonthFlow =
            combine(observeCalendarBounds(), selectedMonthFlow) { (_, range), requestedMonth ->
                range.clamp(requestedMonth)
            }.distinctUntilChanged()

        private val monthDataFlow =
            combine(visibleMonthFlow, refreshTickFlow) { month, _ -> month }
                .flatMapLatest { month -> observeCalendarMonth(month) }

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

        init {
            refresh()
        }

        fun refresh() {
            val now = clock.instant()
            viewModelScope.launch {
                ensureCheckIns(now)
                refreshTickFlow.value += 1
            }
        }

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
            if (date in answerWindow(clock.currentAppDate())) {
                refresh()
            }
        }

        fun onDismissDaySheet() {
            savedStateHandle.remove<String>(KEY_SELECTED_DATE)
            selectedDateFlow.value = null
        }

        fun onAnswerClass(
            record: CalendarClassRecord,
            answer: Answer,
        ) {
            val checkInId = record.checkInId ?: return
            viewModelScope.launch {
                val now = clock.instant()
                if (record.answer == null) {
                    when (val result = answerCheckIn(checkInId = checkInId, answer = answer, now = now)) {
                        is AnswerCheckInResult.Recorded -> {
                            notificationCanceller.cancelForCheckIn(checkInId)
                            eventsChannel.send(HistoryCalendarEvent.ShowUndoSnackbar)
                        }
                        is AnswerCheckInResult.AlreadyDifferent -> {
                            notificationCanceller.cancelForCheckIn(checkInId)
                            eventsChannel.send(HistoryCalendarEvent.ShowAlreadyAnswered(result.existingAnswer))
                        }
                        is AnswerCheckInResult.AlreadySame -> {
                            notificationCanceller.cancelForCheckIn(checkInId)
                        }
                        is AnswerCheckInResult.RejectedHoliday ->
                            eventsChannel.send(HistoryCalendarEvent.ShowHolidayRejected)
                        AnswerCheckInResult.NotFound,
                        is AnswerCheckInResult.InvalidAnswer,
                        -> Unit
                    }
                } else {
                    when (changeAnswer(checkInId = checkInId, newAnswer = answer, now = now)) {
                        is ChangeAnswerResult.Changed -> {
                            notificationCanceller.cancelForCheckIn(checkInId)
                            eventsChannel.send(HistoryCalendarEvent.ShowUndoSnackbar)
                        }
                        is ChangeAnswerResult.Unchanged -> {
                            notificationCanceller.cancelForCheckIn(checkInId)
                        }
                        is ChangeAnswerResult.RejectedHoliday ->
                            eventsChannel.send(HistoryCalendarEvent.ShowHolidayRejected)
                        ChangeAnswerResult.NotFoundOrUnanswered,
                        is ChangeAnswerResult.InvalidAnswer,
                        -> Unit
                    }
                }
            }
        }

        fun onUndoLastAnswer() {
            viewModelScope.launch {
                when (undoLastAnswer(clock.instant())) {
                    is UndoResult.Undone -> Unit
                    is UndoResult.NothingToUndo -> eventsChannel.send(HistoryCalendarEvent.ShowNothingToUndo)
                }
            }
        }

        fun onMarkHoliday(date: LocalDate) {
            viewModelScope.launch {
                when (val result = markHoliday(date)) {
                    is MarkHolidayResult.Marked ->
                        eventsChannel.send(
                            HistoryCalendarEvent.ShowHolidayMarked(
                                date = result.date,
                                alreadyMarked = result.alreadyMarked,
                            ),
                        )
                    MarkHolidayResult.LockedPast ->
                        eventsChannel.send(HistoryCalendarEvent.ShowHolidayLockedPast)
                    MarkHolidayResult.LockedAnswered ->
                        eventsChannel.send(HistoryCalendarEvent.ShowHolidayLockedAnswered)
                }
            }
        }

        fun onRemoveHoliday(date: LocalDate) {
            viewModelScope.launch {
                when (val result = removeHoliday(date)) {
                    is RemoveHolidayResult.Removed ->
                        eventsChannel.send(HistoryCalendarEvent.ShowHolidayRemoved(result.date))
                    RemoveHolidayResult.LockedPast ->
                        eventsChannel.send(HistoryCalendarEvent.ShowHolidayLockedPast)
                    RemoveHolidayResult.LockedAnswered ->
                        eventsChannel.send(HistoryCalendarEvent.ShowHolidayLockedAnswered)
                }
            }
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
