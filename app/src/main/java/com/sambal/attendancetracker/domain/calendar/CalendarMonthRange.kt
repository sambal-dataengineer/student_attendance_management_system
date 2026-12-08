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

private const val MONTH_WINDOW_RADIUS = 6L

/**
 * Allowed calendar months run from max(semester start month, current month - 6)
 * up to current month + 6.
 */
fun calendarMonthRange(
    semesterStartedOn: LocalDate?,
    today: LocalDate,
): CalendarMonthRange {
    val currentMonth = YearMonth.from(today)
    val minAllowed = currentMonth.minusMonths(MONTH_WINDOW_RADIUS)
    val maxMonth = currentMonth.plusMonths(MONTH_WINDOW_RADIUS)
    val startMonth =
        if (semesterStartedOn != null) {
            maxOf(YearMonth.from(semesterStartedOn), minAllowed)
        } else {
            currentMonth
        }
    val clampedStart = if (startMonth.isAfter(maxMonth)) maxMonth else startMonth
    return CalendarMonthRange(startMonth = clampedStart, endMonth = maxMonth)
}
