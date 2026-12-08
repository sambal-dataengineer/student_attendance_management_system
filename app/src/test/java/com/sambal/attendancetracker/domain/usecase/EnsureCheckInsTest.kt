package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class EnsureCheckInsTest {
    // Monday 2026-12-07 10:00 AM IST = 04:30 UTC
    private val monday10AmIst: Instant =
        LocalDate
            .of(2026, 12, 7)
            .atTime(10, 0)
            .atZone(AppTime.ZONE_ID)
            .toInstant()

    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var ensureCheckIns: EnsureCheckIns

    @Before
    fun setUp() {
        clock = MutableClock(monday10AmIst)
        settingsRepository = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        holidayRepository = FakeHolidayRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
        ensureCheckIns =
            EnsureCheckIns(
                clock = clock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )
    }

    @Test
    fun ensureCheckIns_createsRowsOnlyForEndedOccurrences_andCopiesSnapshots() =
        runTest {
            val createdEarlier =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(8, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    // Ended at 9:50 AM IST <= 10:00 AM IST -> created
                    testSlot(
                        id = "slot-ended",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 2,
                        createdAt = createdEarlier,
                    ),
                    // Ends at 11:00 AM IST > 10:00 AM IST -> NOT created yet
                    testSlot(
                        id = "slot-upcoming",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(10, 10),
                        end = LocalTime.of(11, 0),
                        weight = 1,
                        createdAt = createdEarlier,
                    ),
                )

            val inserted = ensureCheckIns(monday10AmIst)

            assertEquals(1, inserted)
            val rows = checkInRepository.checkInsFlow.value
            assertEquals(1, rows.size)
            val created = rows.single()
            assertEquals("slot-ended", created.slotId)
            assertEquals(LocalDate.of(2026, 12, 7), created.localDate)
            assertEquals(LocalTime.of(9, 0), created.timeRange.start)
            assertEquals(LocalTime.of(9, 50), created.timeRange.end)
            assertEquals(2, created.weight)
            assertEquals(
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(9, 50)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant(),
                created.dueAt,
            )
            assertEquals(CheckInStatus.NOTIFIED, created.status)
            assertFalse(created.isLate)
        }

    @Test
    fun ensureCheckIns_isIdempotentWhenCalledRepeatedly() =
        runTest {
            val createdEarlier =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(8, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "slot-1",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = createdEarlier,
                    ),
                )

            assertEquals(1, ensureCheckIns(monday10AmIst))
            assertEquals(0, ensureCheckIns(monday10AmIst.plusSeconds(30)))
            assertEquals(1, checkInRepository.checkInsFlow.value.size)
        }

    @Test
    fun ensureCheckIns_skipsHolidays() =
        runTest {
            val createdLastWeek =
                LocalDate
                    .of(2026, 11, 29)
                    .atTime(8, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "slot-mon",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = createdLastWeek,
                    ),
                )
            holidayRepository.addHoliday(LocalDate.of(2026, 12, 7))

            val inserted = ensureCheckIns(monday10AmIst)

            // 7 days ago (Nov 30, Monday) is created, Dec 7 (Monday, holiday) is skipped.
            assertEquals(1, inserted)
            assertEquals(
                listOf(LocalDate.of(2026, 11, 30)),
                checkInRepository.checkInsFlow.value.map { it.localDate },
            )
        }

    @Test
    fun ensureCheckIns_doesNothingWhileSetupStateIsNotActive() =
        runTest {
            settingsRepository.flow.value = AppSettings(setupState = SetupState.IN_PROGRESS)
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot("slot-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50), 1, Instant.EPOCH),
                )

            assertEquals(0, ensureCheckIns(monday10AmIst))
            assertTrue(checkInRepository.checkInsFlow.value.isEmpty())
        }

    @Test
    fun ensureCheckIns_e11_skipsOccurrenceEndedBeforeSlotCreatedAt() =
        runTest {
            // Slot was created at 10:00 AM IST on Dec 7, AFTER 9:00-9:50 AM ended.
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "slot-retroactive",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = monday10AmIst,
                    ),
                )

            // Even at 11:00 AM IST, neither Dec 7 9:50 AM nor Nov 30 9:50 AM should be materialized.
            val monday11AmIst =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(11, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            assertEquals(0, ensureCheckIns(monday11AmIst))
            assertTrue(checkInRepository.checkInsFlow.value.isEmpty())
        }

    @Test
    fun ensureCheckIns_setsLateFlagWhenMoreThanTenMinutesAfterEnd_andRespectsFourteenDayWindow() =
        runTest {
            // Created 20 days before Dec 7 so lookback boundary (14 days ago vs 15 days ago) is tested cleanly.
            val createdWayBefore =
                LocalDate
                    .of(2026, 11, 17)
                    .atTime(8, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    // Sunday slot: Nov 29 (8 days ago, included) AND Nov 22 (15 days ago -> outside 0..14 window)
                    testSlot(
                        id = "slot-sun",
                        subjectId = "s1",
                        weekday = AppTime.SUNDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = createdWayBefore,
                    ),
                    // Monday slot ending 9:50 AM: Nov 23 (14 days ago, included), Nov 30, Dec 7 (10m -> NOT late)
                    testSlot(
                        id = "slot-10m",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = createdWayBefore,
                    ),
                    // Monday slot ending 9:49 AM: at 10:00:00 AM IST -> 11m (>10m) -> IS late
                    testSlot(
                        id = "slot-11m",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(8, 0),
                        end = LocalTime.of(9, 49),
                        weight = 1,
                        createdAt = createdWayBefore,
                    ),
                )

            ensureCheckIns(monday10AmIst)

            val rows = checkInRepository.checkInsFlow.value
            // Nov 22 (15 days ago) must NOT exist. Nov 23 (14 days ago) and Nov 29 (8 days ago) exist.
            assertFalse(rows.any { it.localDate == LocalDate.of(2026, 11, 22) })
            assertTrue(rows.any { it.localDate == LocalDate.of(2026, 11, 23) })
            assertTrue(rows.any { it.localDate == LocalDate.of(2026, 11, 29) })

            val dec7Rows = rows.filter { it.localDate == LocalDate.of(2026, 12, 7) }.associateBy { it.slotId }
            assertFalse(dec7Rows.getValue("slot-10m").isLate)
            assertTrue(dec7Rows.getValue("slot-11m").isLate)
        }

    @Test
    fun ensureCheckIns_skipsDatesBeforeSemesterStart() =
        runTest {
            val currentSem = semesterRepository.flow.value!!
            semesterRepository.flow.value = currentSem.copy(startedOn = LocalDate.of(2026, 12, 1))
            val createdWayBefore =
                LocalDate
                    .of(2026, 11, 15)
                    .atTime(8, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "slot-mon",
                        subjectId = "s1",
                        weekday = AppTime.MONDAY,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        weight = 1,
                        createdAt = createdWayBefore,
                    ),
                )

            ensureCheckIns(monday10AmIst)

            // Nov 30 (before Dec 1 semester start) is skipped; Dec 7 is created.
            assertEquals(
                listOf(LocalDate.of(2026, 12, 7)),
                checkInRepository.checkInsFlow.value.map { it.localDate },
            )
        }
}
