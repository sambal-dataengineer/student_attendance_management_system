package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.calendar.DayStatus
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSlot
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset

class CalendarUseCasesTest {
    // 2026-12-08 11:30 IST (Tuesday)
    private val todayIst = LocalDate.of(2026, 12, 8)
    private val nowInstant =
        todayIst
            .atTime(11, 30)
            .atZone(AppTime.ZONE_ID)
            .toInstant()

    private lateinit var clock: MutableClock
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var observeBounds: ObserveCalendarBounds
    private lateinit var observeMonth: ObserveCalendarMonth

    @Before
    fun setUp() {
        clock = MutableClock(nowInstant, ZoneOffset.UTC)
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        semesterRepository =
            FakeSemesterRepository(
                initial =
                    Semester(
                        id = "sem-1",
                        name = "Sem 1",
                        startedOn = LocalDate.of(2026, 12, 5),
                        endedOn = null,
                        isCurrent = true,
                        updatedAt = Instant.EPOCH,
                    ),
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
            )
        checkInRepository = FakeCheckInRepository(subjectRepository)
        holidayRepository = FakeHolidayRepository(checkInRepository)
        observeBounds = ObserveCalendarBounds(clock, semesterRepository)
        observeMonth =
            ObserveCalendarMonth(
                clock = clock,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                checkInRepository = checkInRepository,
                holidayRepository = holidayRepository,
            )
    }

    @Test
    fun observeCalendarBounds_usesIstDateAndSemesterStartMonth() =
        runTest {
            // 2026-12-08T19:00:00Z is already 2026-12-09 00:30 IST.
            clock.currentInstant = Instant.parse("2026-12-08T19:00:00Z")

            val (today, range) = observeBounds().first()

            assertEquals(LocalDate.of(2026, 12, 9), today)
            assertEquals(YearMonth.of(2026, 12), range.startMonth)
            assertEquals(YearMonth.of(2027, 1), range.endMonth)
        }

    @Test
    fun observeCalendarMonth_returnsEmptyMonthWhenNoCurrentSemester() =
        runTest {
            semesterRepository.flow.value = null

            val result = observeMonth(YearMonth.of(2026, 12)).first()

            assertEquals(31, result.days.size)
            assertTrue(result.days.all { it.evaluation.status == DayStatus.GREY && it.classes.isEmpty() })
        }

    @Test
    fun observeCalendarMonth_preservesPastSnapshotsEvenWhenSlotsOrSubjectsChange() =
        runTest {
            seedCalendarTestData()

            val monthData = observeMonth(YearMonth.of(2026, 12)).first()
            val byDate = monthData.days.associateBy { it.date }

            // Dec 7 (past): uses snapshots sorted by start time, unaffected by deleted subject or slot edits.
            val dec7 = byDate.getValue(LocalDate.of(2026, 12, 7))
            assertEquals(DayStatus.GREEN, dec7.evaluation.status)
            assertFalse(dec7.evaluation.hasUnanswered)
            assertEquals(listOf("Maths", "Old Lab"), dec7.classes.map { it.subjectName })
        }

    @Test
    fun observeCalendarMonth_mergesTodaySlots_respectsHolidayAndFuture_andExcludesOtherData() =
        runTest {
            seedCalendarTestData()

            val monthData = observeMonth(YearMonth.of(2026, 12)).first()
            val byDate = monthData.days.associateBy { it.date }

            // Dec 8 (today): combines answered morning check-in + unanswered afternoon active slot.
            val dec8 = byDate.getValue(todayIst)
            assertTrue(dec8.isToday)
            assertEquals(DayStatus.GREEN, dec8.evaluation.status)
            assertTrue(dec8.evaluation.hasUnanswered)
            assertEquals(listOf(Answer.ATTENDED, null), dec8.classes.map { it.answer })

            // Dec 9 (holiday): YELLOW and empty class list.
            val dec9 = byDate.getValue(LocalDate.of(2026, 12, 9))
            assertTrue(dec9.isHoliday)
            assertEquals(DayStatus.HOLIDAY, dec9.evaluation.status)
            assertTrue(dec9.classes.isEmpty())

            // Dec 11 (future Friday): GREY with upcoming scheduled class in sheet.
            val dec11 = byDate.getValue(LocalDate.of(2026, 12, 11))
            assertEquals(DayStatus.GREY, dec11.evaluation.status)
            assertFalse(dec11.evaluation.hasUnanswered)
            assertEquals(1, dec11.classes.size)
            assertEquals("Maths", dec11.classes.first().subjectName)
        }

    private suspend fun seedCalendarTestData() {
        seedSubjectsAndSlots()
        holidayRepository.addHoliday(LocalDate.of(2026, 12, 9))
        seedCalendarCheckIns()
    }

    private fun seedSubjectsAndSlots() {
        subjectRepository.flow.value =
            listOf(
                testSubject("s-active", "Maths"),
                testSubject("s-archived", "Old Lab", archivedAt = nowInstant),
                testSubject("s-other-sem", "History").let {
                    it.copy(subject = it.subject.copy(semesterId = "sem-other"))
                },
            )
        // Current timetable only has a Tuesday 14:00 slot; Monday slot was edited/deleted later.
        slotRepository.flow.value =
            listOf(
                testSlot(
                    id = "slot-tue-pm",
                    subjectId = "s-active",
                    weekday = AppTime.MONDAY + 1,
                    start = LocalTime.of(14, 0),
                    end = LocalTime.of(14, 50),
                ),
                testSlot(
                    id = "slot-fri",
                    subjectId = "s-active",
                    weekday = AppTime.MONDAY + 4,
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 50),
                ),
            )
    }

    private fun seedCalendarCheckIns() {
        checkInRepository.checkInsFlow.value =
            listOf(
                // Past Monday (Dec 7): snapshot of deleted archived subject & old time, plus active subject.
                checkIn(
                    id = "ci-past-1",
                    subjectId = "s-archived",
                    date = LocalDate.of(2026, 12, 7),
                    start = LocalTime.of(10, 0),
                    end = LocalTime.of(10, 50),
                    answer = Answer.ATTENDED,
                ),
                checkIn(
                    id = "ci-past-2",
                    subjectId = "s-active",
                    date = LocalDate.of(2026, 12, 7),
                    start = LocalTime.of(8, 0),
                    end = LocalTime.of(8, 50),
                    answer = Answer.ATTENDED,
                ),
                // Today (Dec 8) morning already materialized and answered; afternoon comes from active slot.
                checkIn(
                    id = "ci-today-am",
                    subjectId = "s-active",
                    date = todayIst,
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 50),
                    answer = Answer.ATTENDED,
                ),
                // Previous month & other semester rows must not pollute Dec 2026.
                checkIn(
                    id = "ci-nov",
                    subjectId = "s-active",
                    date = LocalDate.of(2026, 11, 30),
                    start = LocalTime.of(9, 0),
                    end = LocalTime.of(9, 50),
                    answer = Answer.ABSENT,
                ),
                checkIn(
                    id = "ci-other-sem",
                    subjectId = "s-other-sem",
                    date = LocalDate.of(2026, 12, 7),
                    start = LocalTime.of(12, 0),
                    end = LocalTime.of(12, 50),
                    answer = Answer.ABSENT,
                ),
            )
    }

    private fun checkIn(
        id: String,
        subjectId: String,
        date: LocalDate,
        start: LocalTime,
        end: LocalTime,
        answer: Answer?,
    ): CheckIn =
        CheckIn(
            id = id,
            slotId = "slot-$id",
            subjectId = subjectId,
            localDate = date,
            timeRange = TimeRange(start, end),
            weight = 1,
            dueAt = nowInstant,
            status = if (answer == null) CheckInStatus.SCHEDULED else CheckInStatus.NOTIFIED,
            answer = answer,
            attendedPeriods = if (answer == Answer.ATTENDED) 1 else 0,
            answeredAt = if (answer == null) null else nowInstant,
            updatedAt = nowInstant,
        )
}
