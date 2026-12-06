package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.schedule.TimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

class NotificationTextBuilderTest {
    @Test
    fun promptCopy_handlesOnePeriodTwoPeriodsLateAndSpecialCharacters() {
        val range = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50))
        val regular =
            NotificationTextBuilder.buildPromptText(
                subjectName = "C++ & Algorithms 100% <Lab>",
                timeRange = range,
                weight = 1,
                isLate = false,
            )
        assertTrue(regular.contains("C++ & Algorithms 100% <Lab> just ended (9:00 AM \u2013 9:50 AM). Did you attend?"))

        val twoPeriod =
            NotificationTextBuilder.buildPromptText(
                subjectName = "Physics Lab",
                timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                weight = 2,
                isLate = false,
            )
        assertTrue(twoPeriod.contains("Physics Lab just ended (2:00 PM \u2013 3:40 PM, counts as 2 periods)."))

        val late =
            NotificationTextBuilder.buildPromptText(
                subjectName = "Maths",
                timeRange = range,
                weight = 2,
                isLate = true,
            )
        assertEquals("\u23F0 Late check-in: Maths ended at 9:50 AM. Did you attend?", late)
    }

    @Test
    fun isCheckInLate_checksStrictTenMinuteThreshold() {
        val dueAt = Instant.parse("2026-12-07T04:20:00Z")
        assertFalse(NotificationTextBuilder.isCheckInLate(dueAt, dueAt.plusSeconds(600)))
        assertTrue(NotificationTextBuilder.isCheckInLate(dueAt, dueAt.plusMillis(600_001)))
    }

    @Test
    fun confirmationAndRejectionCopy_matchSpecTemplates() {
        val attendedOnTrack =
            NotificationTextBuilder.buildConfirmationText(
                subjectName = "Maths",
                answer = Answer.ATTENDED,
                count = AttendanceCount(attended = 19, total = 23),
                targetPercent = 75,
            )
        assertEquals(
            "\u2705 Recorded: Maths attended. Now 83% (19/23 periods). You can skip 2 more.",
            attendedOnTrack,
        )

        val absentBehind =
            NotificationTextBuilder.buildConfirmationText(
                subjectName = "Physics",
                answer = Answer.ABSENT,
                count = AttendanceCount(attended = 2, total = 4),
                targetPercent = 75,
            )
        assertEquals(
            "\u274C Recorded: Physics absent. Now 50% (2/4 periods). You need to attend 4 more to reach 75%.",
            absentBehind,
        )

        assertEquals(
            "That check-in was already answered as \u2705. Use Undo to change it.",
            NotificationTextBuilder.buildAlreadyAnsweredText(Answer.ATTENDED),
        )
        assertEquals(
            "That day is marked as a holiday, so there's nothing to record.",
            NotificationTextBuilder.buildHolidayRejectedText(),
        )
    }
}
