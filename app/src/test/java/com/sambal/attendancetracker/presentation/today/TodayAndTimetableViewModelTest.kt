package com.sambal.attendancetracker.presentation.today

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.presentation.timetable.TimetableViewModel
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSlot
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

@OptIn(ExperimentalCoroutinesApi::class)
class TodayAndTimetableViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var mutableClock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var checkInRepository: FakeCheckInRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // 2026-12-07T18:45:00Z is Monday UTC, Tuesday 00:15 IST (weekday = 1).
        mutableClock = MutableClock(Instant.parse("2026-12-07T18:45:00Z"))
        settingsRepository = FakeSettingsRepository(AppSettings(targetPercent = 75, setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
        holidayRepository = FakeHolidayRepository(checkInRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun todayViewModel_usesIstWeekday_ordersByStartTime_andRefreshesOnDateChange() =
        runTest(testDispatcher) {
            subjectRepository.flow.value =
                listOf(testSubject("s1", "Maths"), testSubject("s2", "Physics Lab"), testSubject("s3", "Chemistry"))
            // Insert afternoon slot before morning slot to assert start-time ordering.
            slotRepository.flow.value =
                listOf(
                    testSlot("tue-lab", "s2", weekday = 1, LocalTime.of(14, 0), LocalTime.of(15, 40), weight = 2),
                    testSlot("tue-math", "s1", weekday = 1, LocalTime.of(9, 0), LocalTime.of(9, 50), weight = 1),
                    testSlot("wed-chem", "s3", weekday = 2, LocalTime.of(10, 0), LocalTime.of(10, 50), weight = 1),
                )

            val viewModel = createTodayViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isLoaded)
            assertEquals(1, state.weekday)
            assertEquals(listOf("Maths", "Physics Lab"), state.classes.map { it.subjectName })
            assertEquals("9:00 AM \u2013 9:50 AM", state.classes[0].formattedTimeRange)
            assertEquals(1, state.classes[0].weight)
            assertEquals(TodayClassStatus.UPCOMING, state.classes[0].statusKind)
            assertEquals("2:00 PM \u2013 3:40 PM", state.classes[1].formattedTimeRange)
            assertEquals(2, state.classes[1].weight)

            // Advance clock to Wednesday IST (weekday = 2).
            mutableClock.currentInstant = Instant.parse("2026-12-08T19:00:00Z")
            viewModel.refreshToday()
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.weekday)
            val wedNames =
                viewModel.uiState.value.classes
                    .map { it.subjectName }
            assertEquals(listOf("Chemistry"), wedNames)
            collectJob.cancel()
        }

    @Test
    fun todayViewModel_materializesEndedClasses_updatesConfirmationAndPendingBadge_andUndoRestoresAwaiting() =
        runTest(testDispatcher) {
            seedTuesdayEndedAndUpcomingSlots()
            val viewModel = createTodayViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()

                val before = viewModel.uiState.value
                assertEquals(1, before.pendingCount)
                val mathsBefore = before.classes.first { it.subjectId == "s1" }
                val physicsBefore = before.classes.first { it.subjectId == "s2" }
                assertEquals(TodayClassStatus.AWAITING_ANSWER, mathsBefore.statusKind)
                assertTrue(mathsBefore.isLate)
                assertEquals(TodayClassStatus.UPCOMING, physicsBefore.statusKind)
                assertNull(physicsBefore.checkInId)

                viewModel.onAnswerCheckIn(mathsBefore.checkInId!!, Answer.ATTENDED)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowUndoSnackbar, awaitItem())

                val mathsAfter =
                    viewModel.uiState.value.classes
                        .first { it.subjectId == "s1" }
                assertEquals(0, viewModel.uiState.value.pendingCount)
                assertEquals(TodayClassStatus.ANSWERED, mathsAfter.statusKind)
                assertEquals(AttendanceCount(4, 5), mathsAfter.subjectCount)
                assertEquals(80.0, mathsAfter.subjectPercent!!, 0.001)
                assertEquals(TargetStatus.OnTrack(0), mathsAfter.subjectTargetStatus)

                viewModel.onUndoLastAnswer()
                advanceUntilIdle()

                val mathsUndone =
                    viewModel.uiState.value.classes
                        .first { it.subjectId == "s1" }
                assertEquals(1, viewModel.uiState.value.pendingCount)
                assertEquals(TodayClassStatus.AWAITING_ANSWER, mathsUndone.statusKind)
                assertNull(mathsUndone.answer)
                assertEquals(AttendanceCount(3, 4), mathsUndone.subjectCount)
                cancelAndIgnoreRemainingEvents()
            }
            collectJob.cancel()
        }

    private fun seedTuesdayEndedAndUpcomingSlots() {
        val tuesday = LocalDate.of(2026, 12, 8)
        val createdEarlier = tuesday.atTime(7, 0).atZone(AppTime.ZONE_ID).toInstant()
        mutableClock.currentInstant = tuesday.atTime(10, 15).atZone(AppTime.ZONE_ID).toInstant()
        checkInRepository.clockNow = mutableClock.currentInstant

        subjectRepository.flow.value =
            listOf(
                testSubject("s1", "Maths", openingAttended = 3, openingTotal = 4),
                testSubject("s2", "Physics"),
            )
        slotRepository.flow.value =
            listOf(
                testSlot(
                    id = "tue-1",
                    subjectId = "s1",
                    weekday = 1,
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 50),
                    weight = 1,
                    createdAt = createdEarlier,
                ),
                testSlot(
                    id = "tue-2",
                    subjectId = "s2",
                    weekday = 1,
                    start = LocalTime.of(11, 0),
                    end = LocalTime.of(11, 50),
                    weight = 1,
                    createdAt = createdEarlier,
                ),
            )
    }

    @Test
    fun todayViewModel_cancelledAndHolidayConfirmation_keepCountAndEmitRejection() =
        runTest(testDispatcher) {
            val tuesday = LocalDate.of(2026, 12, 8)
            val createdEarlier =
                tuesday
                    .atTime(7, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            mutableClock.currentInstant =
                tuesday
                    .atTime(10, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()

            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "tue-1",
                        subjectId = "s1",
                        weekday = 1,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = createdEarlier,
                    ),
                )

            val viewModel = createTodayViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                val item =
                    viewModel.uiState.value.classes
                        .single()
                assertFalse(item.isLate) // exactly 10 minutes after 9:50 is not late

                viewModel.onAnswerCheckIn(item.checkInId!!, Answer.CANCELLED)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowUndoSnackbar, awaitItem())

                val answered =
                    viewModel.uiState.value.classes
                        .single()
                assertEquals(TodayClassStatus.ANSWERED, answered.statusKind)
                assertEquals(Answer.CANCELLED, answered.answer)
                assertEquals(AttendanceCount.ZERO, answered.subjectCount)
                assertNull(answered.subjectPercent)
                assertEquals(TargetStatus.NoData, answered.subjectTargetStatus)

                // If holiday is later added, another attempt rejects cleanly.
                holidayRepository.addHoliday(tuesday)
                viewModel.onUndoLastAnswer()
                advanceUntilIdle()
                viewModel.onAnswerCheckIn(checkInId = requireNotNull(item.checkInId), answer = Answer.ATTENDED)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayRejected, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            collectJob.cancel()
        }

    @Test
    fun timetableViewModel_opensOnIstWeekday_togglesFullWeek_andSoftDeletes() =
        runTest(testDispatcher) {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"), testSubject("s2", "Physics"))
            slotRepository.flow.value =
                listOf(
                    testSlot("tue-1", "s1", weekday = 1, LocalTime.of(11, 0), LocalTime.of(11, 50), weight = 1),
                    testSlot("tue-2", "s2", weekday = 1, LocalTime.of(9, 0), LocalTime.of(10, 40), weight = 2),
                )

            val viewModel =
                TimetableViewModel(
                    savedStateHandle = SavedStateHandle(),
                    clock = mutableClock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    alarmScheduler = AlarmScheduler {},
                )
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.selectedWeekday)
            val tuesdayBefore =
                viewModel.uiState.value.slotsByWeekday[1]
                    ?.map { it.subjectName }
            assertEquals(listOf("Physics", "Maths"), tuesdayBefore)

            viewModel.onToggleFullWeek(true)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.isFullWeek)

            val toDelete =
                viewModel.uiState.value.slotsByWeekday[1]!!
                    .first()
            viewModel.onSlotTapped(toDelete)
            viewModel.onRequestDelete(toDelete)
            viewModel.onConfirmDelete()
            advanceUntilIdle()

            assertEquals(listOf("tue-2"), slotRepository.archivedIds)
            val tuesdayAfter =
                viewModel.uiState.value.slotsByWeekday[1]
                    ?.map { it.subjectName }
            assertEquals(listOf("Maths"), tuesdayAfter)
            collectJob.cancel()
        }

    @Test
    fun timetableViewModel_selectedWeekday_ignoresOutOfBounds_andSurvivesRecreation() =
        runTest(testDispatcher) {
            val savedStateHandle = SavedStateHandle()
            val firstVm =
                TimetableViewModel(
                    savedStateHandle = savedStateHandle,
                    clock = mutableClock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    alarmScheduler = AlarmScheduler {},
                )
            val firstJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { firstVm.uiState.collect() }
            advanceUntilIdle()

            // Initial weekday matches IST clock (Tuesday = 1).
            assertEquals(1, firstVm.uiState.value.selectedWeekday)

            // Out-of-bounds weekdays are ignored (no wrap-around).
            firstVm.onSelectWeekday(-1)
            firstVm.onSelectWeekday(7)
            advanceUntilIdle()
            assertEquals(1, firstVm.uiState.value.selectedWeekday)

            // Selecting Friday (4) persists across ViewModel recreation.
            firstVm.onSelectWeekday(4)
            advanceUntilIdle()
            assertEquals(4, firstVm.uiState.value.selectedWeekday)
            firstJob.cancel()

            val recreatedVm =
                TimetableViewModel(
                    savedStateHandle = savedStateHandle,
                    clock = mutableClock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    alarmScheduler = AlarmScheduler {},
                )
            val secondJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { recreatedVm.uiState.collect() }
            advanceUntilIdle()
            assertEquals(4, recreatedVm.uiState.value.selectedWeekday)
            secondJob.cancel()
        }

    private val cancelledCheckInIds = mutableListOf<String>()
    private var alarmRescheduleCount = 0

    private fun createTodayViewModel(): TodayViewModel {
        val ensureCheckIns =
            EnsureCheckIns(
                clock = mutableClock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )
        return TodayViewModel(
            clock = mutableClock,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            checkInRepository = checkInRepository,
            holidayRepository = holidayRepository,
            settingsRepository = settingsRepository,
            ensureCheckIns = ensureCheckIns,
            answerCheckIn =
                AnswerCheckIn(
                    clock = mutableClock,
                    checkInRepository = checkInRepository,
                    holidayRepository = holidayRepository,
                ),
            undoLastAnswer =
                UndoLastAnswer(
                    clock = mutableClock,
                    checkInRepository = checkInRepository,
                ),
            markHoliday =
                MarkHoliday(
                    clock = mutableClock,
                    holidayRepository = holidayRepository,
                    notificationCanceller = CheckInNotificationCanceller { cancelledCheckInIds.add(it) },
                    alarmScheduler = AlarmScheduler { alarmRescheduleCount += 1 },
                ),
            removeHoliday =
                RemoveHoliday(
                    clock = mutableClock,
                    holidayRepository = holidayRepository,
                    ensureCheckIns = ensureCheckIns,
                    checkInRepository = checkInRepository,
                    alarmScheduler = AlarmScheduler { alarmRescheduleCount += 1 },
                ),
            observePendingCheckIns =
                ObservePendingCheckIns(
                    checkInRepository = checkInRepository,
                ),
            notificationCanceller = CheckInNotificationCanceller { cancelledCheckInIds.add(it) },
            alarmScheduler = AlarmScheduler { alarmRescheduleCount += 1 },
        )
    }

    @Test
    fun todayViewModel_markTodayAsHoliday_updatesHolidayBannerAndClassStatus() =
        runTest(testDispatcher) {
            seedTuesdayEndedAndUpcomingSlots()
            val viewModel = createTodayViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                assertFalse(viewModel.uiState.value.isHolidayToday)

                viewModel.onMarkTodayAsHolidayCompat()
                advanceUntilIdle()

                assertEquals(
                    TodayEvent.ShowHolidayMarked(
                        date = LocalDate.of(2026, 12, 8),
                        alreadyMarked = false,
                    ),
                    awaitItem(),
                )
                assertTrue(viewModel.uiState.value.isHolidayToday)
                assertEquals(0, viewModel.uiState.value.pendingCount)
                assertTrue(
                    viewModel.uiState.value.classes
                        .all { it.statusKind == TodayClassStatus.HOLIDAY },
                )
                assertTrue(alarmRescheduleCount >= 1)
                cancelAndIgnoreRemainingEvents()
            }
            collectJob.cancel()
        }

    @Test
    fun todayViewModel_holidayFlagsSwitchForTodayAndTomorrow_andRemoveFromBannerAndMenuWork() =
        runTest(testDispatcher) {
            seedTuesdayEndedAndUpcomingSlots()
            val today = LocalDate.of(2026, 12, 8)
            val tomorrow = today.plusDays(1)
            val viewModel = createTodayViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                assertFalse(viewModel.uiState.value.isHolidayToday)
                assertFalse(viewModel.uiState.value.isHolidayTomorrow)
                assertNull(viewModel.uiState.value.confirmRemoveHolidayDate)

                viewModel.onMarkHoliday(TodayViewModel.TODAY_OFFSET_DAYS)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayMarked(today, alreadyMarked = false), awaitItem())
                assertTrue(viewModel.uiState.value.isHolidayToday)
                assertFalse(viewModel.uiState.value.isHolidayTomorrow)

                viewModel.onMarkHoliday(TodayViewModel.TOMORROW_OFFSET_DAYS)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayMarked(tomorrow, alreadyMarked = false), awaitItem())
                assertTrue(viewModel.uiState.value.isHolidayToday)
                assertTrue(viewModel.uiState.value.isHolidayTomorrow)

                // Requesting removal opens confirmation dialog; dismissing keeps holiday intact.
                viewModel.onRequestRemoveHoliday(TodayViewModel.TODAY_OFFSET_DAYS)
                advanceUntilIdle()
                assertEquals(today, viewModel.uiState.value.confirmRemoveHolidayDate)
                viewModel.onDismissRemoveHolidayDialog()
                advanceUntilIdle()
                assertNull(viewModel.uiState.value.confirmRemoveHolidayDate)
                assertTrue(viewModel.uiState.value.isHolidayToday)

                // Confirming removal from banner calls RemoveHoliday(today) and reopens ended class silently.
                viewModel.onRequestRemoveHoliday(TodayViewModel.TODAY_OFFSET_DAYS)
                advanceUntilIdle()
                viewModel.onConfirmRemoveHoliday()
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayRemoved, awaitItem())
                assertNull(viewModel.uiState.value.confirmRemoveHolidayDate)
                assertFalse(viewModel.uiState.value.isHolidayToday)
                assertTrue(viewModel.uiState.value.isHolidayTomorrow)
                assertFalse(holidayRepository.isHoliday(today))
                assertEquals(1, viewModel.uiState.value.pendingCount)
                val mathsAfter =
                    viewModel.uiState.value.classes
                        .first { it.subjectId == "s1" }
                assertEquals(TodayClassStatus.AWAITING_ANSWER, mathsAfter.statusKind)
                assertTrue(checkInRepository.getById(mathsAfter.checkInId!!)!!.notificationSuppressed)

                // Removing tomorrow's holiday via menu confirmation calls RemoveHoliday(tomorrow).
                viewModel.onRequestRemoveHoliday(TodayViewModel.TOMORROW_OFFSET_DAYS)
                advanceUntilIdle()
                assertEquals(tomorrow, viewModel.uiState.value.confirmRemoveHolidayDate)
                viewModel.onConfirmRemoveHoliday()
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayRemoved, awaitItem())
                assertFalse(viewModel.uiState.value.isHolidayTomorrow)
                assertFalse(holidayRepository.isHoliday(tomorrow))

                cancelAndIgnoreRemainingEvents()
            }
            collectJob.cancel()
        }

    @Test
    fun todayViewModel_undoAfterMarkHoliday_callsRemoveHolidayForMarkedDateAndRestoresState() =
        runTest(testDispatcher) {
            seedTuesdayEndedAndUpcomingSlots()
            val today = LocalDate.of(2026, 12, 8)
            val tomorrow = today.plusDays(1)
            val viewModel = createTodayViewModel()
            val collectJob =
                backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()

                viewModel.onMarkHoliday(TodayViewModel.TODAY_OFFSET_DAYS)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayMarked(today, alreadyMarked = false), awaitItem())
                assertTrue(viewModel.uiState.value.isHolidayToday)
                assertEquals(0, viewModel.uiState.value.pendingCount)

                viewModel.onUndoMarkHoliday(today)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayRemoved, awaitItem())
                assertFalse(viewModel.uiState.value.isHolidayToday)
                assertFalse(holidayRepository.isHoliday(today))
                assertEquals(1, viewModel.uiState.value.pendingCount)

                viewModel.onMarkHoliday(TodayViewModel.TOMORROW_OFFSET_DAYS)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayMarked(tomorrow, alreadyMarked = false), awaitItem())
                assertTrue(viewModel.uiState.value.isHolidayTomorrow)

                viewModel.onUndoMarkHoliday(tomorrow)
                advanceUntilIdle()
                assertEquals(TodayEvent.ShowHolidayRemoved, awaitItem())
                assertFalse(viewModel.uiState.value.isHolidayTomorrow)
                assertFalse(holidayRepository.isHoliday(tomorrow))

                cancelAndIgnoreRemainingEvents()
            }
            collectJob.cancel()
        }

    private fun TodayViewModel.onMarkTodayAsHolidayCompat() = onMarkHoliday(TodayViewModel.TODAY_OFFSET_DAYS)
}
