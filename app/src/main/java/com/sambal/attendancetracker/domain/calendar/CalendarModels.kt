package com.sambal.attendancetracker.domain.calendar

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class DayStatus {
    HOLIDAY,
    GREEN,
    RED,
    BLUE,
    GREY,
}

enum class HolidayEditability {
    ALLOWED,
    LOCKED_PAST,
    LOCKED_ANSWERED,
}

data class AnswerWindow(
    val start: LocalDate,
    val end: LocalDate,
) {
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
}

data class CalendarClassRecord(
    val checkInId: String? = null,
    val subjectName: String,
    val timeRange: TimeRange,
    val weight: Int,
    val answer: Answer?,
    val hasEnded: Boolean = true,
)

data class CalendarDayEvaluation(
    val status: DayStatus,
    val hasUnanswered: Boolean,
)

/**
 * Holiday edits are locked on past dates and on today once any class on today has a real answer.
 * Future dates and unanswered today rows stay editable.
 */
fun canEditHoliday(
    date: LocalDate,
    today: LocalDate,
    hasAnswerOnDate: Boolean,
): HolidayEditability =
    when {
        date.isBefore(today) -> HolidayEditability.LOCKED_PAST
        date == today && hasAnswerOnDate -> HolidayEditability.LOCKED_ANSWERED
        else -> HolidayEditability.ALLOWED
    }

/**
 * Users can answer or edit classes from Monday of last week through [today] (weeks start Monday).
 */
fun answerWindow(today: LocalDate): AnswerWindow {
    val thisWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return AnswerWindow(
        start = thisWeekMonday.minusWeeks(1),
        end = today,
    )
}

/**
 * Counts ended unanswered classes inside [window] excluding holidays (drives the Today calendar dot).
 */
fun countUnansweredInWindow(
    checkIns: List<CheckIn>,
    holidayDates: Set<LocalDate>,
    window: AnswerWindow,
    now: Instant,
): Int =
    checkIns.count { checkIn ->
        checkIn.localDate in window &&
            checkIn.localDate !in holidayDates &&
            !checkIn.dueAt.isAfter(now) &&
            checkIn.answer == null &&
            (checkIn.status == CheckInStatus.NOTIFIED || checkIn.status == CheckInStatus.MISSED)
    }

/**
 * Evaluates a calendar cell's visual status and unanswered dot following the exact precedence:
 * 1. Holiday -> HOLIDAY (no unanswered dot)
 * 2. Future date or no scheduled classes -> GREY (no unanswered dot)
 * 3. Answered classes determine GREEN (all attended), RED (all absent/bunked), or BLUE (mix or partial)
 * 4. Past/today with scheduled classes and none answered -> GREY + unanswered dot
 * 5. Partial answering -> color from rule 3 + unanswered dot
 */
fun evaluateCalendarDay(
    date: LocalDate,
    today: LocalDate,
    isHoliday: Boolean,
    classes: List<CalendarClassRecord>,
): CalendarDayEvaluation =
    when {
        isHoliday -> CalendarDayEvaluation(status = DayStatus.HOLIDAY, hasUnanswered = false)
        date.isAfter(today) || classes.isEmpty() ->
            CalendarDayEvaluation(status = DayStatus.GREY, hasUnanswered = false)
        else -> {
            val hasUnanswered = classes.any { it.answer == null }
            // Cancelled (and any stray holiday-answer rows) do not count as attended or absent.
            val countedAnswers =
                classes
                    .mapNotNull { it.answer }
                    .filter { it != Answer.CANCELLED && it != Answer.HOLIDAY }

            val status =
                when {
                    countedAnswers.isEmpty() -> DayStatus.GREY
                    countedAnswers.any { it == Answer.PARTIAL } -> DayStatus.BLUE
                    countedAnswers.all { it == Answer.ATTENDED } -> DayStatus.GREEN
                    countedAnswers.all { it == Answer.ABSENT || it == Answer.BUNKED } -> DayStatus.RED
                    else -> DayStatus.BLUE
                }

            CalendarDayEvaluation(status = status, hasUnanswered = hasUnanswered)
        }
    }
