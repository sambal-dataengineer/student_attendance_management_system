package com.sambal.attendancetracker.debugdemo

import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.calendar.CalendarClassRecord
import com.sambal.attendancetracker.domain.calendar.DayStatus
import com.sambal.attendancetracker.domain.calendar.evaluateCalendarDay
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.schedule.AppTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

class DemoPortalFixtureTest {
    private val dataset = DemoPortalFixture.buildDataset()

    @Test
    fun buildDataset_matchesEveryPortalSubjectAndOverallCounts() {
        val expectedCounts =
            mapOf(
                DemoPortalFixture.SUBJECT_APTITUDE to AttendanceCount(0, 0),
                DemoPortalFixture.SUBJECT_GRAPH_THEORY to AttendanceCount(18, 22),
                DemoPortalFixture.SUBJECT_OS to AttendanceCount(29, 33),
                DemoPortalFixture.SUBJECT_CN to AttendanceCount(49, 59),
                DemoPortalFixture.SUBJECT_COMPUTER_VISION to AttendanceCount(18, 20),
                DemoPortalFixture.SUBJECT_ML2 to AttendanceCount(45, 46),
                DemoPortalFixture.SUBJECT_SPORTS to AttendanceCount(0, 21),
            )

        expectedCounts.forEach { (name, expected) ->
            assertEquals(expected, dataset.subjectSummaries.getValue(name).finalCount)
        }
        assertEquals(AttendanceCount(159, 201), dataset.overallPortalCount)
    }

    @Test
    fun attendanceMath_producesExactPortalPercentages() {
        val expectedRoundedPercentages =
            mapOf(
                DemoPortalFixture.SUBJECT_GRAPH_THEORY to "81.82",
                DemoPortalFixture.SUBJECT_OS to "87.88",
                DemoPortalFixture.SUBJECT_CN to "83.05",
                DemoPortalFixture.SUBJECT_COMPUTER_VISION to "90.00",
                DemoPortalFixture.SUBJECT_ML2 to "97.83",
                DemoPortalFixture.SUBJECT_SPORTS to "0.00",
            )

        assertNull(
            AttendanceMath.percent(
                dataset.subjectSummaries.getValue(DemoPortalFixture.SUBJECT_APTITUDE).finalCount,
            ),
        )

        expectedRoundedPercentages.forEach { (name, expectedPercent) ->
            val actual =
                AttendanceMath.percent(dataset.subjectSummaries.getValue(name).finalCount)
            assertEquals(expectedPercent, formatTwoDecimals(actual!!))
        }

        val overallPercent = AttendanceMath.percent(dataset.overallPortalCount)
        assertEquals("79.10", formatTwoDecimals(overallPercent!!))
    }

    @Test
    fun attendanceMath_producesExact75PercentSkipAndNeedCounts() {
        val expectedStatuses =
            mapOf(
                DemoPortalFixture.SUBJECT_APTITUDE to TargetStatus.NoData,
                DemoPortalFixture.SUBJECT_GRAPH_THEORY to TargetStatus.OnTrack(2),
                DemoPortalFixture.SUBJECT_OS to TargetStatus.OnTrack(5),
                DemoPortalFixture.SUBJECT_CN to TargetStatus.OnTrack(6),
                DemoPortalFixture.SUBJECT_COMPUTER_VISION to TargetStatus.OnTrack(4),
                DemoPortalFixture.SUBJECT_ML2 to TargetStatus.OnTrack(14),
                DemoPortalFixture.SUBJECT_SPORTS to TargetStatus.Behind(63),
            )

        expectedStatuses.forEach { (name, expectedStatus) ->
            val actual =
                AttendanceMath.targetStatus(
                    count = dataset.subjectSummaries.getValue(name).finalCount,
                    targetPercent = DemoPortalFixture.TARGET_PERCENT,
                )
            assertEquals("Status mismatch for $name", expectedStatus, actual)
        }

        assertEquals(
            TargetStatus.OnTrack(11),
            AttendanceMath.targetStatus(
                count = dataset.overallPortalCount,
                targetPercent = DemoPortalFixture.TARGET_PERCENT,
            ),
        )
    }

    @Test
    fun fixture_meetsRealPortalConstraintsHolidaysUnansweredAndCalendarStates() {
        // Only Mon-Thu have slots; Fri-Sun have 0 slots.
        assertTrue(dataset.slots.all { it.weekday in AppTime.MONDAY..3 })

        // No opening balance is negative and attended never exceeds total.
        dataset.openingBalances.forEach { (name, opening) ->
            assertTrue("Negative opening attended for $name: $opening", opening.attended >= 0)
            assertTrue("Negative opening total for $name: $opening", opening.total >= 0)
            assertTrue("Opening attended > total for $name: $opening", opening.attended <= opening.total)
        }

        // Derived holidays include 2026-09-14 and omit the old fake holidays.
        assertTrue(DemoPortalFixture.HOLIDAY_SEP_14 in dataset.holidays)
        assertFalse(LocalDate.of(2026, 10, 2) in dataset.holidays)
        assertFalse(LocalDate.of(2026, 10, 23) in dataset.holidays)

        // 2026-12-08 OS lab slot (NS on portal) is unanswered.
        val dec8OsLab =
            dataset.occurrences.single {
                it.date == DemoPortalFixture.DAY_DEC_08_UNANSWERED && it.slot.key == "tue-os"
            }
        assertNull(dec8OsLab.answer)

        // At least 2 weight-2 PARTIAL answers (Sep 29 CN and Nov 30 ML-2).
        val partialWeightTwoCount =
            dataset.occurrences.count { it.answer == Answer.PARTIAL && it.slot.weight == 2 }
        assertTrue("Expected >= 2 PARTIAL weight-2 answers, got $partialWeightTwoCount", partialWeightTwoCount >= 2)

        // All occurrences fall within 2026-09-01..2026-12-08 and never on a holiday.
        assertTrue(
            dataset.occurrences.all {
                !it.date.isBefore(DemoPortalFixture.SEMESTER_START_DATE) &&
                    !it.date.isAfter(DemoPortalFixture.DATA_END_DATE) &&
                    it.date !in dataset.holidays
            },
        )

        val today = DemoPortalFixture.DATA_END_DATE
        val byDate = dataset.occurrences.groupBy { it.date }

        fun evalFor(date: LocalDate) =
            evaluateCalendarDay(
                date = date,
                today = today,
                isHoliday = date in dataset.holidays,
                classes =
                    byDate[date].orEmpty().map {
                        CalendarClassRecord(
                            subjectName = it.slot.subjectName,
                            timeRange = it.slot.timeRange,
                            weight = it.slot.weight,
                            answer = it.answer,
                        )
                    },
            )

        assertEquals(DayStatus.HOLIDAY, evalFor(DemoPortalFixture.HOLIDAY_SEP_14).status)
        assertEquals(DayStatus.GREEN, evalFor(DemoPortalFixture.DAY_SEP_08_GREEN).status)
        assertEquals(DayStatus.BLUE, evalFor(DemoPortalFixture.DAY_SEP_29_BLUE_CN_PARTIAL).status)
        assertEquals(DayStatus.RED, evalFor(DemoPortalFixture.DAY_OCT_01_RED).status)
        assertEquals(DayStatus.BLUE, evalFor(DemoPortalFixture.DAY_NOV_30_BLUE_ML2_PARTIAL).status)

        val dec8Eval = evalFor(DemoPortalFixture.DAY_DEC_08_UNANSWERED)
        assertEquals(DayStatus.GREY, dec8Eval.status)
        assertTrue(dec8Eval.hasUnanswered)
    }

    private fun formatTwoDecimals(value: Double): String =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString()
}
