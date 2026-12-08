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
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.repository.AttendanceEventRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.domain.usecase.UndoResult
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
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class CheckInAndEventPersistenceTest {
    private lateinit var database: AttendanceDatabase
    private lateinit var settingsRepo: SettingsRepositoryImpl
    private lateinit var semesterRepo: SemesterRepositoryImpl
    private lateinit var subjectRepo: SubjectRepositoryImpl
    private lateinit var slotRepo: SlotRepositoryImpl
    private lateinit var checkInRepo: CheckInRepositoryImpl
    private lateinit var eventRepo: AttendanceEventRepositoryImpl
    private lateinit var holidayRepo: HolidayRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AttendanceDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        settingsRepo = SettingsRepositoryImpl(database, database.settingsDao())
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
        holidayRepo = HolidayRepositoryImpl(database, database.holidayDao())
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
                checkInRepo.answerCheckIn(
                    checkInId = first.id,
                    answer = Answer.PARTIAL,
                    answeredAt = Instant.parse("2026-12-07T04:25:00Z"),
                )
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
                checkInRepo.answerCheckIn(
                    checkInId = checkIn.id,
                    answer = answer,
                    answeredAt = Instant.parse("2026-12-01T05:15:00Z").plusSeconds(dayOffset * 86_400),
                )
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
                failingRepo.answerCheckIn(
                    checkInId = checkIn.id,
                    answer = Answer.PARTIAL,
                    answeredAt = Instant.parse("2026-12-07T06:15:00Z"),
                )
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
            val answered =
                checkInRepo.answerCheckIn(
                    checkInId = checkIn.id,
                    answer = Answer.PARTIAL,
                    answeredAt = Instant.parse("2026-12-07T06:16:00Z"),
                )
            assertEquals(Answer.PARTIAL, answered.answer)
            assertEquals(1, answered.attendedPeriods)

            val changed =
                checkInRepo.answerCheckIn(
                    checkInId = checkIn.id,
                    answer = Answer.ATTENDED,
                    answeredAt = Instant.parse("2026-12-07T06:17:00Z"),
                )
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
            checkInRepo.answerCheckIn(
                checkInId = checkIn.id,
                answer = Answer.ATTENDED,
                answeredAt = Instant.parse("2026-12-09T09:25:00Z"),
            )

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

    @Test
    fun subjectCountsQuery_openingBalance18Of22_andEmptySubject_matchDomainMath() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val maths = subjectRepo.createSubject(semester.id, "Maths 18/22", 18, 22).subject

            insertAndAnswerCheckIn(maths.id, dayOffset = 0, weight = 1, answer = Answer.ATTENDED) // +1 / +1
            insertAndAnswerCheckIn(maths.id, dayOffset = 1, weight = 2, answer = Answer.PARTIAL) // +1 / +2
            insertAndAnswerCheckIn(maths.id, dayOffset = 2, weight = 1, answer = Answer.ABSENT) // +0 / +1
            insertAndAnswerCheckIn(maths.id, dayOffset = 3, weight = 2, answer = Answer.BUNKED) // +0 / +2
            insertAndAnswerCheckIn(maths.id, dayOffset = 4, weight = 1, answer = Answer.CANCELLED) // +0 / +0
            insertAndAnswerCheckIn(maths.id, dayOffset = 5, weight = 1, answer = Answer.HOLIDAY) // +0 / +0

            val count = checkInRepo.observeSubjectCount(maths.id).first()!!
            // A = 18 + 1 + 1 = 20; T = 22 + 1 + 2 + 1 + 2 = 28 (cancelled and holiday add 0).
            assertEquals(AttendanceCount(attended = 20, total = 28), count)

            // Target 75%: 100*20 = 2000 < 75*28 = 2100 -> Behind.
            // classesNeeded = ceil((0.75 * 28 - 20) / (1 - 0.75)) = ceil(1 / 0.25) = 4 (3T - 4A = 84 - 80 = 4).
            assertEquals(
                TargetStatus.Behind(classesNeeded = 4),
                AttendanceMath.targetStatus(count = count, targetPercent = 75),
            )

            // Subject with no check-ins and no opening balance returns AttendanceCount.ZERO -> NoData.
            val emptySubject = subjectRepo.createSubject(semester.id, "Empty Subject").subject
            val emptyCount = checkInRepo.observeSubjectCount(emptySubject.id).first()!!
            val countsMap = checkInRepo.observeSubjectCounts(semester.id).first()
            assertEquals(AttendanceCount.ZERO, emptyCount)
            assertEquals(AttendanceCount.ZERO, countsMap[emptySubject.id])
            assertEquals(TargetStatus.NoData, AttendanceMath.targetStatus(count = emptyCount, targetPercent = 75))
        }

    private suspend fun insertAndAnswerCheckIn(
        subjectId: String,
        dayOffset: Long,
        weight: Int,
        answer: Answer,
    ) {
        val baseDate = LocalDate.of(2026, 12, 1)
        val endHour = if (weight == 2) 10 else 9
        val endMinute = if (weight == 2) 40 else 50
        val slot =
            slotRepo.createSlot(
                subjectId = subjectId,
                weekday = dayOffset.toInt() % 7,
                timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(endHour, endMinute)),
                weight = weight,
            )
        val checkIn =
            CheckIn(
                id = UUID.randomUUID().toString(),
                subjectId = subjectId,
                slotId = slot.id,
                localDate = baseDate.plusDays(dayOffset),
                timeRange = slot.timeRange,
                weight = weight,
                dueAt = Instant.parse("2026-12-01T05:10:00Z").plusSeconds(dayOffset * 86_400),
                status = CheckInStatus.NOTIFIED,
                updatedAt = Instant.now(),
            )
        checkInRepo.insertIdempotently(checkIn)
        checkInRepo.answerCheckIn(
            checkInId = checkIn.id,
            answer = answer,
            answeredAt = Instant.parse("2026-12-01T05:15:00Z").plusSeconds(dayOffset * 86_400),
        )
    }

    @Test
    fun e21RoundTrip_answerChangeUndo_restoresOriginalAAndTAndAppendsImmutableEvents() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Lab", 18, 22).subject
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = null,
                    localDate = LocalDate.of(2026, 12, 7),
                    timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                    weight = 2,
                    dueAt = Instant.parse("2026-12-07T10:10:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.parse("2026-12-07T10:10:00Z"),
                )
            assertTrue(checkInRepo.insertIdempotently(checkIn))

            val initialCount = checkInRepo.observeSubjectCount(subject.id).first()!!
            assertEquals(AttendanceCount(18, 22), initialCount)

            val clock = Clock.fixed(Instant.parse("2026-12-07T10:15:00Z"), ZoneOffset.UTC)
            val answerUseCase = AnswerCheckIn(clock, checkInRepo, holidayRepo)
            val changeUseCase = ChangeAnswer(clock, checkInRepo, holidayRepo)
            val undoUseCase = UndoLastAnswer(clock, checkInRepo)

            assertTrue(answerUseCase(checkIn.id, Answer.PARTIAL) is AnswerCheckInResult.Recorded)
            assertEquals(AttendanceCount(19, 24), checkInRepo.observeSubjectCount(subject.id).first())

            changeUseCase(checkIn.id, Answer.ATTENDED)
            assertEquals(AttendanceCount(20, 24), checkInRepo.observeSubjectCount(subject.id).first())

            assertTrue(undoUseCase() is UndoResult.Undone)
            assertEquals(initialCount, checkInRepo.observeSubjectCount(subject.id).first())
            val reverted = checkInRepo.getById(checkIn.id)!!
            assertNull(reverted.answer)
            assertEquals(0, reverted.attendedPeriods)
            assertNull(reverted.answeredAt)

            val events = eventRepo.getForCheckIn(checkIn.id)
            assertEquals(
                listOf(EventType.UNDONE, EventType.CHANGED, EventType.ANSWERED),
                events.map { it.eventType },
            )
        }

    @Test
    fun e10_twoQuickIdenticalAnswers_produceSingleEvent_andDifferentAnswerIsRejected() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Maths").subject
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = null,
                    localDate = LocalDate.of(2026, 12, 7),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = Instant.parse("2026-12-07T04:20:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.parse("2026-12-07T04:20:00Z"),
                )
            assertTrue(checkInRepo.insertIdempotently(checkIn))

            val clock = Clock.fixed(Instant.parse("2026-12-07T04:25:00Z"), ZoneOffset.UTC)
            val answerUseCase = AnswerCheckIn(clock, checkInRepo, holidayRepo)

            assertTrue(answerUseCase(checkIn.id, Answer.ATTENDED) is AnswerCheckInResult.Recorded)
            assertTrue(answerUseCase(checkIn.id, Answer.ATTENDED) is AnswerCheckInResult.AlreadySame)

            val staleDifferent = answerUseCase(checkIn.id, Answer.ABSENT)
            assertTrue(staleDifferent is AnswerCheckInResult.AlreadyDifferent)
            assertEquals(1, eventRepo.getForCheckIn(checkIn.id).size)
        }

    @Test
    fun e1_checkInBeforeAnswerWindow_isNotPendingAndChangesNoCounts() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "OS").subject
            val now = Instant.parse("2026-12-10T06:00:00Z")
            // At 2026-12-10 (Thu), answerWindow starts Mon 2026-11-30; 2026-11-29 is outside the window.
            val oldCheckIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = null,
                    localDate = LocalDate.of(2026, 11, 29),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = now.minusSeconds(11L * 86_400L),
                    status = CheckInStatus.MISSED,
                    updatedAt = now.minusSeconds(11L * 86_400L),
                )
            assertTrue(checkInRepo.insertIdempotently(oldCheckIn))

            val pending = ObservePendingCheckIns(checkInRepo)(now).first()
            assertTrue(pending.none { it.id == oldCheckIn.id })
            assertEquals(AttendanceCount.ZERO, checkInRepo.observeSubjectCount(subject.id).first())
        }

    @Test
    fun e11AndHoliday_againstRealDatabase() =
        runTest {
            settingsRepo.updateSetupProgress(SetupState.ACTIVE, 0)
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Physics").subject

            val monday = LocalDate.of(2026, 12, 7)
            val tenAmIst = monday.atTime(10, 0).atZone(AppTime.ZONE_ID).toInstant()
            val elevenAmIst = monday.atTime(11, 0).atZone(AppTime.ZONE_ID).toInstant()

            // E11: slot created at 10:00 AM for 9:00-9:50 AM class must NOT be materialized at 11:00 AM.
            val retroactiveSlotRepo =
                SlotRepositoryImpl(
                    database = database,
                    slotDao = database.slotDao(),
                    subjectDao = database.subjectDao(),
                    clock = Clock.fixed(tenAmIst, ZoneOffset.UTC),
                )
            retroactiveSlotRepo.createSlot(
                subjectId = subject.id,
                weekday = AppTime.MONDAY,
                timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                weight = 1,
            )

            val ensureUseCase =
                EnsureCheckIns(
                    clock = Clock.fixed(elevenAmIst, ZoneOffset.UTC),
                    settingsRepository = settingsRepo,
                    semesterRepository = semesterRepo,
                    subjectRepository = subjectRepo,
                    slotRepository = retroactiveSlotRepo,
                    holidayRepository = holidayRepo,
                    checkInRepository = checkInRepo,
                )
            assertEquals(0, ensureUseCase(elevenAmIst))

            // Holiday: earlier slot on a holiday date is skipped.
            val sevenAmIst = monday.atTime(7, 0).atZone(AppTime.ZONE_ID).toInstant()
            val earlierSlotRepo =
                SlotRepositoryImpl(
                    database = database,
                    slotDao = database.slotDao(),
                    subjectDao = database.subjectDao(),
                    clock = Clock.fixed(sevenAmIst, ZoneOffset.UTC),
                )
            earlierSlotRepo.createSlot(
                subjectId = subject.id,
                weekday = AppTime.MONDAY,
                timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(10, 50)),
                weight = 1,
            )
            holidayRepo.addHoliday(monday)

            assertEquals(0, ensureUseCase(elevenAmIst))
            assertTrue(checkInRepo.observeForDate(monday).first().isEmpty())
        }
}
