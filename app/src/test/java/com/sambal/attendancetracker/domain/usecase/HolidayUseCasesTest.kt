package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSlot
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class HolidayUseCasesTest {
    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private val cancelledIds = mutableListOf<String>()
    private var rescheduleCount = 0

    @Before
    fun setUp() {
        // 2026-12-08 (Tuesday) 11:30 AM IST.
        clock =
            MutableClock(
                LocalDate
                    .of(2026, 12, 8)
                    .atTime(11, 30)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant(),
            )
        settingsRepository = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
        holidayRepository = FakeHolidayRepository(checkInRepository)
        cancelledIds.clear()
        rescheduleCount = 0
    }

    @Test
    fun markAndRemoveHoliday_enforcePastTodayAnsweredAndAllowArbitraryFuture() =
        runTest {
            val markUseCase = createMarkHoliday()
            val removeUseCase = createRemoveHoliday()
            val today = LocalDate.of(2026, 12, 8)

            assertTrue(markUseCase(today.minusDays(1)) is MarkHolidayResult.LockedPast)
            assertTrue(removeUseCase(today.minusDays(1)) is RemoveHolidayResult.LockedPast)

            val todayMarked = markUseCase(today) as MarkHolidayResult.Marked
            assertFalse(todayMarked.alreadyMarked)

            val duplicate = markUseCase(today) as MarkHolidayResult.Marked
            assertTrue(duplicate.alreadyMarked)

            val todayRemoved = removeUseCase(today) as RemoveHolidayResult.Removed
            assertEquals(0, todayRemoved.reopenedCount)

            val farFuture = markUseCase(today.plusDays(400)) as MarkHolidayResult.Marked
            assertFalse(farFuture.alreadyMarked)
            assertTrue(holidayRepository.isHoliday(today.plusDays(400)))
        }

    @Test
    fun markHoliday_rejectsTodayWithRealAnswer_andE3ResolvesUnansweredOnUnansweredToday() =
        runTest {
            val today = LocalDate.of(2026, 12, 8)
            val answered =
                CheckIn(
                    id = "ci-answered",
                    subjectId = "s1",
                    slotId = "sl-1",
                    localDate = today,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = clock.instant().minusSeconds(3_600),
                    status = CheckInStatus.NOTIFIED,
                    answer = Answer.ATTENDED,
                    attendedPeriods = 1,
                    answeredAt = clock.instant().minusSeconds(3_000),
                    updatedAt = clock.instant().minusSeconds(3_000),
                )
            val pending =
                CheckIn(
                    id = "ci-pending",
                    subjectId = "s2",
                    slotId = "sl-2",
                    localDate = today,
                    timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(10, 50)),
                    weight = 1,
                    dueAt = clock.instant().minusSeconds(1_800),
                    status = CheckInStatus.NOTIFIED,
                    answer = null,
                    updatedAt = clock.instant().minusSeconds(1_800),
                )
            checkInRepository.checkInsFlow.value = listOf(answered, pending)

            // Once any class today has a real answer, marking today as holiday is locked.
            assertTrue(createMarkHoliday()(today) is MarkHolidayResult.LockedAnswered)
            assertFalse(holidayRepository.isHoliday(today))
            assertTrue(cancelledIds.isEmpty())
            assertEquals(0, rescheduleCount)

            // If today has only unanswered classes, E3 resolves them to HOLIDAY and cancels notifications.
            checkInRepository.checkInsFlow.value = listOf(pending)
            val result = createMarkHoliday()(today) as MarkHolidayResult.Marked
            assertEquals(1, result.resolvedCount)
            assertEquals(listOf("ci-pending"), cancelledIds)
            assertEquals(1, rescheduleCount)

            assertEquals(Answer.HOLIDAY, checkInRepository.getById("ci-pending")?.answer)
            val pendingEvents = checkInRepository.getForCheckIn("ci-pending")
            assertEquals(EventType.HOLIDAY_APPLIED, pendingEvents.single().eventType)
            assertEquals(EventSource.SYSTEM, pendingEvents.single().source)
        }

    @Test
    fun removeHoliday_e22_reopensEndedClassesInPendingWithoutNotifying_andLeavesFutureClassesUnsuppressed() =
        runTest {
            val today = LocalDate.of(2026, 12, 8) // Tuesday (weekday = 1)
            val createdEarlier = today.atTime(7, 0).atZone(AppTime.ZONE_ID).toInstant()
            setupE22HolidayFixture(today, createdEarlier)

            val result = createRemoveHoliday()(today) as RemoveHolidayResult.Removed
            assertEquals(1, result.reopenedCount)
            assertFalse(holidayRepository.isHoliday(today))
            assertEquals(1, rescheduleCount)

            val allToday = checkInRepository.observeForDate(today).first()
            assertEquals(2, allToday.size)

            val firstEnded = allToday.first { it.slotId == "sl-ended" }
            assertNull(firstEnded.answer)
            assertTrue(firstEnded.notificationSuppressed)

            val secondEnded = allToday.first { it.slotId == "sl-ended-2" }
            assertNull(secondEnded.answer)
            assertTrue(secondEnded.notificationSuppressed)
            assertTrue(allToday.none { it.slotId == "sl-future" })

            val pending = ObservePendingCheckIns(checkInRepository)(clock.instant()).first()
            assertTrue(pending.any { it.slotId == "sl-ended" })
            assertTrue(pending.any { it.slotId == "sl-ended-2" })

            // Advance past sl-future end time (14:50 IST): EnsureCheckIns materializes it unsuppressed.
            clock.currentInstant = today.atTime(15, 0).atZone(AppTime.ZONE_ID).toInstant()
            createEnsureCheckIns()(clock.instant())
            val afterFutureEnd = checkInRepository.observeForDate(today).first()
            val futureClass = afterFutureEnd.first { it.slotId == "sl-future" }
            assertNull(futureClass.answer)
            assertFalse(futureClass.notificationSuppressed)
        }

    private fun createMarkHoliday(): MarkHoliday =
        MarkHoliday(
            clock = clock,
            holidayRepository = holidayRepository,
            notificationCanceller = CheckInNotificationCanceller { cancelledIds.add(it) },
            alarmScheduler = AlarmScheduler { rescheduleCount++ },
        )

    private fun createEnsureCheckIns(): EnsureCheckIns =
        EnsureCheckIns(
            clock = clock,
            settingsRepository = settingsRepository,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            holidayRepository = holidayRepository,
            checkInRepository = checkInRepository,
        )

    private fun createRemoveHoliday(): RemoveHoliday =
        RemoveHoliday(
            clock = clock,
            holidayRepository = holidayRepository,
            ensureCheckIns = createEnsureCheckIns(),
            checkInRepository = checkInRepository,
            alarmScheduler = AlarmScheduler { rescheduleCount++ },
        )

    private suspend fun setupE22HolidayFixture(
        today: LocalDate,
        createdEarlier: Instant,
    ) {
        subjectRepository.flow.value = listOf(testSubject("s1", "Maths"), testSubject("s2", "Physics"))
        slotRepository.flow.value =
            listOf(
                testSlot(
                    id = "sl-ended",
                    subjectId = "s1",
                    weekday = 1,
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 50),
                    createdAt = createdEarlier,
                ),
                testSlot(
                    id = "sl-ended-2",
                    subjectId = "s2",
                    weekday = 1,
                    start = LocalTime.of(10, 0),
                    end = LocalTime.of(10, 50),
                    createdAt = createdEarlier,
                ),
                testSlot(
                    id = "sl-future",
                    subjectId = "s1",
                    weekday = 1,
                    start = LocalTime.of(14, 0),
                    end = LocalTime.of(14, 50),
                    createdAt = createdEarlier,
                ),
            )
        checkInRepository.checkInsFlow.value =
            listOf(
                CheckIn(
                    id = "ci-ended-1",
                    subjectId = "s1",
                    slotId = "sl-ended",
                    localDate = today,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = today.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                    status = CheckInStatus.NOTIFIED,
                    answer = Answer.HOLIDAY,
                    answeredAt = createdEarlier,
                    updatedAt = createdEarlier,
                ),
            )
        holidayRepository.addHoliday(today)
    }
}
