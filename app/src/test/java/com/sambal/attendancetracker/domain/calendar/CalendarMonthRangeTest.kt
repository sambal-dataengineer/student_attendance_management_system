package com.sambal.attendancetracker.domain.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarMonthRangeTest {
    @Test
    fun rangeStartsAtSemesterMonthAndEndsAtNextMonthAfterToday() {
        val range =
            calendarMonthRange(
                semesterStartedOn = LocalDate.of(2026, 8, 17),
                today = LocalDate.of(2026, 12, 8),
            )

        assertEquals(YearMonth.of(2026, 8), range.startMonth)
        assertEquals(YearMonth.of(2027, 1), range.endMonth)
        assertEquals(6, range.monthCount)
        assertEquals(YearMonth.of(2026, 8), range.monthAt(0))
        assertEquals(YearMonth.of(2027, 1), range.monthAt(5))
    }

    @Test
    fun navigationFlagsStopAtBothEndsAndClampOutOfBounds() {
        val range =
            calendarMonthRange(
                semesterStartedOn = LocalDate.of(2026, 12, 1),
                today = LocalDate.of(2026, 12, 8),
            )

        assertEquals(2, range.monthCount)
        assertFalse(range.canGoPrevious(YearMonth.of(2026, 12)))
        assertTrue(range.canGoNext(YearMonth.of(2026, 12)))
        assertTrue(range.canGoPrevious(YearMonth.of(2027, 1)))
        assertFalse(range.canGoNext(YearMonth.of(2027, 1)))

        assertEquals(YearMonth.of(2026, 12), range.clamp(YearMonth.of(2026, 10)))
        assertEquals(YearMonth.of(2027, 1), range.clamp(YearMonth.of(2027, 5)))
        assertEquals(YearMonth.of(2026, 12), range.clamp(YearMonth.of(2026, 12)))
        assertEquals(0, range.indexOf(YearMonth.of(2026, 11)))
        assertEquals(1, range.indexOf(YearMonth.of(2027, 3)))
    }

    @Test
    fun nullSemesterStartsAtCurrentMonthAndFutureSemesterClampsToMaxMonth() {
        val today = LocalDate.of(2026, 12, 8)
        val noSemester = calendarMonthRange(semesterStartedOn = null, today = today)
        val futureSemester =
            calendarMonthRange(
                semesterStartedOn = LocalDate.of(2027, 6, 1),
                today = today,
            )

        assertEquals(YearMonth.of(2026, 12), noSemester.startMonth)
        assertEquals(YearMonth.of(2027, 1), noSemester.endMonth)
        assertEquals(YearMonth.of(2027, 1), futureSemester.startMonth)
        assertEquals(YearMonth.of(2027, 1), futureSemester.endMonth)
        assertEquals(1, futureSemester.monthCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidRangeThrows() {
        CalendarMonthRange(
            startMonth = YearMonth.of(2027, 2),
            endMonth = YearMonth.of(2027, 1),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun outOfRangeMonthAtThrows() {
        val range =
            CalendarMonthRange(
                startMonth = YearMonth.of(2026, 12),
                endMonth = YearMonth.of(2027, 1),
            )
        range.monthAt(2)
    }
}
