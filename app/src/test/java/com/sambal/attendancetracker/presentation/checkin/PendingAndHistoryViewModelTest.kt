package com.sambal.attendancetracker.presentation.checkin

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.ObserveCheckInHistory
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class PendingAndHistoryViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val nowInstant = Instant.parse("2026-12-08T06:00:00Z")

    private lateinit var clock: MutableClock
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var checkInRepository: FakeCheckInRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = MutableClock(nowInstant)
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        holidayRepository = FakeHolidayRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun pendingViewModel_ordersNewestFirst_excludesOverSevenDays_andAnswers() =
        runTest(testDispatcher) {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            checkInRepository.checkInsFlow.value =
                listOf(
                    checkIn("ci-older", "s1", LocalDate.of(2026, 12, 6), dueAt = nowInstant.minusSeconds(86_400)),
                    checkIn("ci-newest", "s1", LocalDate.of(2026, 12, 7), dueAt = nowInstant.minusSeconds(3_600)),
                    checkIn(
                        id = "ci-expired",
                        subjectId = "s1",
                        localDate = LocalDate.of(2026, 11, 29),
                        dueAt = nowInstant.minusSeconds(8L * 86_400L),
                    ),
                )

            val cancelledIds = mutableListOf<String>()
            val viewModel =
                PendingViewModel(
                    clock = clock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    observePendingCheckIns = ObservePendingCheckIns(checkInRepository),
                    answerCheckIn = AnswerCheckIn(clock, checkInRepository, holidayRepository),
                    undoLastAnswer = UndoLastAnswer(clock, checkInRepository),
                    notificationCanceller = CheckInNotificationCanceller { cancelledIds.add(it) },
                )
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            assertEquals(
                listOf("ci-newest", "ci-older"),
                viewModel.uiState.value.items
                    .map { it.id },
            )

            viewModel.onAnswerCheckIn("ci-newest", Answer.ATTENDED)
            advanceUntilIdle()
            assertEquals(listOf("ci-newest"), cancelledIds)
            assertEquals(
                listOf("ci-older"),
                viewModel.uiState.value.items
                    .map { it.id },
            )
            job.cancel()
        }

    @Test
    fun historyViewModel_ordersNewestFirst_changesAnswerWithEvent_andUndoesUntilEmpty() =
        runTest(testDispatcher) {
            seedHistoryItems()
            val viewModel = createHistoryViewModel()
            val events = mutableListOf<HistoryEvent>()
            val stateJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            val eventJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    viewModel.events.collect { events.add(it) }
                }
            advanceUntilIdle()

            assertEquals(
                listOf("ci-2", "ci-1"),
                viewModel.uiState.value.items
                    .map { it.id },
            )

            val target =
                viewModel.uiState.value.items
                    .first { it.id == "ci-1" }
            viewModel.onItemTapped(target)
            advanceUntilIdle()
            assertEquals(
                "ci-1",
                viewModel.uiState.value.editingItem
                    ?.id,
            )

            viewModel.onChangeAnswer("ci-1", Answer.BUNKED)
            advanceUntilIdle()
            assertEquals(Answer.BUNKED, checkInRepository.getById("ci-1")?.answer)
            assertEquals(EventType.CHANGED, checkInRepository.getForCheckIn("ci-1").first().eventType)

            repeat(3) { viewModel.onUndoLastAnswer() }
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.items
                    .isEmpty(),
            )
            assertTrue(events.any { it is HistoryEvent.ShowNothingToUndo })
            stateJob.cancel()
            eventJob.cancel()
        }

    @Test
    fun historyViewModel_showsSubjectNameForArchivedSemesterCheckIns() =
        runTest(testDispatcher) {
            subjectRepository.flow.value =
                listOf(
                    SubjectWithBalance(
                        subject =
                            Subject(
                                id = "s-sem0",
                                semesterId = "sem-0",
                                name = "Algorithms",
                                nameKey = "algorithms",
                                updatedAt = Instant.EPOCH,
                            ),
                        openingBalance = null,
                    ),
                )
            checkInRepository.checkInsFlow.value =
                listOf(
                    checkIn(
                        id = "ci-sem0",
                        subjectId = "s-sem0",
                        localDate = LocalDate.of(2026, 4, 1),
                        dueAt = nowInstant.minusSeconds(86_400),
                        answer = Answer.ATTENDED,
                        answeredAt = nowInstant.minusSeconds(3_600),
                    ),
                )

            val viewModel = createHistoryViewModel()
            val stateJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            assertEquals(
                "Algorithms",
                viewModel.uiState.value.items
                    .single()
                    .subjectName,
            )
            stateJob.cancel()
        }

    private fun seedHistoryItems() {
        subjectRepository.flow.value = listOf(testSubject("s1", "Maths"), testSubject("s2", "Physics"))
        checkInRepository.checkInsFlow.value =
            listOf(
                checkIn(
                    id = "ci-1",
                    subjectId = "s1",
                    localDate = LocalDate.of(2026, 12, 6),
                    dueAt = nowInstant.minusSeconds(86_400),
                    answer = Answer.ATTENDED,
                    answeredAt = nowInstant.minusSeconds(3_600),
                ),
                checkIn(
                    id = "ci-2",
                    subjectId = "s2",
                    localDate = LocalDate.of(2026, 12, 7),
                    dueAt = nowInstant.minusSeconds(7_200),
                    answer = Answer.ABSENT,
                    answeredAt = nowInstant.minusSeconds(1_800),
                ),
            )
    }

    private fun createHistoryViewModel(): HistoryViewModel =
        HistoryViewModel(
            clock = clock,
            subjectRepository = subjectRepository,
            observeCheckInHistory = ObserveCheckInHistory(checkInRepository),
            changeAnswer = ChangeAnswer(clock, checkInRepository, holidayRepository),
            undoLastAnswer = UndoLastAnswer(clock, checkInRepository),
            notificationCanceller = CheckInNotificationCanceller {},
        )

    private fun checkIn(
        id: String,
        subjectId: String,
        localDate: LocalDate,
        dueAt: Instant,
        answer: Answer? = null,
        answeredAt: Instant? = null,
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = subjectId,
            slotId = "slot-$id",
            localDate = localDate,
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 1,
            dueAt = dueAt,
            status = CheckInStatus.NOTIFIED,
            answer = answer,
            attendedPeriods = if (answer == Answer.ATTENDED) 1 else 0,
            answeredAt = answeredAt,
            updatedAt = answeredAt ?: dueAt,
        )
}
