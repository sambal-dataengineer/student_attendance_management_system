package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class NextClassEndTest {
    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var useCase: NextClassEnd

    @Before
    fun setUp() {
        // 2026-12-07 is Monday IST.
        clock =
            MutableClock(
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(9, 0)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant(),
            )
        settingsRepository = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        holidayRepository = FakeHolidayRepository()
        useCase =
            NextClassEnd(
                clock = clock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
            )
    }

    @Test
    fun returnsNull_whenSetupIsNotActiveOrNoActiveSlots() =
        runTest {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(testSlot("slot-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)))

            settingsRepository.flow.value = AppSettings(setupState = SetupState.IN_PROGRESS)
            assertNull(useCase())

            settingsRepository.flow.value = AppSettings(setupState = SetupState.ACTIVE)
            slotRepository.flow.value = emptyList()
            assertNull(useCase())
        }

    @Test
    fun returnsEarliestClassEndStrictlyAfterNow_ignoringEndedClassAtExactNow() =
        runTest {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"), testSubject("s2", "Physics"))
            slotRepository.flow.value =
                listOf(
                    testSlot("s-now", "s1", AppTime.MONDAY, LocalTime.of(8, 10), LocalTime.of(9, 0)),
                    testSlot("s-later", "s2", AppTime.MONDAY, LocalTime.of(10, 0), LocalTime.of(10, 50)),
                )

            val result = useCase()
            assertNotNull(result)
            val expectedEnd =
                LocalDate
                    .of(2026, 12, 7)
                    .atTime(10, 50)
                    .atZone(AppTime.ZONE_ID)
                    .toInstant()
            assertEquals(expectedEnd, result!!.endInstant)
            assertEquals(listOf("s-later"), result.occurrences.map { it.slot.id })
        }

    @Test
    fun returnsAllOccurrences_whenMultipleSlotsEndAtSameEarliestInstant() =
        runTest {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"), testSubject("s2", "Physics"))
            slotRepository.flow.value =
                listOf(
                    testSlot("slot-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    testSlot("slot-2", "s2", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)),
                )

            val result = useCase()
            assertNotNull(result)
            assertEquals(setOf("slot-1", "slot-2"), result!!.occurrences.map { it.slot.id }.toSet())
        }

    @Test
    fun skipsHolidays_andFindsSameWeekdayNextWeekWithinSevenDays() =
        runTest {
            val monday = LocalDate.of(2026, 12, 7)
            holidayRepository.addHoliday(monday)
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(testSlot("mon-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)))

            val result = useCase()
            assertNotNull(result)
            val nextMonday = LocalDate.of(2026, 12, 14)
            assertEquals(
                nextMonday.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                result!!.endInstant,
            )
            assertEquals(nextMonday, result.occurrences.single().localDate)
        }

    @Test
    fun usesIstDateBoundaryAfterUtcMidnightRollover() =
        runTest {
            // 2026-12-07T18:45:00Z is Monday UTC, but Tuesday 00:15 AM IST (Dec 8).
            val istTuesdayEarly = Instant.parse("2026-12-07T18:45:00Z")
            clock.currentInstant = istTuesdayEarly
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"), testSubject("s2", "Chem"))
            slotRepository.flow.value =
                listOf(
                    testSlot("mon-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    testSlot("tue-1", "s2", 1, LocalTime.of(9, 0), LocalTime.of(9, 50)),
                )

            val result = useCase()
            assertNotNull(result)
            assertEquals(LocalDate.of(2026, 12, 8), result!!.occurrences.single().localDate)
            assertEquals(
                "tue-1",
                result.occurrences
                    .single()
                    .slot.id,
            )
        }

    @Test
    fun scansBeyondSevenDaysWhenContinuousHolidaysSpanMoreThanAWeek() =
        runTest {
            val today = LocalDate.of(2026, 12, 7)
            for (offset in 0L..9L) {
                holidayRepository.addHoliday(today.plusDays(offset))
            }
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(testSlot("mon-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)))

            val result = useCase()
            assertNotNull(result)
            val expectedDate = LocalDate.of(2026, 12, 21) // Dec 7 & Dec 14 are both holidays
            assertEquals(expectedDate, result!!.occurrences.single().localDate)
            assertEquals(
                expectedDate.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                result.endInstant,
            )
        }

    @Test
    fun skipsDatesBeforeSemesterStartDate() =
        runTest {
            val currentSem = semesterRepository.flow.value!!
            semesterRepository.flow.value = currentSem.copy(startedOn = LocalDate.of(2026, 12, 10))
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            slotRepository.flow.value =
                listOf(testSlot("mon-1", "s1", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(9, 50)))

            val result = useCase()
            assertNotNull(result)
            // Dec 7 is before Dec 10 semester start, so next alarm is Monday Dec 14.
            assertEquals(LocalDate.of(2026, 12, 14), result!!.occurrences.single().localDate)
        }
}
