package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeNotificationLogRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSlot
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CheckInNotificationCoordinatorTest {
    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var notificationLogRepository: FakeNotificationLogRepository
    private lateinit var notifier: RecordingNotifier
    private var rescheduleCount = 0
    private lateinit var coordinator: CheckInNotificationCoordinator

    @Before
    fun setUp() {
        val monday10Am =
            LocalDate
                .of(2026, 12, 7)
                .atTime(10, 0)
                .atZone(AppTime.ZONE_ID)
                .toInstant()
        clock = MutableClock(monday10Am)
        settingsRepository = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        holidayRepository = FakeHolidayRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
        notificationLogRepository = FakeNotificationLogRepository()
        notifier = RecordingNotifier()
        rescheduleCount = 0

        coordinator =
            CheckInNotificationCoordinator(
                clock = clock,
                ensureCheckIns =
                    EnsureCheckIns(
                        clock = clock,
                        settingsRepository = settingsRepository,
                        semesterRepository = semesterRepository,
                        subjectRepository = subjectRepository,
                        slotRepository = slotRepository,
                        holidayRepository = holidayRepository,
                        checkInRepository = checkInRepository,
                    ),
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                checkInRepository = checkInRepository,
                notificationLogRepository = notificationLogRepository,
                notifier = notifier,
                alarmScheduler = AlarmScheduler { rescheduleCount += 1 },
            )
    }

    @Test
    fun notifiesDueCheckInOnce_logsDelivery_andReschedulesAlarm() =
        runTest {
            val slotCreated =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(7, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "mon-1",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 55),
                        createdAt = slotCreated,
                    ),
                )

            val firstCount = coordinator.processDueCheckIns(forceLateCopy = false)
            assertEquals(1, firstCount)
            assertEquals(1, notifier.postedPrompts.size)
            assertFalse(notifier.postedPrompts.single().isLate)
            assertEquals(1, notificationLogRepository.flow.value.size)
            assertEquals(1, rescheduleCount)

            // Re-running does not post a duplicate notification.
            val secondCount = coordinator.processDueCheckIns(forceLateCopy = false)
            assertEquals(0, secondCount)
            assertEquals(1, notifier.postedPrompts.size)
            assertEquals(2, rescheduleCount)
        }

    @Test
    fun catchUpNotifies2HourLateClass_andSkipsClassOlderThan24Hours() =
        runTest {
            val twoDaysAgo =
                LocalDate
                    .of(2026, 12, 5)
                    .atTime(7, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            // Current time: Monday Dec 7, 11:50 AM IST.
            clock.currentInstant =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(11, 50)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Recent"), testSubject("s2", "Old"))
            slotRepository.flow.value =
                listOf(
                    // Ended 2 hours ago (Monday 9:50 AM IST) -> within 24h window.
                    testSlot(
                        id = "slot-2h",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        createdAt = twoDaysAgo,
                    ),
                    // Ended > 30h ago (Sunday 05:00 AM IST, ~30h50m earlier) -> excluded.
                    testSlot(
                        id = "slot-30h",
                        subjectId = "s2",
                        weekday = AppTime.SUNDAY,
                        start = LocalTime.of(4, 10),
                        end = LocalTime.of(5, 0),
                        createdAt = twoDaysAgo,
                    ),
                )

            val notified = coordinator.processDueCheckIns(forceLateCopy = true)
            assertEquals(1, notified)
            assertEquals(1, notifier.postedPrompts.size)
            assertEquals("Recent", notifier.postedPrompts.single().subjectName)
            assertTrue(notifier.postedPrompts.single().isLate)
            // Older check-in still exists in Pending, just never notified.
            assertEquals(2, checkInRepository.checkInsFlow.value.size)
        }

    @Test
    fun whenNotifierReturnsFalse_doesNotInsertNotificationLog() =
        runTest {
            val slotCreated =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(7, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "mon-1",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        createdAt = slotCreated,
                    ),
                )
            notifier.allowPosting = false

            val count = coordinator.processDueCheckIns(forceLateCopy = false)
            assertEquals(0, count)
            assertTrue(notificationLogRepository.flow.value.isEmpty())
            assertEquals(1, rescheduleCount)
        }

    @Test
    fun existingLogPreventsNotificationEvenWhenNewCoordinatorRuns() =
        runTest {
            val slotCreated =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(7, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "mon-1",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        createdAt = slotCreated,
                    ),
                )
            coordinator.processDueCheckIns(forceLateCopy = false)
            val checkInId =
                checkInRepository.checkInsFlow.value
                    .single()
                    .id
            assertEquals(
                listOf<NotificationLogEntry>(notificationLogRepository.flow.value.single()),
                notificationLogRepository.getForCheckIn(checkInId),
            )
        }

    private class RecordingNotifier : CheckInNotifier {
        data class PromptCall(
            val checkIn: CheckIn,
            val subjectName: String,
            val isLate: Boolean,
        )

        var allowPosting: Boolean = true
        val postedPrompts = mutableListOf<PromptCall>()

        override fun currentCopyTemplates(): NotificationCopyTemplates = NotificationCopyTemplates()

        override fun postCheckInPrompt(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
        ): Boolean {
            if (!allowPosting) return false
            postedPrompts.add(PromptCall(checkIn, subjectName, isLate))
            return true
        }

        override fun restoreAwaitingPrompt(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
        ) = Unit

        override fun postQuietConfirmation(
            checkInId: String,
            confirmationText: String,
            includeUndoAction: Boolean,
        ) = Unit

        override fun cancelForCheckIn(checkInId: String) = Unit
    }
}
