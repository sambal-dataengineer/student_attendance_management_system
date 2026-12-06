package com.sambal.attendancetracker.domain.schedule

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class TimeFormatterTest {
    @Test
    fun formatTime12Hour_handlesMidnightNoonAndAmPm() {
        assertEquals("12:00 AM", TimeFormatter.formatTime12Hour(LocalTime.of(0, 0)))
        assertEquals("12:05 AM", TimeFormatter.formatTime12Hour(LocalTime.of(0, 5)))
        assertEquals("9:50 AM", TimeFormatter.formatTime12Hour(LocalTime.of(9, 50)))
        assertEquals("12:00 PM", TimeFormatter.formatTime12Hour(LocalTime.of(12, 0)))
        assertEquals("12:05 PM", TimeFormatter.formatTime12Hour(LocalTime.of(12, 5)))
        assertEquals("1:00 PM", TimeFormatter.formatTime12Hour(LocalTime.of(13, 0)))
        assertEquals("11:59 PM", TimeFormatter.formatTime12Hour(LocalTime.of(23, 59)))
    }

    @Test
    fun formatRange12Hour_usesEnDashBetweenTimes() {
        val morning = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50))
        val afternoon = TimeRange(LocalTime.of(11, 30), LocalTime.of(13, 10))

        assertEquals("9:00 AM \u2013 9:50 AM", TimeFormatter.formatRange12Hour(morning))
        assertEquals("11:30 AM \u2013 1:10 PM", TimeFormatter.formatRange12Hour(afternoon))
    }

    @Test
    fun appTime_convertsUtcMidnightBoundaryToIstWeekday() {
        // 2026-12-07T18:45:00Z is Monday in UTC, but 2026-12-08 00:15 IST (Tuesday, weekday=1).
        val nearMidnightUtc = Clock.fixed(Instant.parse("2026-12-07T18:45:00Z"), ZoneOffset.UTC)
        assertEquals(LocalDate.of(2026, 12, 8), nearMidnightUtc.currentAppDate())
        assertEquals(1, nearMidnightUtc.currentAppWeekday())

        val sunday = LocalDate.of(2026, 12, 6)
        val monday = LocalDate.of(2026, 12, 7)
        assertEquals(AppTime.SUNDAY, sunday.appWeekday())
        assertEquals(AppTime.MONDAY, monday.appWeekday())
    }
}
