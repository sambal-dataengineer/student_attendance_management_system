package com.sambal.attendancetracker.presentation.checkin

import androidx.lifecycle.SavedStateHandle
import com.sambal.attendancetracker.domain.calendar.DayStatus
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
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
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = MutableClock(nowInstant, ZoneOffset.UTC)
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
        holidayRepository = FakeHolidayRepository(checkInRepository)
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

            // Next month moves to Jan 2027 (current + 1) and stops there.
            viewModel.onNextMonth()
            advanceUntilIdle()
            assertEquals(YearMonth.of(2027, 1), viewModel.uiState.value.visibleMonth)
            assertFalse(viewModel.uiState.value.canGoNext)

            // Another next call is a no-op.
            viewModel.onNextMonth()
            advanceUntilIdle()
            assertEquals(YearMonth.of(2027, 1), viewModel.uiState.value.visibleMonth)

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

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()): HistoryCalendarViewModel =
        HistoryCalendarViewModel(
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
        )
}
