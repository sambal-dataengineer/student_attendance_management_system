package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSubject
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

class CheckInActionProcessorTest {
    private val dueInstant = Instant.parse("2026-12-07T04:20:00Z")
    private val nowInstant = Instant.parse("2026-12-07T04:25:00Z")

    private lateinit var clock: MutableClock
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var notifier: FakeActionNotifier
    private lateinit var processor: CheckInActionProcessor

    @Before
    fun setUp() {
        clock = MutableClock(nowInstant)
        subjectRepository = FakeSubjectRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository).apply { clockNow = nowInstant }
        holidayRepository = FakeHolidayRepository()
        settingsRepository = FakeSettingsRepository(AppSettings(targetPercent = 75, setupState = SetupState.ACTIVE))
        notifier = FakeActionNotifier()

        processor =
            CheckInActionProcessor(
                clock = clock,
                answerCheckIn = AnswerCheckIn(clock, checkInRepository, holidayRepository),
                undoLastAnswer = UndoLastAnswer(clock, checkInRepository),
                checkInRepository = checkInRepository,
                subjectRepository = subjectRepository,
                settingsRepository = settingsRepository,
                notifier = notifier,
            )
    }

    @Test
    fun attendedAndAbsentActions_updateDbPostConfirmationWithUndo_andUndoRestoresPrompt() =
        runTest {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths", openingAttended = 18, openingTotal = 22))
            checkInRepository.checkInsFlow.value = listOf(sampleCheckIn("ci-1", "s1"))

            processor.handleAnswerAction("ci-1", Answer.ATTENDED)

            val answered = checkInRepository.getById("ci-1")!!
            assertEquals(Answer.ATTENDED, answered.answer)
            assertEquals(1, answered.attendedPeriods)
            assertEquals(1, notifier.confirmations.size)
            assertTrue(notifier.confirmations.last().includeUndoAction)
            assertTrue(
                notifier.confirmations
                    .last()
                    .text
                    .contains("Now 83% (19/23 periods)."),
            )

            // Repeating the same tap must not double-count.
            processor.handleAnswerAction("ci-1", Answer.ATTENDED)
            assertEquals(1, checkInRepository.getForCheckIn("ci-1").size)

            // Tapping Absent after Attended shows already-answered notice without Undo.
            processor.handleAnswerAction("ci-1", Answer.ABSENT)
            assertEquals(Answer.ATTENDED, checkInRepository.getById("ci-1")!!.answer)
            assertFalse(notifier.confirmations.last().includeUndoAction)
            assertTrue(
                notifier.confirmations
                    .last()
                    .text
                    .contains("already answered"),
            )

            // Tapping Undo reverts DB and restores original prompt.
            processor.handleUndoAction("ci-1")
            val undone = checkInRepository.getById("ci-1")!!
            assertNull(undone.answer)
            assertEquals(EventType.UNDONE, checkInRepository.getForCheckIn("ci-1").first().eventType)
            assertEquals(listOf("ci-1"), notifier.restoredIds)
        }

    @Test
    fun holidayRejected_postsNonUndoNotice_andUnknownUndoCancelsNotification() =
        runTest {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths"))
            checkInRepository.checkInsFlow.value = listOf(sampleCheckIn("ci-1", "s1"))
            holidayRepository.addHoliday(LocalDate.of(2026, 12, 7))

            processor.handleAnswerAction("ci-1", Answer.ATTENDED)
            assertFalse(notifier.confirmations.last().includeUndoAction)
            assertTrue(
                notifier.confirmations
                    .last()
                    .text
                    .contains("holiday"),
            )

            processor.handleUndoAction("ci-missing")
            assertEquals(listOf("ci-missing"), notifier.cancelledIds)
        }

    private fun sampleCheckIn(
        id: String,
        subjectId: String,
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = subjectId,
            slotId = "slot-1",
            localDate = LocalDate.of(2026, 12, 7),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 1,
            dueAt = dueInstant,
            status = CheckInStatus.NOTIFIED,
            updatedAt = dueInstant,
        )

    private class FakeActionNotifier : CheckInNotifier {
        data class ConfirmationCall(
            val checkInId: String,
            val text: String,
            val includeUndoAction: Boolean,
        )

        val confirmations = mutableListOf<ConfirmationCall>()
        val restoredIds = mutableListOf<String>()
        val cancelledIds = mutableListOf<String>()

        override fun currentCopyTemplates(): NotificationCopyTemplates = NotificationCopyTemplates()

        override fun postCheckInPrompt(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
        ): Boolean = true

        override fun restoreAwaitingPrompt(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
        ) {
            restoredIds.add(checkIn.id)
        }

        override fun postQuietConfirmation(
            checkInId: String,
            confirmationText: String,
            includeUndoAction: Boolean,
        ) {
            confirmations.add(ConfirmationCall(checkInId, confirmationText, includeUndoAction))
        }

        override fun cancelForCheckIn(checkInId: String) {
            cancelledIds.add(checkInId)
        }
    }
}
