package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class AnswerUndoChangeTest {
    private val nowInstant: Instant = Instant.parse("2026-12-07T12:00:00Z")

    private lateinit var clock: MutableClock
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var answerCheckIn: AnswerCheckIn
    private lateinit var undoLastAnswer: UndoLastAnswer
    private lateinit var changeAnswer: ChangeAnswer

    @Before
    fun setUp() {
        clock = MutableClock(nowInstant)
        checkInRepository = FakeCheckInRepository()
        holidayRepository = FakeHolidayRepository()
        answerCheckIn = AnswerCheckIn(clock, checkInRepository, holidayRepository)
        undoLastAnswer = UndoLastAnswer(clock, checkInRepository)
        changeAnswer = ChangeAnswer(clock, checkInRepository, holidayRepository)
    }

    @Test
    fun answerCheckIn_allAnswerTypesProduceExpectedCounts_andPartialRequiresWeightTwo() =
        runTest {
            val w1 = awaitingCheckIn("c-w1", weight = 1)
            val w2 = awaitingCheckIn("c-w2", weight = 2)
            val cAbsent = awaitingCheckIn("c-abs", weight = 1)
            val cBunked = awaitingCheckIn("c-bunk", weight = 2)
            val cCancel = awaitingCheckIn("c-can", weight = 2)
            checkInRepository.checkInsFlow.value = listOf(w1, w2, cAbsent, cBunked, cCancel)

            // PARTIAL rejected on weight 1
            val invalidPartial = answerCheckIn("c-w1", Answer.PARTIAL, nowInstant)
            assertTrue(invalidPartial is AnswerCheckInResult.InvalidAnswer)

            assertTrue(answerCheckIn("c-w1", Answer.ATTENDED, nowInstant) is AnswerCheckInResult.Recorded)
            assertTrue(answerCheckIn("c-w2", Answer.PARTIAL, nowInstant) is AnswerCheckInResult.Recorded)
            assertTrue(answerCheckIn("c-abs", Answer.ABSENT, nowInstant) is AnswerCheckInResult.Recorded)
            assertTrue(answerCheckIn("c-bunk", Answer.BUNKED, nowInstant) is AnswerCheckInResult.Recorded)
            assertTrue(answerCheckIn("c-can", Answer.CANCELLED, nowInstant) is AnswerCheckInResult.Recorded)

            assertEquals(1, checkInRepository.getById("c-w1")?.attendedPeriods)
            assertEquals(1, checkInRepository.getById("c-w2")?.attendedPeriods)
            assertEquals(0, checkInRepository.getById("c-abs")?.attendedPeriods)
            assertEquals(0, checkInRepository.getById("c-bunk")?.attendedPeriods)
            assertEquals(0, checkInRepository.getById("c-can")?.attendedPeriods)

            // Subject total: w1(1/1) + w2(1/2) + abs(0/1) + bunk(0/2) + cancel(0/0) = 2/6
            assertEquals(
                AttendanceCount(attended = 2, total = 6),
                checkInRepository.observeSubjectCount("s1").first(),
            )
        }

    @Test
    fun answerCheckIn_e10_sameAnswerIsNoOp_differentAnswerRejected() =
        runTest {
            checkInRepository.checkInsFlow.value = listOf(awaitingCheckIn("c1", weight = 1))

            assertTrue(answerCheckIn("c1", Answer.ATTENDED, nowInstant) is AnswerCheckInResult.Recorded)
            assertEquals(1, checkInRepository.getForCheckIn("c1").size)

            // Same answer again -> no-op, no extra event
            val sameResult = answerCheckIn("c1", Answer.ATTENDED, nowInstant.plusSeconds(5))
            assertTrue(sameResult is AnswerCheckInResult.AlreadySame)
            assertEquals(1, checkInRepository.getForCheckIn("c1").size)

            // Different answer -> rejected with stale message
            val diffResult = answerCheckIn("c1", Answer.ABSENT, nowInstant.plusSeconds(10))
            assertEquals(
                AnswerCheckInResult.AlreadyDifferent(
                    existingAnswer = Answer.ATTENDED,
                    message = "That check-in was already answered as \u2705. Use Undo to change it.",
                ),
                diffResult,
            )
            assertEquals(1, checkInRepository.getForCheckIn("c1").size)
        }

    @Test
    fun answerCheckIn_e14_holidayDateRejected() =
        runTest {
            val holidayDate = LocalDate.of(2026, 12, 7)
            checkInRepository.checkInsFlow.value = listOf(awaitingCheckIn("c1", localDate = holidayDate))
            holidayRepository.addHoliday(holidayDate)

            val result = answerCheckIn("c1", Answer.ATTENDED, nowInstant)

            assertEquals(
                AnswerCheckInResult.RejectedHoliday(
                    "That day is marked as a holiday, so there's nothing to record.",
                ),
                result,
            )
            assertNull(checkInRepository.getById("c1")?.answer)
            assertTrue(checkInRepository.getForCheckIn("c1").isEmpty())
        }

    @Test
    fun undoLastAnswer_e21_isRepeatableNewestFirst_revertsPartial_andRespectsSevenDayLimit() =
        runTest {
            val cOld = awaitingCheckIn("c-old", weight = 1)
            val cFirst = awaitingCheckIn("c-first", weight = 2)
            val cSecond = awaitingCheckIn("c-second", weight = 1)
            checkInRepository.checkInsFlow.value = listOf(cOld, cFirst, cSecond)

            // Answered 8 days ago -> outside 7-day undo window
            answerCheckIn("c-old", Answer.ATTENDED, nowInstant.minusSeconds(8L * 86_400L))
            // Answered recently: cFirst (PARTIAL), then cSecond (ATTENDED)
            answerCheckIn("c-first", Answer.PARTIAL, nowInstant.minusSeconds(120))
            answerCheckIn("c-second", Answer.ATTENDED, nowInstant.minusSeconds(60))

            // 1st Undo -> reverts cSecond (newest)
            val firstUndo = undoLastAnswer(nowInstant)
            assertTrue(firstUndo is UndoResult.Undone)
            assertEquals("c-second", (firstUndo as UndoResult.Undone).checkIn.id)
            assertNull(checkInRepository.getById("c-second")?.answer)
            assertEquals(CheckInStatus.NOTIFIED, checkInRepository.getById("c-second")?.status)

            // 2nd Undo -> reverts cFirst (PARTIAL reverts whole record: answer null, attended 0)
            val secondUndo = undoLastAnswer(nowInstant)
            assertTrue(secondUndo is UndoResult.Undone)
            assertEquals("c-first", (secondUndo as UndoResult.Undone).checkIn.id)
            assertNull(checkInRepository.getById("c-first")?.answer)
            assertEquals(0, checkInRepository.getById("c-first")?.attendedPeriods)
            assertEquals(EventType.UNDONE, checkInRepository.getForCheckIn("c-first").first().eventType)

            // 3rd Undo -> c-old is 8 days old (> 7 days) -> Nothing to undo
            val thirdUndo = undoLastAnswer(nowInstant)
            assertEquals(UndoResult.NothingToUndo("Nothing to undo"), thirdUndo)
            assertEquals(Answer.ATTENDED, checkInRepository.getById("c-old")?.answer)
        }

    @Test
    fun changeAnswer_e7_writesChangedEvent_andFollowsSameValidation() =
        runTest {
            checkInRepository.checkInsFlow.value =
                listOf(
                    awaitingCheckIn("c1", weight = 2),
                    awaitingCheckIn("c-hol", weight = 1, localDate = LocalDate.of(2026, 12, 8)),
                )
            answerCheckIn("c1", Answer.ATTENDED, nowInstant)
            answerCheckIn("c-hol", Answer.ATTENDED, nowInstant)
            holidayRepository.addHoliday(LocalDate.of(2026, 12, 8))

            // Same answer -> Unchanged, no new event
            assertTrue(changeAnswer("c1", Answer.ATTENDED, nowInstant.plusSeconds(10)) is ChangeAnswerResult.Unchanged)
            assertEquals(1, checkInRepository.getForCheckIn("c1").size)

            // Different answer -> Changed event written
            val changed = changeAnswer("c1", Answer.PARTIAL, nowInstant.plusSeconds(20))
            assertTrue(changed is ChangeAnswerResult.Changed)
            assertEquals(1, (changed as ChangeAnswerResult.Changed).checkIn.attendedPeriods)
            val events = checkInRepository.getForCheckIn("c1")
            assertEquals(2, events.size)
            assertEquals(EventType.CHANGED, events.first().eventType)
            assertEquals(Answer.ATTENDED, events.first().oldAnswer)
            assertEquals(Answer.PARTIAL, events.first().newAnswer)

            // Holiday day -> RejectedHoliday
            val holidayChange = changeAnswer("c-hol", Answer.ABSENT, nowInstant.plusSeconds(30))
            assertEquals(
                ChangeAnswerResult.RejectedHoliday(
                    "That day is marked as a holiday, so there's nothing to record.",
                ),
                holidayChange,
            )
        }

    @Test
    fun observePendingCheckIns_respectsAnswerWindowStartAndDueAt() =
        runTest {
            // Today is Tue 2026-12-08 11:30 IST -> window is Mon 2026-11-30..Tue 2026-12-08.
            val tuesdayNow = Instant.parse("2026-12-08T06:00:00Z")
            val oldBeforeWindow =
                awaitingCheckIn("c-old", localDate = LocalDate.of(2026, 11, 29)).copy(
                    dueAt = Instant.parse("2026-11-29T05:00:00Z"),
                )
            val mondayWindowStart =
                awaitingCheckIn("c-start", localDate = LocalDate.of(2026, 11, 30)).copy(
                    dueAt = Instant.parse("2026-11-30T05:00:00Z"),
                )
            val futureDueToday =
                awaitingCheckIn("c-future", localDate = LocalDate.of(2026, 12, 8)).copy(
                    dueAt = tuesdayNow.plusSeconds(60),
                )
            checkInRepository.checkInsFlow.value = listOf(oldBeforeWindow, mondayWindowStart, futureDueToday)

            val pending = ObservePendingCheckIns(checkInRepository)(tuesdayNow).first()
            assertEquals(listOf("c-start"), pending.map { it.id })
        }

    private fun awaitingCheckIn(
        id: String,
        weight: Int = 1,
        localDate: LocalDate = LocalDate.of(2026, 12, 7),
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = "s1",
            slotId = "slot-$id",
            localDate = localDate,
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = weight,
            dueAt = nowInstant.minusSeconds(300),
            status = CheckInStatus.NOTIFIED,
            updatedAt = nowInstant.minusSeconds(300),
        )
}
