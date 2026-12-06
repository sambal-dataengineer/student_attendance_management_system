package com.sambal.attendancetracker.presentation.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.appWeekday
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.MarkHolidayResult
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class TodayUiState(
    val isLoaded: Boolean = false,
    val weekday: Int = AppTime.MONDAY,
    val isHolidayToday: Boolean = false,
    val isHolidayTomorrow: Boolean = false,
    val confirmRemoveHolidayDate: LocalDate? = null,
    val pendingCount: Int = 0,
    val isNotificationBannerDismissed: Boolean = false,
    val classes: List<TodayClassItem> = emptyList(),
)

sealed interface TodayEvent {
    data object ShowUndoSnackbar : TodayEvent

    data class ShowAlreadyAnswered(
        val existingAnswer: Answer,
    ) : TodayEvent

    data object ShowHolidayRejected : TodayEvent

    data object ShowNothingToUndo : TodayEvent

    data class ShowHolidayMarked(
        val date: LocalDate,
        val alreadyMarked: Boolean,
    ) : TodayEvent

    data object ShowHolidayOutOfRange : TodayEvent

    data object ShowHolidayRemoved : TodayEvent
}

private data class SemesterDataSnapshot(
    val subjects: List<SubjectWithBalance> = emptyList(),
    val countsBySubject: Map<String, AttendanceCount> = emptyMap(),
)

private data class DateInputsSnapshot(
    val date: LocalDate,
    val now: Instant,
    val slots: List<ClassSlot>,
    val checkIns: List<CheckIn>,
    val pendingCount: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val clock: Clock,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        slotRepository: SlotRepository,
        checkInRepository: CheckInRepository,
        holidayRepository: HolidayRepository,
        settingsRepository: SettingsRepository,
        private val ensureCheckIns: EnsureCheckIns,
        private val answerCheckIn: AnswerCheckIn,
        private val undoLastAnswer: UndoLastAnswer,
        private val markHoliday: MarkHoliday,
        private val removeHoliday: RemoveHoliday,
        observePendingCheckIns: ObservePendingCheckIns,
        private val notificationCanceller: CheckInNotificationCanceller,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        private val nowFlow = MutableStateFlow(clock.instant())
        private val notificationBannerDismissedFlow = MutableStateFlow(false)
        private val confirmRemoveHolidayDateFlow = MutableStateFlow<LocalDate?>(null)
        private val eventsChannel = Channel<TodayEvent>(Channel.BUFFERED)
        val events: Flow<TodayEvent> = eventsChannel.receiveAsFlow()

        private val semesterSnapshotFlow: Flow<SemesterDataSnapshot> =
            semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(SemesterDataSnapshot())
                } else {
                    combine(
                        subjectRepository.observeAllSubjects(semester.id),
                        checkInRepository.observeSubjectCounts(semester.id),
                    ) { subjects, counts ->
                        SemesterDataSnapshot(subjects = subjects, countsBySubject = counts)
                    }
                }
            }

        private val dateInputsFlow: Flow<DateInputsSnapshot> =
            nowFlow.flatMapLatest { now ->
                val date = now.atZone(AppTime.ZONE_ID).toLocalDate()
                val weekday = date.appWeekday()
                combine(
                    slotRepository.observeSlotsForWeekday(weekday),
                    checkInRepository.observeForDate(date),
                    observePendingCheckIns(now),
                ) { slots, checkIns, pending ->
                    DateInputsSnapshot(
                        date = date,
                        now = now,
                        slots = slots,
                        checkIns = checkIns,
                        pendingCount = pending.size,
                    )
                }
            }

        private val holidayDatesFlow: Flow<Set<LocalDate>> =
            holidayRepository.observeAll().map { holidays ->
                holidays.map { it.holidayDate }.toSet()
            }

        private val holidayUiFlow: Flow<Pair<Set<LocalDate>, LocalDate?>> =
            combine(holidayDatesFlow, confirmRemoveHolidayDateFlow) { holidayDates, confirmDate ->
                holidayDates to confirmDate
            }

        val uiState: StateFlow<TodayUiState> =
            combine(
                dateInputsFlow,
                semesterSnapshotFlow,
                settingsRepository.observeSettings(),
                holidayUiFlow,
                notificationBannerDismissedFlow,
            ) { dateInputs, semesterSnapshot, settings: AppSettings, (holidayDates, confirmDate), bannerDismissed ->
                val isHolidayToday = dateInputs.date in holidayDates
                val isHolidayTomorrow = dateInputs.date.plusDays(1) in holidayDates
                val items =
                    buildTodayClassItems(
                        todayDate = dateInputs.date,
                        now = dateInputs.now,
                        slots = dateInputs.slots,
                        checkIns = dateInputs.checkIns,
                        allSubjects = semesterSnapshot.subjects,
                        countsBySubject = semesterSnapshot.countsBySubject,
                        settings = settings,
                        isHolidayToday = isHolidayToday,
                    )
                TodayUiState(
                    isLoaded = true,
                    weekday = dateInputs.date.appWeekday(),
                    isHolidayToday = isHolidayToday,
                    isHolidayTomorrow = isHolidayTomorrow,
                    confirmRemoveHolidayDate = confirmDate,
                    pendingCount = dateInputs.pendingCount,
                    isNotificationBannerDismissed = bannerDismissed,
                    classes = items,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue =
                    TodayUiState(
                        weekday =
                            nowFlow.value
                                .atZone(AppTime.ZONE_ID)
                                .toLocalDate()
                                .appWeekday(),
                    ),
            )

        init {
            refreshToday()
        }

        fun refreshToday() {
            val now = clock.instant()
            nowFlow.value = now
            viewModelScope.launch {
                ensureCheckIns(now)
            }
        }

        fun onDismissNotificationBanner() {
            notificationBannerDismissedFlow.value = true
        }

        fun onNotificationPermissionGranted() {
            viewModelScope.launch {
                alarmScheduler.rescheduleNextAlarm()
            }
        }

        fun onMarkHoliday(daysAhead: Long = TODAY_OFFSET_DAYS) {
            val date = clock.currentAppDate().plusDays(daysAhead)
            viewModelScope.launch {
                when (val result = markHoliday(date)) {
                    is MarkHolidayResult.Marked ->
                        eventsChannel.send(
                            TodayEvent.ShowHolidayMarked(
                                date = result.date,
                                alreadyMarked = result.alreadyMarked,
                            ),
                        )
                    is MarkHolidayResult.OutOfRange ->
                        eventsChannel.send(TodayEvent.ShowHolidayOutOfRange)
                }
            }
        }

        fun onRequestRemoveHoliday(daysAhead: Long = TODAY_OFFSET_DAYS) {
            confirmRemoveHolidayDateFlow.value = clock.currentAppDate().plusDays(daysAhead)
        }

        fun onDismissRemoveHolidayDialog() {
            confirmRemoveHolidayDateFlow.value = null
        }

        fun onConfirmRemoveHoliday() {
            val date = confirmRemoveHolidayDateFlow.value ?: return
            confirmRemoveHolidayDateFlow.value = null
            viewModelScope.launch {
                removeHoliday(date)
                eventsChannel.send(TodayEvent.ShowHolidayRemoved)
            }
        }

        fun onUndoMarkHoliday(date: LocalDate) {
            viewModelScope.launch {
                removeHoliday(date)
                eventsChannel.send(TodayEvent.ShowHolidayRemoved)
            }
        }

        fun onAnswerCheckIn(
            checkInId: String,
            answer: Answer,
        ) {
            viewModelScope.launch {
                when (val result = answerCheckIn(checkInId = checkInId, answer = answer, now = clock.instant())) {
                    is AnswerCheckInResult.Recorded -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                        eventsChannel.send(TodayEvent.ShowUndoSnackbar)
                    }
                    is AnswerCheckInResult.AlreadyDifferent -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                        eventsChannel.send(TodayEvent.ShowAlreadyAnswered(result.existingAnswer))
                    }
                    is AnswerCheckInResult.AlreadySame -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                    }
                    is AnswerCheckInResult.RejectedHoliday ->
                        eventsChannel.send(TodayEvent.ShowHolidayRejected)
                    AnswerCheckInResult.NotFound,
                    is AnswerCheckInResult.InvalidAnswer,
                    -> Unit
                }
            }
        }

        fun onUndoLastAnswer() {
            viewModelScope.launch {
                when (undoLastAnswer(clock.instant())) {
                    is UndoResult.Undone -> Unit
                    is UndoResult.NothingToUndo -> eventsChannel.send(TodayEvent.ShowNothingToUndo)
                }
            }
        }

        companion object {
            const val TODAY_OFFSET_DAYS = 0L
            const val TOMORROW_OFFSET_DAYS = 1L
            private const val STOP_TIMEOUT_MS = 5_000L
        }
    }
