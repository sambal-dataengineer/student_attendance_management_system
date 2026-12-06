package com.sambal.attendancetracker.data.local

import android.content.Context
import androidx.room.Delete
import androidx.room.Room
import androidx.room.Update
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sambal.attendancetracker.data.local.dao.AttendanceEventDao
import com.sambal.attendancetracker.data.repository.AttendanceEventRepositoryImpl
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.repository.AttendanceEventRepository
import com.sambal.attendancetracker.domain.schedule.TimeRange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CheckInAndEventPersistenceTest {
    private lateinit var database: AttendanceDatabase
    private lateinit var semesterRepo: SemesterRepositoryImpl
    private lateinit var subjectRepo: SubjectRepositoryImpl
    private lateinit var slotRepo: SlotRepositoryImpl
    private lateinit var checkInRepo: CheckInRepositoryImpl
    private lateinit var eventRepo: AttendanceEventRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AttendanceDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        semesterRepo = SemesterRepositoryImpl(database, database.semesterDao())
        subjectRepo =
            SubjectRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                subjectDao = database.subjectDao(),
                slotDao = database.slotDao(),
            )
        slotRepo = SlotRepositoryImpl(database, database.slotDao(), database.subjectDao())
        checkInRepo = CheckInRepositoryImpl(database, database.checkInDao(), database.attendanceEventDao())
        eventRepo = AttendanceEventRepositoryImpl(database.attendanceEventDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun checkIns_uniquenessPerSlotAndDate_andPartialRule_areEnforced() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Maths").subject
            val w1Slot =
                slotRepo.createSlot(
                    subjectId = subject.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            val date = LocalDate.of(2026, 12, 7)
            val first =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = w1Slot.id,
                    localDate = date,
                    timeRange = w1Slot.timeRange,
                    weight = 1,
                    dueAt = Instant.parse("2026-12-07T04:20:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.now(),
                )
            val duplicate =
                first.copy(
                    id = UUID.randomUUID().toString(),
                    status = CheckInStatus.SCHEDULED,
                )

            assertTrue(checkInRepo.insertIdempotently(first))
            assertFalse(checkInRepo.insertIdempotently(duplicate))
            assertEquals(1, checkInRepo.observeForDate(date).first().size)
            assertEquals(CheckInStatus.NOTIFIED, checkInRepo.getById(first.id)?.status)

            // PARTIAL is invalid for weight-1 slots and must leave the row unanswered.
            try {
                checkInRepo.answerCheckIn(first.id, Answer.PARTIAL)
                fail("Expected IllegalArgumentException for PARTIAL on weight-1 check-in")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
            assertNull(checkInRepo.getById(first.id)?.answer)
            assertTrue(eventRepo.getForCheckIn(first.id).isEmpty())
        }

    @Test
    fun subjectCountsQuery_combinesOpeningBalanceAndAllAnswerTypesExactly() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Algorithms", 10, 12).subject
            val baseDate = LocalDate.of(2026, 12, 1)

            suspend fun createAndAnswer(
                dayOffset: Long,
                weight: Int,
                answer: Answer,
            ) {
                val slot =
                    slotRepo.createSlot(
                        subjectId = subject.id,
                        weekday = dayOffset.toInt() % 7,
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(10, 40)),
                        weight = weight,
                    )
                val checkIn =
                    CheckIn(
                        id = UUID.randomUUID().toString(),
                        subjectId = subject.id,
                        slotId = slot.id,
                        localDate = baseDate.plusDays(dayOffset),
                        timeRange = slot.timeRange,
                        weight = weight,
                        dueAt = Instant.parse("2026-12-01T05:10:00Z").plusSeconds(dayOffset * 86_400),
                        status = CheckInStatus.NOTIFIED,
                        updatedAt = Instant.now(),
                    )
                checkInRepo.insertIdempotently(checkIn)
                checkInRepo.answerCheckIn(checkIn.id, answer)
            }

            createAndAnswer(0, weight = 1, Answer.ATTENDED) // +1 / +1
            createAndAnswer(1, weight = 2, Answer.PARTIAL) // +1 / +2
            createAndAnswer(2, weight = 1, Answer.ABSENT) // +0 / +1
            createAndAnswer(3, weight = 2, Answer.BUNKED) // +0 / +2
            createAndAnswer(4, weight = 1, Answer.CANCELLED) // +0 / +0
            createAndAnswer(5, weight = 2, Answer.HOLIDAY) // +0 / +0

            val countsMap = checkInRepo.observeSubjectCounts(semester.id).first()
            val singleCount = checkInRepo.observeSubjectCount(subject.id).first()
            assertEquals(AttendanceCount(attended = 12, total = 18), countsMap[subject.id])
            assertEquals(AttendanceCount(attended = 12, total = 18), singleCount)
        }

    @Test
    fun answerAndUndo_areAtomicWithEventInsertion() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Networks").subject
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = null,
                    localDate = LocalDate.of(2026, 12, 7),
                    timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(11, 40)),
                    weight = 2,
                    dueAt = Instant.parse("2026-12-07T06:10:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.now(),
                )
            checkInRepo.insertIdempotently(checkIn)

            val failingRepo =
                CheckInRepositoryImpl(
                    database = database,
                    checkInDao = database.checkInDao(),
                    attendanceEventDao = database.attendanceEventDao(),
                    onBeforeEventInsert = { throw IllegalStateException("Simulated crash before event insert") },
                )

            try {
                failingRepo.answerCheckIn(checkIn.id, Answer.PARTIAL)
                fail("Expected simulated crash")
            } catch (_: IllegalStateException) {
                // Expected.
            }

            val afterFailedAnswer = checkInRepo.getById(checkIn.id)!!
            assertNull(afterFailedAnswer.answer)
            assertEquals(0, afterFailedAnswer.attendedPeriods)
            assertEquals(1, afterFailedAnswer.version)
            assertTrue(eventRepo.getForCheckIn(checkIn.id).isEmpty())

            // Normal answer -> change -> undo sequence works and preserves audit trail.
            val answered = checkInRepo.answerCheckIn(checkIn.id, Answer.PARTIAL)
            assertEquals(Answer.PARTIAL, answered.answer)
            assertEquals(1, answered.attendedPeriods)

            val changed = checkInRepo.answerCheckIn(checkIn.id, Answer.ATTENDED)
            assertEquals(Answer.ATTENDED, changed.answer)
            assertEquals(2, changed.attendedPeriods)

            val undone = checkInRepo.undoCheckIn(checkIn.id)
            assertNull(undone.answer)
            assertEquals(0, undone.attendedPeriods)
            assertNull(undone.answeredAt)

            val events = eventRepo.getForCheckIn(checkIn.id)
            assertEquals(3, events.size)
            assertEquals(listOf(EventType.UNDONE, EventType.CHANGED, EventType.ANSWERED), events.map { it.eventType })
            assertEquals(
                AttendanceCount.ZERO,
                checkInRepo.observeSubjectCount(subject.id).first(),
            )
        }

    @Test
    fun attendanceEvents_interfaceAndDaoAreStrictlyAppendOnly() {
        val daoMethods = AttendanceEventDao::class.java.declaredMethods.toList()
        val repoMethods = AttendanceEventRepository::class.java.declaredMethods.toList()

        assertTrue(
            daoMethods.none { method ->
                method.name.startsWith("update") ||
                    method.name.startsWith("delete") ||
                    method.isAnnotationPresent(Update::class.java) ||
                    method.isAnnotationPresent(Delete::class.java)
            },
        )
        assertTrue(
            repoMethods.none { method ->
                method.name.startsWith("update") || method.name.startsWith("delete")
            },
        )
    }

    @Test
    fun softDelete_hidesSubjectAndSlots_whilePreservingHistoricalCheckInsAndEvents() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "DBMS", 3, 4).subject
            val slot =
                slotRepo.createSlot(
                    subjectId = subject.id,
                    weekday = 2,
                    timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(14, 50)),
                    weight = 1,
                )
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = slot.id,
                    localDate = LocalDate.of(2026, 12, 9),
                    timeRange = slot.timeRange,
                    weight = 1,
                    dueAt = Instant.parse("2026-12-09T09:20:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.now(),
                )
            checkInRepo.insertIdempotently(checkIn)
            checkInRepo.answerCheckIn(checkIn.id, Answer.ATTENDED)

            subjectRepo.archiveSubject(subject.id)

            assertTrue(subjectRepo.observeActiveSubjects(semester.id).first().isEmpty())
            assertTrue(slotRepo.observeActiveSlots().first().isEmpty())
            assertTrue(slotRepo.getSlotsForWeekday(2).isEmpty())

            // Historical check-in, audit event, and subject count remain preserved.
            val persistedCheckIn = checkInRepo.getById(checkIn.id)
            assertNotNull(persistedCheckIn)
            assertEquals(Answer.ATTENDED, persistedCheckIn?.answer)
            assertEquals(1, eventRepo.getForCheckIn(checkIn.id).size)
            assertEquals(AttendanceCount(attended = 4, total = 5), checkInRepo.observeSubjectCount(subject.id).first())
        }
}
