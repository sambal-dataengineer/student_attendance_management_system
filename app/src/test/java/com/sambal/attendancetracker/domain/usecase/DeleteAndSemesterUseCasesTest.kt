package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class DeleteAndSemesterUseCasesTest {
    private lateinit var clock: MutableClock
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private var cancelledAllCount = 0
    private var rescheduleCount = 0

    @Before
    fun setUp() {
        clock = MutableClock(Instant.parse("2026-12-08T06:00:00Z"))
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        semesterRepository =
            FakeSemesterRepository(
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
            )
        cancelledAllCount = 0
        rescheduleCount = 0
    }

    @Test
    fun deleteConfirmationValidator_requiresExactCaseSensitiveWordAfterTrim() {
        assertFalse("Empty string must not confirm", DeleteConfirmationValidator.isConfirmed(""))
        assertFalse("Lowercase 'delete' must not confirm", DeleteConfirmationValidator.isConfirmed("delete"))
        assertFalse("Mixed case 'Delete' must not confirm", DeleteConfirmationValidator.isConfirmed("Delete"))
        assertTrue("Single-space trimmed ' DELETE ' must confirm", DeleteConfirmationValidator.isConfirmed(" DELETE "))
        assertTrue("Exact 'DELETE' must confirm", DeleteConfirmationValidator.isConfirmed("DELETE"))
        assertFalse("Extra character 'DELETE1' must not confirm", DeleteConfirmationValidator.isConfirmed("DELETE1"))
        assertTrue(
            "Multi-space trimmed '  DELETE  ' must confirm",
            DeleteConfirmationValidator.isConfirmed("  DELETE  "),
        )
        assertFalse("Extra word 'DELETE NOW' must not confirm", DeleteConfirmationValidator.isConfirmed("DELETE NOW"))
    }

    @Test
    fun suggestNextSemesterName_usesHighestNumberOrCount() {
        assertEquals("Semester 1", suggestNextSemesterName(emptyList()))
        assertEquals(
            "Semester 2",
            suggestNextSemesterName(listOf(semester("s1", "Semester 1"))),
        )
        assertEquals(
            "Semester 4",
            suggestNextSemesterName(listOf(semester("s1", "Semester 1"), semester("s3", "Semester 3"))),
        )
        assertEquals(
            "Semester 3",
            suggestNextSemesterName(listOf(semester("s1", "Fall"), semester("s2", "Spring"))),
        )
    }

    @Test
    fun startNewSemester_validatesNameAndRejectsEmptyOrTooLong() =
        runTest {
            val useCase = createStartNewSemester()

            assertEquals(StartNewSemesterResult.EmptyName, useCase("   ", copyTimetable = true))
            assertEquals(
                StartNewSemesterResult.NameTooLong,
                useCase("A".repeat(41), copyTimetable = true),
            )
            assertEquals(0, cancelledAllCount)
            assertEquals(0, rescheduleCount)
        }

    @Test
    fun startNewSemester_withCopy_copiesSubjectsAndSlotsWithoutOpeningBalance_andSetsCreatedAt() =
        runTest {
            subjectRepository.flow.value =
                listOf(
                    testSubject("sub-1", "Maths", openingAttended = 18, openingTotal = 22),
                    testSubject("sub-arch", "Archived", archivedAt = Instant.EPOCH),
                )
            slotRepository.flow.value =
                listOf(
                    testSlot(
                        id = "sl-1",
                        subjectId = "sub-1",
                        weekday = 1,
                        start = LocalTime.of(9, 0),
                        end = LocalTime.of(9, 50),
                        createdAt = Instant.EPOCH,
                    ),
                    testSlot("sl-arch", "sub-arch", weekday = 1, LocalTime.of(10, 0), LocalTime.of(10, 50)),
                )

            val result =
                createStartNewSemester()(
                    rawName = "  Semester 2  ",
                    copyTimetable = true,
                ) as StartNewSemesterResult.Started

            assertEquals("Semester 2", result.semester.name)
            assertTrue(result.semester.isCurrent)
            assertEquals(1, cancelledAllCount)
            assertEquals(1, rescheduleCount)

            val allSemesters = semesterRepository.observeActiveSemesters().first()
            assertEquals(2, allSemesters.size)
            assertFalse(allSemesters.first { it.name == "Semester 1" }.isCurrent)

            val newSubjects = subjectRepository.observeActiveSubjects(result.semester.id).first()
            assertEquals(1, newSubjects.size)
            assertEquals("Maths", newSubjects.single().subject.name)
            assertNull(newSubjects.single().openingBalance)

            val copiedSlot =
                slotRepository.flow.value.first {
                    it.subjectId == newSubjects.single().subject.id
                }
            assertEquals(clock.instant(), copiedSlot.createdAt)
        }

    @Test
    fun startNewSemester_withoutCopy_leavesNewSemesterEmpty() =
        runTest {
            subjectRepository.flow.value = listOf(testSubject("sub-1", "Maths"))
            slotRepository.flow.value =
                listOf(testSlot("sl-1", "sub-1", weekday = 1, LocalTime.of(9, 0), LocalTime.of(9, 50)))

            val result =
                createStartNewSemester()(
                    rawName = "Semester 2",
                    copyTimetable = false,
                ) as StartNewSemesterResult.Started

            assertTrue(subjectRepository.observeActiveSubjects(result.semester.id).first().isEmpty())
        }

    @Test
    fun startNewSemester_withFixedClockAcrossUtcMidnight_usesAsiaKolkataDate() =
        runTest {
            // 2026-12-06T20:00:00Z is 2026-12-07 01:30 AM in Asia/Kolkata, while UTC is still Dec 6.
            val istNextDayInstant = Instant.parse("2026-12-06T20:00:00Z")
            val utcZonedClock = java.time.Clock.fixed(istNextDayInstant, ZoneOffset.UTC)
            val useCase =
                StartNewSemester(
                    clock = utcZonedClock,
                    semesterRepository = semesterRepository,
                    notificationCanceller =
                        object : CheckInNotificationCanceller {
                            override fun cancelForCheckIn(checkInId: String) = Unit

                            override fun cancelAll() = Unit
                        },
                    alarmScheduler = AlarmScheduler {},
                )

            val result = useCase(rawName = "Winter 2027", copyTimetable = false) as StartNewSemesterResult.Started

            assertEquals(LocalDate.of(2026, 12, 7), result.semester.startedOn)
            assertEquals(istNextDayInstant, result.semester.updatedAt)
        }

    private fun createStartNewSemester(): StartNewSemester =
        StartNewSemester(
            clock = clock,
            semesterRepository = semesterRepository,
            notificationCanceller =
                object : CheckInNotificationCanceller {
                    override fun cancelForCheckIn(checkInId: String) = Unit

                    override fun cancelAll() {
                        cancelledAllCount++
                    }
                },
            alarmScheduler = AlarmScheduler { rescheduleCount++ },
        )

    private fun semester(
        id: String,
        name: String,
    ): Semester =
        Semester(
            id = id,
            name = name,
            startedOn = LocalDate.of(2026, 8, 1),
            isCurrent = false,
            updatedAt = Instant.EPOCH,
        )
}
