package com.sambal.attendancetracker.domain.calendar

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class CalendarMonthRange(
    val startMonth: YearMonth,
    val endMonth: YearMonth,
) {
    init {
        require(!startMonth.isAfter(endMonth)) {
            "startMonth ($startMonth) must not be after endMonth ($endMonth)."
        }
    }

    val monthCount: Int
        get() = ChronoUnit.MONTHS.between(startMonth, endMonth).toInt() + 1

    fun monthAt(index: Int): YearMonth {
        require(index in 0 until monthCount) {
            "Month index $index out of range 0 until $monthCount."
        }
        return startMonth.plusMonths(index.toLong())
    }

    fun indexOf(month: YearMonth): Int = ChronoUnit.MONTHS.between(startMonth, clamp(month)).toInt()

    fun clamp(month: YearMonth): YearMonth =
        when {
            month.isBefore(startMonth) -> startMonth
            month.isAfter(endMonth) -> endMonth
            else -> month
        }

    fun canGoPrevious(month: YearMonth): Boolean = month.isAfter(startMonth)

    fun canGoNext(month: YearMonth): Boolean = month.isBefore(endMonth)
}

/**
 * Allowed calendar months run from the current semester's start month up to the month after [today].
 */
fun calendarMonthRange(
    semesterStartedOn: LocalDate?,
    today: LocalDate,
): CalendarMonthRange {
    val currentMonth = YearMonth.from(today)
    val maxMonth = currentMonth.plusMonths(1)
    val rawStartMonth = semesterStartedOn?.let(YearMonth::from) ?: currentMonth
    val minMonth = if (rawStartMonth.isAfter(maxMonth)) maxMonth else rawStartMonth
    return CalendarMonthRange(startMonth = minMonth, endMonth = maxMonth)
}
