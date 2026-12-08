package com.sambal.attendancetracker.presentation.checkin

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.sambal.attendancetracker.domain.calendar.DayStatus
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryCalendarViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val todayDate = LocalDate.of(2026, 12, 8)
    private val nowInstant =
        todayDate
            .atTime(10, 0)
            .atZone(AppTime.ZONE_ID)
            .toInstant()

    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private val cancelledIds = mutableListOf<String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = MutableClock(nowInstant, ZoneOffset.UTC)
        settingsRepository = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        semesterRepository =
            FakeSemesterRepository(
                initial =
                    Semester(
                        id = "sem-1",
                        name = "Sem 1",
                        startedOn = LocalDate.of(2026, 11, 1),
                        endedOn = null,
                        isCurrent = true,
                        updatedAt = Instant.EPOCH,
                    ),
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
            )
        checkInRepository = FakeCheckInRepository(subjectRepository)
        checkInRepository.clockNow = nowInstant
        holidayRepository = FakeHolidayRepository(checkInRepository)
        cancelledIds.clear()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialMonthAndBoundsNavigationStopAtBothEnds() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isLoaded)
            assertEquals(YearMonth.of(2026, 12), viewModel.uiState.value.visibleMonth)
            assertTrue(viewModel.uiState.value.canGoPrevious)
            assertTrue(viewModel.uiState.value.canGoNext)

            // Navigate step by step to Jun 2027 (current + 6) and confirm it stops there.
            repeat(6) {
                viewModel.onNextMonth()
                advanceUntilIdle()
            }
            assertEquals(YearMonth.of(2027, 6), viewModel.uiState.value.visibleMonth)
            assertFalse(viewModel.uiState.value.canGoNext)

            // Another next call is a no-op.
            viewModel.onNextMonth()
            advanceUntilIdle()
            assertEquals(YearMonth.of(2027, 6), viewModel.uiState.value.visibleMonth)

            // Navigating by page index 0 moves to Nov 2026 (semester start) and stops there.
            viewModel.onSelectPage(0)
            advanceUntilIdle()
            assertEquals(YearMonth.of(2026, 11), viewModel.uiState.value.visibleMonth)
            assertFalse(viewModel.uiState.value.canGoPrevious)

            viewModel.onPreviousMonth()
            advanceUntilIdle()
            assertEquals(YearMonth.of(2026, 11), viewModel.uiState.value.visibleMonth)
            job.cancel()
        }

    @Test
    fun tappingDayOpensBottomSheetAndRestoresFromSavedStateHandle() =
        runTest(testDispatcher) {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            checkInRepository.checkInsFlow.value =
                listOf(
                    CheckIn(
                        id = "ci-1",
                        slotId = "slot-1",
                        subjectId = "s1",
                        localDate = LocalDate.of(2026, 12, 4),
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = nowInstant,
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ATTENDED,
                        attendedPeriods = 1,
                        answeredAt = nowInstant,
                        updatedAt = nowInstant,
                    ),
                )

            val handle = SavedStateHandle()
            val viewModel = createViewModel(handle)
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            viewModel.onDayTapped(LocalDate.of(2026, 12, 4))
            advanceUntilIdle()
            val selectedDay = viewModel.uiState.value.selectedDay
            assertEquals(LocalDate.of(2026, 12, 4), selectedDay?.date)
            assertEquals(DayStatus.GREEN, selectedDay?.evaluation?.status)

            // Recreated ViewModel with same SavedStateHandle restores selected month and sheet.
            val restored = createViewModel(handle)
            val restoredJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    restored.uiState.collect()
                }
            advanceUntilIdle()
            val restoredSelectedDay = restored.uiState.value.selectedDay
            assertEquals(LocalDate.of(2026, 12, 4), restoredSelectedDay?.date)

            restored.onDismissDaySheet()
            advanceUntilIdle()
            assertNull(restored.uiState.value.selectedDay)

            job.cancel()
            restoredJob.cancel()
        }

    @Test
    fun answerChangeAndUndoUpdateDayStateAndEmitEvents() =
        runTest(testDispatcher) {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            val dec4 = LocalDate.of(2026, 12, 4)
            checkInRepository.checkInsFlow.value =
                listOf(
                    CheckIn(
                        id = "ci-1",
                        slotId = "slot-1",
                        subjectId = "s1",
                        localDate = dec4,
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = dec4.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.MISSED,
                        updatedAt = nowInstant,
                    ),
                )

            val viewModel = createViewModel()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                viewModel.onDayTapped(dec4)
                advanceUntilIdle()

                val firstDay = viewModel.uiState.value.selectedDay!!
                viewModel.onAnswerClass(firstDay.classes.single(), Answer.ATTENDED)
                advanceUntilIdle()
                assertEquals(HistoryCalendarEvent.ShowUndoSnackbar, awaitItem())
                assertEquals(listOf("ci-1"), cancelledIds)
                val greenDay = viewModel.uiState.value.selectedDay!!
                assertEquals(DayStatus.GREEN, greenDay.evaluation.status)

                viewModel.onAnswerClass(greenDay.classes.single(), Answer.ABSENT)
                advanceUntilIdle()
                assertEquals(HistoryCalendarEvent.ShowUndoSnackbar, awaitItem())
                val redDay = viewModel.uiState.value.selectedDay!!
                assertEquals(DayStatus.RED, redDay.evaluation.status)

                viewModel.onUndoLastAnswer()
                advanceUntilIdle()
                val undoneDay = viewModel.uiState.value.selectedDay!!
                assertNull(undoneDay.classes.single().answer)
                assertEquals(DayStatus.GREY, undoneDay.evaluation.status)
                cancelAndIgnoreRemainingEvents()
            }
            job.cancel()
        }

    @Test
    fun holidayMarkAndRemoveEnforceLocksAndEmitEvents() =
        runTest(testDispatcher) {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            val dec4 = LocalDate.of(2026, 12, 4)
            val viewModel = createViewModel()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                viewModel.onMarkHoliday(dec4)
                advanceUntilIdle()
                assertEquals(HistoryCalendarEvent.ShowHolidayLockedPast, awaitItem())

                val tomorrow = todayDate.plusDays(1)
                viewModel.onMarkHoliday(tomorrow)
                advanceUntilIdle()
                assertEquals(
                    HistoryCalendarEvent.ShowHolidayMarked(tomorrow, alreadyMarked = false),
                    awaitItem(),
                )
                assertTrue(holidayRepository.isHoliday(tomorrow))

                viewModel.onRemoveHoliday(tomorrow)
                advanceUntilIdle()
                assertEquals(HistoryCalendarEvent.ShowHolidayRemoved(tomorrow), awaitItem())
                assertFalse(holidayRepository.isHoliday(tomorrow))

                checkInRepository.checkInsFlow.value =
                    listOf(
                        CheckIn(
                            id = "ci-today",
                            slotId = "slot-2",
                            subjectId = "s1",
                            localDate = todayDate,
                            timeRange = TimeRange(LocalTime.of(8, 0), LocalTime.of(8, 50)),
                            weight = 1,
                            dueAt = todayDate.atTime(8, 50).atZone(AppTime.ZONE_ID).toInstant(),
                            status = CheckInStatus.NOTIFIED,
                            answer = Answer.ATTENDED,
                            attendedPeriods = 1,
                            answeredAt = nowInstant,
                            updatedAt = nowInstant,
                        ),
                    )
                viewModel.onMarkHoliday(todayDate)
                advanceUntilIdle()
                assertEquals(HistoryCalendarEvent.ShowHolidayLockedAnswered, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            job.cancel()
        }

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): HistoryCalendarViewModel {
        val ensureCheckIns =
            EnsureCheckIns(
                clock = clock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )
        return HistoryCalendarViewModel(
            savedStateHandle = savedStateHandle,
            clock = clock,
            observeCalendarBounds = ObserveCalendarBounds(clock, semesterRepository),
            observeCalendarMonth =
                ObserveCalendarMonth(
                    clock = clock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    checkInRepository = checkInRepository,
                    holidayRepository = holidayRepository,
                ),
            ensureCheckIns = ensureCheckIns,
            answerCheckIn = AnswerCheckIn(clock, checkInRepository, holidayRepository),
            changeAnswer = ChangeAnswer(clock, checkInRepository, holidayRepository),
            undoLastAnswer = UndoLastAnswer(clock, checkInRepository),
            markHoliday = MarkHoliday(clock, holidayRepository, {}, {}),
            removeHoliday = RemoveHoliday(clock, holidayRepository, ensureCheckIns, checkInRepository, {}),
            notificationCanceller = { cancelledIds.add(it) },
        )
    }
}
