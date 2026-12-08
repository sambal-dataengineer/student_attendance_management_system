package com.sambal.attendancetracker.domain.calendar

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CalendarEvaluationTest {
    private val today = LocalDate.of(2026, 12, 8)
    private val pastDate = LocalDate.of(2026, 12, 4)
    private val futureDate = LocalDate.of(2026, 12, 12)
    private val slotTime = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50))

    @Test
    fun holidayWinsOverPastClassesAndAnswers() {
        val result =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = true,
                classes =
                    listOf(
                        record(Answer.ATTENDED),
                        record(null),
                    ),
            )

        assertEquals(DayStatus.HOLIDAY, result.status)
        assertFalse(result.hasUnanswered)
    }

    @Test
    fun futureDateIsGreyWithoutDotEvenWithClasses() {
        val result =
            evaluateCalendarDay(
                date = futureDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(null)),
            )

        assertEquals(DayStatus.GREY, result.status)
        assertFalse(result.hasUnanswered)
    }

    @Test
    fun dayWithNoClassesIsGreyWithoutDot() {
        val result =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = emptyList(),
            )

        assertEquals(DayStatus.GREY, result.status)
        assertFalse(result.hasUnanswered)
    }

    @Test
    fun allAnsweredAttendedIsGreenWithoutDot() {
        val result =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ATTENDED), record(Answer.ATTENDED)),
            )

        assertEquals(DayStatus.GREEN, result.status)
        assertFalse(result.hasUnanswered)
    }

    @Test
    fun allAnsweredAbsentOrBunkedIsRedWithoutDot() {
        val result =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ABSENT), record(Answer.BUNKED)),
            )

        assertEquals(DayStatus.RED, result.status)
        assertFalse(result.hasUnanswered)
    }

    @Test
    fun mixedAttendedAndAbsentIsBlueWithoutDot() {
        val result =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ATTENDED), record(Answer.ABSENT)),
            )

        assertEquals(DayStatus.BLUE, result.status)
        assertFalse(result.hasUnanswered)
    }

    @Test
    fun weightTwoPartialIsBlue() {
        val onlyPartial =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.PARTIAL, weight = 2)),
            )
        val attendedAndPartial =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ATTENDED), record(Answer.PARTIAL, weight = 2)),
            )

        assertEquals(DayStatus.BLUE, onlyPartial.status)
        assertEquals(DayStatus.BLUE, attendedAndPartial.status)
    }

    @Test
    fun pastOrTodayWithNoAnsweredClassesIsGreyWithDot() {
        val pastUnanswered =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(null), record(null)),
            )
        val todayUnanswered =
            evaluateCalendarDay(
                date = today,
                today = today,
                isHoliday = false,
                classes = listOf(record(null)),
            )

        assertEquals(DayStatus.GREY, pastUnanswered.status)
        assertTrue(pastUnanswered.hasUnanswered)
        assertEquals(DayStatus.GREY, todayUnanswered.status)
        assertTrue(todayUnanswered.hasUnanswered)
    }

    @Test
    fun someAnsweredAndSomeUnansweredKeepsAnsweredColorAndSetsDot() {
        val greenWithDot =
            evaluateCalendarDay(
                date = today,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ATTENDED), record(null)),
            )
        val redWithDot =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ABSENT), record(null)),
            )
        val blueWithDot =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ATTENDED), record(Answer.BUNKED), record(null)),
            )

        assertEquals(DayStatus.GREEN, greenWithDot.status)
        assertTrue(greenWithDot.hasUnanswered)
        assertEquals(DayStatus.RED, redWithDot.status)
        assertTrue(redWithDot.hasUnanswered)
        assertEquals(DayStatus.BLUE, blueWithDot.status)
        assertTrue(blueWithDot.hasUnanswered)
    }

    @Test
    fun cancelledClassesDoNotOverrideAttendedOrForceColorWhenAlone() {
        val attendedWithCancelled =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.ATTENDED), record(Answer.CANCELLED)),
            )
        val onlyCancelled =
            evaluateCalendarDay(
                date = pastDate,
                today = today,
                isHoliday = false,
                classes = listOf(record(Answer.CANCELLED), record(Answer.HOLIDAY)),
            )

        assertEquals(DayStatus.GREEN, attendedWithCancelled.status)
        assertFalse(attendedWithCancelled.hasUnanswered)
        assertEquals(DayStatus.GREY, onlyCancelled.status)
        assertFalse(onlyCancelled.hasUnanswered)
    }

    @Test
    fun canEditHoliday_enforcesPastTodayAndFutureRules() {
        assertEquals(
            HolidayEditability.LOCKED_PAST,
            canEditHoliday(date = pastDate, today = today, hasAnswerOnDate = false),
        )
        assertEquals(
            HolidayEditability.LOCKED_PAST,
            canEditHoliday(date = pastDate, today = today, hasAnswerOnDate = true),
        )
        assertEquals(
            HolidayEditability.ALLOWED,
            canEditHoliday(date = today, today = today, hasAnswerOnDate = false),
        )
        assertEquals(
            HolidayEditability.LOCKED_ANSWERED,
            canEditHoliday(date = today, today = today, hasAnswerOnDate = true),
        )
        assertEquals(
            HolidayEditability.ALLOWED,
            canEditHoliday(date = futureDate, today = today, hasAnswerOnDate = true),
        )
    }

    @Test
    fun answerWindow_startsMondayOfLastWeekAndEndsTodayAcrossBoundaries() {
        // Monday 2026-12-07 -> Monday 2026-11-30..2026-12-07
        assertEquals(
            AnswerWindow(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 7)),
            answerWindow(LocalDate.of(2026, 12, 7)),
        )
        // Tuesday 2026-12-08 -> Monday 2026-11-30..2026-12-08
        val tuesdayWindow = answerWindow(LocalDate.of(2026, 12, 8))
        assertEquals(AnswerWindow(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 8)), tuesdayWindow)
        assertTrue(LocalDate.of(2026, 11, 30) in tuesdayWindow)
        assertTrue(LocalDate.of(2026, 12, 8) in tuesdayWindow)
        assertFalse(LocalDate.of(2026, 11, 29) in tuesdayWindow)
        assertFalse(LocalDate.of(2026, 12, 9) in tuesdayWindow)

        // Sunday 2026-12-13 -> still starts 2026-11-30
        assertEquals(
            AnswerWindow(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 13)),
            answerWindow(LocalDate.of(2026, 12, 13)),
        )
        // Year boundary: Wednesday 2027-01-06 -> starts Monday 2026-12-28
        assertEquals(
            AnswerWindow(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 6)),
            answerWindow(LocalDate.of(2027, 1, 6)),
        )
    }

    @Test
    fun countUnansweredInWindow_countsOnlyEndedUnansweredNonHolidaysInWindow() {
        val window = answerWindow(today)
        val now = today.atTime(12, 0).atZone(AppTime.ZONE_ID).toInstant()
        val holiday = LocalDate.of(2026, 12, 3)

        fun ci(
            id: String,
            date: LocalDate,
            dueAt: java.time.Instant = now.minusSeconds(60),
            answer: Answer? = null,
            status: CheckInStatus = CheckInStatus.NOTIFIED,
        ): CheckIn =
            CheckIn(
                id = id,
                subjectId = "s1",
                slotId = "sl-$id",
                localDate = date,
                timeRange = slotTime,
                weight = 1,
                dueAt = dueAt,
                status = status,
                answer = answer,
                updatedAt = now,
            )

        val checkIns =
            listOf(
                ci("counted-notified", LocalDate.of(2026, 11, 30), status = CheckInStatus.NOTIFIED),
                ci("counted-missed", today, dueAt = now, status = CheckInStatus.MISSED),
                ci("excluded-too-old", LocalDate.of(2026, 11, 29)),
                ci("excluded-holiday", holiday),
                ci("excluded-answered", LocalDate.of(2026, 12, 4), answer = Answer.ATTENDED),
                ci("excluded-future-due", today, dueAt = now.plusSeconds(60)),
                ci("excluded-scheduled", LocalDate.of(2026, 12, 7), status = CheckInStatus.SCHEDULED),
            )

        assertEquals(2, countUnansweredInWindow(checkIns, setOf(holiday), window, now))
    }

    private fun record(
        answer: Answer?,
        weight: Int = 1,
    ): CalendarClassRecord =
        CalendarClassRecord(
            subjectName = "Maths",
            timeRange = slotTime,
            weight = weight,
            answer = answer,
        )
}
