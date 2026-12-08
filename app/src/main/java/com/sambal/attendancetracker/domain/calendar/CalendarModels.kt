package com.sambal.attendancetracker.domain.calendar

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.LocalDate

enum class DayStatus {
    HOLIDAY,
    GREEN,
    RED,
    BLUE,
    GREY,
}

data class CalendarClassRecord(
    val subjectName: String,
    val timeRange: TimeRange,
    val weight: Int,
    val answer: Answer?,
)

data class CalendarDayEvaluation(
    val status: DayStatus,
    val hasUnanswered: Boolean,
)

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
