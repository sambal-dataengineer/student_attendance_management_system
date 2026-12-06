package com.sambal.attendancetracker.presentation.checkin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class PendingCheckInItem(
    val id: String,
    val subjectName: String,
    val localDate: LocalDate,
    val formattedTimeRange: String,
    val formattedEndTime: String,
    val weight: Int,
    val isLate: Boolean,
)

data class PendingUiState(
    val isLoaded: Boolean = false,
    val items: List<PendingCheckInItem> = emptyList(),
)

sealed interface PendingEvent {
    data object ShowUndoSnackbar : PendingEvent

    data class ShowAlreadyAnswered(
        val existingAnswer: Answer,
    ) : PendingEvent

    data object ShowHolidayRejected : PendingEvent

    data object ShowNothingToUndo : PendingEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PendingViewModel
    @Inject
    constructor(
        private val clock: Clock,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        observePendingCheckIns: ObservePendingCheckIns,
        private val answerCheckIn: AnswerCheckIn,
        private val undoLastAnswer: UndoLastAnswer,
        private val notificationCanceller: CheckInNotificationCanceller,
    ) : ViewModel() {
        private val nowFlow = MutableStateFlow(clock.instant())
        private val eventsChannel = Channel<PendingEvent>(Channel.BUFFERED)
        val events: Flow<PendingEvent> = eventsChannel.receiveAsFlow()

        private val subjectsFlow =
            semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(emptyList())
                } else {
                    subjectRepository.observeAllSubjects(semester.id)
                }
            }

        private val pendingFlow =
            nowFlow.flatMapLatest { now ->
                observePendingCheckIns(now)
            }

        val uiState: StateFlow<PendingUiState> =
            combine(pendingFlow, subjectsFlow) { checkIns, subjects ->
                val namesById = subjects.associate { it.subject.id to it.subject.name }
                PendingUiState(
                    isLoaded = true,
                    items =
                        checkIns.map { checkIn ->
                            PendingCheckInItem(
                                id = checkIn.id,
                                subjectName = namesById[checkIn.subjectId].orEmpty(),
                                localDate = checkIn.localDate,
                                formattedTimeRange = TimeFormatter.formatRange12Hour(checkIn.timeRange),
                                formattedEndTime = TimeFormatter.formatTime12Hour(checkIn.timeRange.end),
                                weight = checkIn.weight,
                                isLate = checkIn.isLate,
                            )
                        },
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = PendingUiState(),
            )

        fun refresh() {
            nowFlow.value = clock.instant()
        }

        fun onAnswerCheckIn(
            checkInId: String,
            answer: Answer,
        ) {
            viewModelScope.launch {
                when (val result = answerCheckIn(checkInId = checkInId, answer = answer, now = clock.instant())) {
                    is AnswerCheckInResult.Recorded -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                        eventsChannel.send(PendingEvent.ShowUndoSnackbar)
                    }
                    is AnswerCheckInResult.AlreadyDifferent -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                        eventsChannel.send(PendingEvent.ShowAlreadyAnswered(result.existingAnswer))
                    }
                    is AnswerCheckInResult.AlreadySame -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                    }
                    is AnswerCheckInResult.RejectedHoliday ->
                        eventsChannel.send(PendingEvent.ShowHolidayRejected)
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
                    is UndoResult.NothingToUndo -> eventsChannel.send(PendingEvent.ShowNothingToUndo)
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
