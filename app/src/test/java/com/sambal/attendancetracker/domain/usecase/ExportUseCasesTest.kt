package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.export.CsvWriter
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSlot
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class ExportUseCasesTest {
    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository

    @Before
    fun setUp() {
        // 2026-12-08T06:00:00Z = 2026-12-08 11:30 IST.
        clock = MutableClock(Instant.parse("2026-12-08T06:00:00Z"))
        settingsRepository = FakeSettingsRepository(AppSettings(targetPercent = 75))
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        semesterRepository = FakeSemesterRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
    }

    @Test
    fun buildAttendanceRecordsCsv_ordersAscending_includesAllAnswers_andExcludesOldSemesters() =
        runTest {
            val oldSemester =
                Semester(
                    id = "sem-old",
                    name = "Semester 0",
                    startedOn = LocalDate.of(2026, 1, 1),
                    endedOn = LocalDate.of(2026, 5, 1),
                    isCurrent = false,
                    updatedAt = Instant.EPOCH,
                )
            semesterRepository.allFlow.value = listOf(oldSemester, semesterRepository.flow.value!!)
            subjectRepository.flow.value =
                listOf(
                    SubjectWithBalance(
                        subject =
                            Subject(
                                id = "s-old",
                                semesterId = "sem-old",
                                name = "Old History",
                                nameKey = "old history",
                                updatedAt = Instant.EPOCH,
                            ),
                        openingBalance = null,
                    ),
                    testSubject("s1", "=Maths"),
                    testSubject("s2", "Lab"),
                )
            checkInRepository.checkInsFlow.value =
                listOf(
                    checkIn("c-old", "s-old", LocalDate.of(2026, 2, 1), 9, 0, Answer.ATTENDED, 1, 1),
                    checkIn("c-late", "s2", LocalDate.of(2026, 12, 8), 14, 0, Answer.PARTIAL, 2, 1, isLate = true),
                    checkIn("c-early", "s1", LocalDate.of(2026, 12, 8), 9, 0, Answer.ATTENDED, 1, 1),
                    checkIn("c-unans", "s1", LocalDate.of(2026, 12, 7), 11, 0, null, 1, 0),
                )

            val payload =
                BuildAttendanceRecordsCsv(
                    clock = clock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    checkInRepository = checkInRepository,
                )()

            assertEquals("attendance_records_2026-12-08.csv", payload.suggestedFileName)
            assertTrue(payload.content.startsWith(CsvWriter.UTF8_BOM))
            val lines =
                payload.content
                    .removePrefix(CsvWriter.UTF8_BOM)
                    .trimEnd('\r', '\n')
                    .split("\r\n")
            assertEquals(4, lines.size)
            assertEquals("date,weekday,subject,start,end,periods,answer,attended_periods,was_late", lines[0])
            assertEquals("2026-12-07,Monday,'=Maths,11:00 AM,11:50 AM,1,unanswered,0,false", lines[1])
            assertEquals("2026-12-08,Tuesday,'=Maths,9:00 AM,9:50 AM,1,attended,1,false", lines[2])
            assertEquals("2026-12-08,Tuesday,Lab,2:00 PM,2:50 PM,2,attended 1 of 2,1,true", lines[3])
        }

    @Test
    fun buildAttendanceRecordsCsv_withoutCurrentSemester_returnsHeaderOnly() =
        runTest {
            semesterRepository.flow.value = null

            val payload =
                BuildAttendanceRecordsCsv(
                    clock = clock,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    checkInRepository = checkInRepository,
                )()

            assertEquals(
                "${CsvWriter.UTF8_BOM}date,weekday,subject,start,end,periods,answer,attended_periods,was_late\r\n",
                payload.content,
            )
        }

    @Test
    fun buildSubjectSummaryCsv_matchesAttendanceMathAndIncludesOverallRow() =
        runTest {
            subjectRepository.flow.value =
                listOf(
                    testSubject("s1", "Maths", openingAttended = 18, openingTotal = 22),
                    testSubject("s2", "Chemistry", openingAttended = 0, openingTotal = 0),
                )
            slotRepository.flow.value =
                listOf(
                    testSlot("sl-1", "s1", weekday = 0, LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    testSlot("sl-2", "s2", weekday = 0, LocalTime.of(10, 0), LocalTime.of(10, 50)),
                )
            checkInRepository.checkInsFlow.value =
                listOf(
                    checkIn("c1", "s2", LocalDate.of(2026, 12, 7), 10, 0, Answer.BUNKED, 1, 0),
                    checkIn("c2", "s2", LocalDate.of(2026, 12, 8), 10, 0, Answer.ATTENDED, 1, 1),
                )

            val observeStats =
                ObserveStats(
                    settingsRepository = settingsRepository,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    checkInRepository = checkInRepository,
                )
            val payload = BuildSubjectSummaryCsv(clock = clock, observeStats = observeStats)()

            assertEquals("subject_summary_2026-12-08.csv", payload.suggestedFileName)
            val lines =
                payload.content
                    .removePrefix(CsvWriter.UTF8_BOM)
                    .trimEnd('\r', '\n')
                    .split("\r\n")
            assertEquals(4, lines.size)
            assertEquals(
                "subject,attended_periods,total_periods,percent,status,skip_allowance,classes_needed,bunks",
                lines[0],
            )
            // Maths: 18/22 = 81.8% -> skip 2
            assertEquals("Maths,18,22,81.8,on track,2,,0", lines[1])
            // Chemistry: 1/2 = 50.0% -> need 2, 1 bunk
            assertEquals("Chemistry,1,2,50.0,behind,,2,1", lines[2])
            // Overall: 19/24 = 79.2% -> skip 1, 1 bunk
            assertEquals("Overall,19,24,79.2,on track,1,,1", lines[3])
        }

    @Test
    fun buildSubjectSummaryCsv_whenNoData_outputsNoDataOverallRow() =
        runTest {
            val observeStats =
                ObserveStats(
                    settingsRepository = settingsRepository,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    checkInRepository = checkInRepository,
                )
            val payload = BuildSubjectSummaryCsv(clock = clock, observeStats = observeStats)()
            val lines =
                payload.content
                    .removePrefix(CsvWriter.UTF8_BOM)
                    .trimEnd('\r', '\n')
                    .split("\r\n")
            assertEquals(2, lines.size)
            assertEquals("Overall,0,0,,no data,,,0", lines[1])
        }

    private fun checkIn(
        id: String,
        subjectId: String,
        date: LocalDate,
        startHour: Int,
        startMinute: Int,
        answer: Answer?,
        weight: Int,
        attended: Int,
        isLate: Boolean = false,
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = subjectId,
            slotId = "slot-$id",
            localDate = date,
            timeRange = TimeRange(LocalTime.of(startHour, startMinute), LocalTime.of(startHour, startMinute + 50)),
            weight = weight,
            dueAt = Instant.parse("2026-12-08T04:20:00Z"),
            status = CheckInStatus.NOTIFIED,
            answer = answer,
            attendedPeriods = attended,
            isLate = isLate,
            answeredAt = if (answer != null) Instant.parse("2026-12-08T04:25:00Z") else null,
            updatedAt = Instant.parse("2026-12-08T04:25:00Z"),
        )
}
