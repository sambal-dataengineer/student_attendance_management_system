package com.sambal.attendancetracker.presentation.checkin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.ChangeAnswerResult
import com.sambal.attendancetracker.domain.usecase.ObserveCheckInHistory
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

data class HistoryCheckInItem(
    val id: String,
    val subjectName: String,
    val localDate: LocalDate,
    val formattedTimeRange: String,
    val weight: Int,
    val answer: Answer,
)

data class HistoryUiState(
    val isLoaded: Boolean = false,
    val items: List<HistoryCheckInItem> = emptyList(),
    val editingItem: HistoryCheckInItem? = null,
)

sealed interface HistoryEvent {
    data class ShowAnswerChanged(
        val subjectName: String,
        val newAnswer: Answer,
    ) : HistoryEvent

    data class ShowUndone(
        val subjectName: String,
        val localDate: LocalDate,
    ) : HistoryEvent

    data object ShowNothingToUndo : HistoryEvent

    data object ShowHolidayRejected : HistoryEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        private val clock: Clock,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        observeCheckInHistory: ObserveCheckInHistory,
        private val changeAnswer: ChangeAnswer,
        private val undoLastAnswer: UndoLastAnswer,
        private val notificationCanceller: CheckInNotificationCanceller,
    ) : ViewModel() {
        private val editingItemIdFlow = MutableStateFlow<String?>(null)
        private val eventsChannel = Channel<HistoryEvent>(Channel.BUFFERED)
        val events: Flow<HistoryEvent> = eventsChannel.receiveAsFlow()

        private val subjectsFlow =
            semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(emptyList())
                } else {
                    subjectRepository.observeAllSubjects(semester.id)
                }
            }

        private val subjectsMapFlow =
            combine(subjectsFlow, editingItemIdFlow) { subjects, editingId ->
                subjects.associate { it.subject.id to it.subject.name } to editingId
            }

        val uiState: StateFlow<HistoryUiState> =
            combine(observeCheckInHistory(), subjectsMapFlow) { history, (namesById, editingId) ->
                val items =
                    history.mapNotNull { checkIn ->
                        val answer = checkIn.answer ?: return@mapNotNull null
                        HistoryCheckInItem(
                            id = checkIn.id,
                            subjectName = namesById[checkIn.subjectId].orEmpty(),
                            localDate = checkIn.localDate,
                            formattedTimeRange = TimeFormatter.formatRange12Hour(checkIn.timeRange),
                            weight = checkIn.weight,
                            answer = answer,
                        )
                    }
                HistoryUiState(
                    isLoaded = true,
                    items = items,
                    editingItem = items.firstOrNull { it.id == editingId },
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = HistoryUiState(),
            )

        fun onItemTapped(item: HistoryCheckInItem) {
            editingItemIdFlow.value = item.id
        }

        fun onDismissCorrection() {
            editingItemIdFlow.value = null
        }

        fun onChangeAnswer(
            checkInId: String,
            newAnswer: Answer,
        ) {
            val subjectName =
                uiState.value.items
                    .firstOrNull { it.id == checkInId }
                    ?.subjectName
                    .orEmpty()
            editingItemIdFlow.value = null
            viewModelScope.launch {
                when (changeAnswer(checkInId = checkInId, newAnswer = newAnswer, now = clock.instant())) {
                    is ChangeAnswerResult.Changed -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                        eventsChannel.send(
                            HistoryEvent.ShowAnswerChanged(
                                subjectName = subjectName,
                                newAnswer = newAnswer,
                            ),
                        )
                    }
                    is ChangeAnswerResult.Unchanged -> {
                        notificationCanceller.cancelForCheckIn(checkInId)
                    }
                    is ChangeAnswerResult.RejectedHoliday ->
                        eventsChannel.send(HistoryEvent.ShowHolidayRejected)
                    ChangeAnswerResult.NotFoundOrUnanswered,
                    is ChangeAnswerResult.InvalidAnswer,
                    -> Unit
                }
            }
        }

        fun onUndoLastAnswer() {
            val itemsById = uiState.value.items.associateBy { it.id }
            viewModelScope.launch {
                when (val result = undoLastAnswer(clock.instant())) {
                    is UndoResult.Undone -> {
                        val item = itemsById[result.checkIn.id]
                        eventsChannel.send(
                            HistoryEvent.ShowUndone(
                                subjectName = item?.subjectName.orEmpty(),
                                localDate = result.checkIn.localDate,
                            ),
                        )
                    }
                    is UndoResult.NothingToUndo -> eventsChannel.send(HistoryEvent.ShowNothingToUndo)
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
