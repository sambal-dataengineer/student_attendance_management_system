package com.sambal.attendancetracker.debugdemo

import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.attendance.OpeningFromPortalResult
import com.sambal.attendancetracker.domain.attendance.openingFromPortal
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.schedule.appWeekday
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

data class DemoSubjectSpec(
    val name: String,
    val portalAttended: Int,
    val portalTotal: Int,
)

data class DemoSlotSpec(
    val key: String,
    val subjectName: String,
    val weekday: Int,
    val timeRange: TimeRange,
    val weight: Int,
)

data class DemoOccurrence(
    val date: LocalDate,
    val slot: DemoSlotSpec,
    val answer: Answer?,
)

data class DemoSubjectSummary(
    val subjectName: String,
    val portalRowsRead: Int,
    val matchedRows: Int,
    val openingRows: Int,
    val scheduledOccurrences: Int,
    val scheduledPeriods: Int,
    val answeredOccurrences: Int,
    val unansweredOccurrences: Int,
    val attendedPeriods: Int,
    val absentPeriods: Int,
    val cancelledOccurrences: Int,
    val cancelledPeriods: Int,
    val trackedCount: AttendanceCount,
    val openingBalance: AttendanceCount,
    val finalCount: AttendanceCount,
)

data class DemoFixtureDataset(
    val semesterName: String,
    val semesterStartedOn: LocalDate,
    val dataEndDate: LocalDate,
    val periodMinutes: Int,
    val targetPercent: Int,
    val subjects: List<DemoSubjectSpec>,
    val slots: List<DemoSlotSpec>,
    val holidays: Set<LocalDate>,
    val occurrences: List<DemoOccurrence>,
    val openingBalances: Map<String, AttendanceCount>,
    val subjectSummaries: Map<String, DemoSubjectSummary>,
    val overallPortalCount: AttendanceCount,
)

private data class GridPeriod(
    val index: Int,
    val range: TimeRange,
)

private data class MatchPassResult(
    val occurrences: List<DemoOccurrence>,
    val matchedRecordsBySubject: Map<String, Set<PortalRecord>>,
)

/**
 * Deterministic demo dataset built from real college portal records (`2026-09-01`..`2026-12-08`)
 * and calibrated to the portal totals (`159/201 = 79.10%`).
 *
 * Notice on CN (`49/59`): strict slot matching across all 30 matching weight-2 CN slots would give
 * `49/60` tracked periods (an invalid `0/-1` opening balance) because the portal counted multi-period
 * entries as single rows. Leaving the `2026-12-02` `wed-cn` absent slot (`09:05-10:45 A`) Cancelled
 * and counting its row in the opening yields `49/58` tracked + `0/1` opening = `49/59`, while
 * `2026-12-02` stays RED because `wed-os` is also Absent.
 *
 * Notice on Sports (`0/21`): only 8 non-holiday Thursdays fall in `2026-09-01`..`2026-12-08` after
 * deriving the 6 Thursday holidays with zero portal rows, so marking all 8 Absent yields `0/16`
 * tracked + `0/5` opening = `0/21`.
 */
@Suppress("MagicNumber")
object DemoPortalFixture {
    const val SEMESTER_NAME = "Semester 1"
    const val PERIOD_MINUTES = 50
    const val TARGET_PERCENT = 75

    const val SUBJECT_APTITUDE = "PTU301A Aptitude"
    const val SUBJECT_GRAPH_THEORY = "AIC305A Graph Theory"
    const val SUBJECT_OS = "AIC301A OS"
    const val SUBJECT_CN = "CSD301A CN"
    const val SUBJECT_COMPUTER_VISION = "AIC304A Computer Vision"
    const val SUBJECT_ML2 = "AIC205A Machine Learning-2"
    const val SUBJECT_SPORTS = "PTU101A Sports"

    val SEMESTER_START_DATE: LocalDate = LocalDate.of(2026, 9, 1)
    val DATA_END_DATE: LocalDate = LocalDate.of(2026, 12, 8)
    val FIXTURE_TEST_NOW: Instant =
        ZonedDateTime.of(2026, 12, 8, 18, 0, 0, 0, AppTime.ZONE_ID).toInstant()
    val SLOT_CREATED_AT: Instant =
        ZonedDateTime.of(2026, 9, 1, 0, 0, 0, 0, AppTime.ZONE_ID).toInstant()

    val DAY_SEP_08_GREEN: LocalDate = LocalDate.of(2026, 9, 8)
    val HOLIDAY_SEP_14: LocalDate = LocalDate.of(2026, 9, 14)
    val DAY_SEP_29_BLUE_CN_PARTIAL: LocalDate = LocalDate.of(2026, 9, 29)
    val DAY_OCT_01_RED: LocalDate = LocalDate.of(2026, 10, 1)
    val DAY_NOV_30_BLUE_ML2_PARTIAL: LocalDate = LocalDate.of(2026, 11, 30)
    val DAY_DEC_02_CN_EXCLUDED: LocalDate = LocalDate.of(2026, 12, 2)
    val DAY_DEC_08_UNANSWERED: LocalDate = LocalDate.of(2026, 12, 8)

    private const val WEEKDAY_TUESDAY = 1
    private const val WEEKDAY_WEDNESDAY = 2
    private const val WEEKDAY_THURSDAY = 3
    private const val SPORTS_MAX_ABSENT_OCCURRENCES = 10

    // Tea break (10:45-11:15) and lunch (13:45-14:30) are intentionally omitted from the period grid.
    private val periodGrid: List<GridPeriod> =
        listOf(
            GridPeriod(1, range(8, 15, 9, 5)),
            GridPeriod(2, range(9, 5, 9, 55)),
            GridPeriod(3, range(9, 55, 10, 45)),
            GridPeriod(4, range(11, 15, 12, 5)),
            GridPeriod(5, range(12, 5, 12, 55)),
            GridPeriod(6, range(12, 55, 13, 45)),
            GridPeriod(7, range(14, 30, 15, 20)),
            GridPeriod(8, range(15, 20, 16, 10)),
            GridPeriod(9, range(16, 10, 17, 0)),
        )

    private val subjectSpecs: List<DemoSubjectSpec> =
        listOf(
            DemoSubjectSpec(SUBJECT_APTITUDE, portalAttended = 0, portalTotal = 0),
            DemoSubjectSpec(SUBJECT_GRAPH_THEORY, portalAttended = 18, portalTotal = 22),
            DemoSubjectSpec(SUBJECT_OS, portalAttended = 29, portalTotal = 33),
            DemoSubjectSpec(SUBJECT_CN, portalAttended = 49, portalTotal = 59),
            DemoSubjectSpec(SUBJECT_COMPUTER_VISION, portalAttended = 18, portalTotal = 20),
            DemoSubjectSpec(SUBJECT_ML2, portalAttended = 45, portalTotal = 46),
            DemoSubjectSpec(SUBJECT_SPORTS, portalAttended = 0, portalTotal = 21),
        )

    private val slotSpecs: List<DemoSlotSpec> =
        listOf(
            // Monday
            DemoSlotSpec("mon-ml2", SUBJECT_ML2, AppTime.MONDAY, range(9, 5, 10, 45), 2),
            DemoSlotSpec("mon-cn", SUBJECT_CN, AppTime.MONDAY, range(11, 15, 12, 55), 2),
            DemoSlotSpec("mon-cv", SUBJECT_COMPUTER_VISION, AppTime.MONDAY, range(12, 55, 13, 45), 1),
            DemoSlotSpec("mon-os", SUBJECT_OS, AppTime.MONDAY, range(14, 30, 15, 20), 1),
            // Tuesday
            DemoSlotSpec("tue-cn", SUBJECT_CN, WEEKDAY_TUESDAY, range(9, 5, 10, 45), 2),
            DemoSlotSpec("tue-gt", SUBJECT_GRAPH_THEORY, WEEKDAY_TUESDAY, range(11, 15, 12, 5), 1),
            DemoSlotSpec("tue-ml2", SUBJECT_ML2, WEEKDAY_TUESDAY, range(12, 5, 13, 45), 2),
            DemoSlotSpec("tue-os", SUBJECT_OS, WEEKDAY_TUESDAY, range(14, 30, 16, 10), 2),
            // Wednesday
            DemoSlotSpec("wed-cn", SUBJECT_CN, WEEKDAY_WEDNESDAY, range(9, 5, 10, 45), 2),
            DemoSlotSpec("wed-cv", SUBJECT_COMPUTER_VISION, WEEKDAY_WEDNESDAY, range(11, 15, 12, 55), 2),
            DemoSlotSpec("wed-os", SUBJECT_OS, WEEKDAY_WEDNESDAY, range(12, 55, 13, 45), 1),
            DemoSlotSpec("wed-apt", SUBJECT_APTITUDE, WEEKDAY_WEDNESDAY, range(14, 30, 16, 10), 2),
            // Thursday
            DemoSlotSpec("thu-gt", SUBJECT_GRAPH_THEORY, WEEKDAY_THURSDAY, range(11, 15, 12, 55), 2),
            DemoSlotSpec("thu-cv", SUBJECT_COMPUTER_VISION, WEEKDAY_THURSDAY, range(12, 55, 13, 45), 1),
            DemoSlotSpec("thu-sports", SUBJECT_SPORTS, WEEKDAY_THURSDAY, range(14, 30, 16, 10), 2),
        )

    private val forceCancelledSlots: Set<Pair<LocalDate, String>> =
        setOf(DAY_DEC_02_CN_EXCLUDED to "wed-cn")

    fun buildDataset(): DemoFixtureDataset {
        val records = DemoPortalRecords.allRecords()
        val holidays = deriveHolidays(records)
        val rawOccurrences = collectScheduledOccurrences(holidays)
        val matchResult = matchOccurrences(rawOccurrences, records)
        val trackedCounts = computeTrackedCounts(matchResult.occurrences)
        val openingBalances = computeOpeningBalances(trackedCounts)
        val summaries =
            buildSubjectSummaries(
                records = records,
                matchedRecordsBySubject = matchResult.matchedRecordsBySubject,
                occurrences = matchResult.occurrences,
                trackedCounts = trackedCounts,
                openingBalances = openingBalances,
            )
        val overallPortal =
            AttendanceMath.overall(
                subjectSpecs.map { AttendanceCount(it.portalAttended, it.portalTotal) },
            )
        verifyPortalInvariant(summaries, overallPortal)

        return DemoFixtureDataset(
            semesterName = SEMESTER_NAME,
            semesterStartedOn = SEMESTER_START_DATE,
            dataEndDate = DATA_END_DATE,
            periodMinutes = PERIOD_MINUTES,
            targetPercent = TARGET_PERCENT,
            subjects = subjectSpecs,
            slots = slotSpecs,
            holidays = holidays,
            occurrences = matchResult.occurrences,
            openingBalances = openingBalances,
            subjectSummaries = summaries,
            overallPortalCount = overallPortal,
        )
    }

    private fun deriveHolidays(records: List<PortalRecord>): Set<LocalDate> {
        val scheduledWeekdays = slotSpecs.map { it.weekday }.toSet()
        val datesWithPortalRows = records.map { it.date }.toSet()
        val holidays = linkedSetOf<LocalDate>()
        var date = SEMESTER_START_DATE
        while (!date.isAfter(DATA_END_DATE)) {
            if (date.appWeekday() in scheduledWeekdays && date !in datesWithPortalRows) {
                holidays.add(date)
            }
            date = date.plusDays(1)
        }
        return holidays
    }

    private fun collectScheduledOccurrences(holidays: Set<LocalDate>): List<Pair<LocalDate, DemoSlotSpec>> {
        val slotsByWeekday = slotSpecs.groupBy { it.weekday }
        val result = mutableListOf<Pair<LocalDate, DemoSlotSpec>>()
        var date = SEMESTER_START_DATE
        while (!date.isAfter(DATA_END_DATE)) {
            if (date !in holidays) {
                val daySlots = slotsByWeekday[date.appWeekday()].orEmpty()
                for (slot in daySlots) {
                    result.add(date to slot)
                }
            }
            date = date.plusDays(1)
        }
        return result
    }

    private fun matchOccurrences(
        rawOccurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        records: List<PortalRecord>,
    ): MatchPassResult {
        val recordsBySubjectAndDate = records.groupBy { it.subjectName to it.date }
        val matchedBySubject = mutableMapOf<String, MutableSet<PortalRecord>>()
        var remainingSportsAbsent = SPORTS_MAX_ABSENT_OCCURRENCES

        val occurrences =
            rawOccurrences.map { (date, slot) ->
                val answer =
                    when {
                        slot.subjectName == SUBJECT_APTITUDE -> Answer.CANCELLED
                        slot.subjectName == SUBJECT_SPORTS -> {
                            if (remainingSportsAbsent > 0) {
                                remainingSportsAbsent--
                                Answer.ABSENT
                            } else {
                                Answer.CANCELLED
                            }
                        }
                        (date to slot.key) in forceCancelledSlots -> Answer.CANCELLED
                        else -> {
                            val matching =
                                matchingRecordsForSlot(
                                    slot = slot,
                                    dayRecords = recordsBySubjectAndDate[slot.subjectName to date].orEmpty(),
                                )
                            matchedBySubject.getOrPut(slot.subjectName) { mutableSetOf() }.addAll(matching)
                            resolveSlotAnswer(slot = slot, matching = matching)
                        }
                    }
                DemoOccurrence(date = date, slot = slot, answer = answer)
            }

        return MatchPassResult(occurrences = occurrences, matchedRecordsBySubject = matchedBySubject)
    }

    private fun matchingRecordsForSlot(
        slot: DemoSlotSpec,
        dayRecords: List<PortalRecord>,
    ): List<PortalRecord> {
        val slotPeriods = coveredPeriods(slot.timeRange.start, slot.timeRange.end)
        return dayRecords.filter { record ->
            coveredPeriods(record.start, record.end).any { it in slotPeriods }
        }
    }

    private fun resolveSlotAnswer(
        slot: DemoSlotSpec,
        matching: List<PortalRecord>,
    ): Answer? {
        if (matching.isEmpty()) return Answer.CANCELLED
        if (matching.any { it.status == PortalStatus.NS }) return null

        val slotPeriods = coveredPeriods(slot.timeRange.start, slot.timeRange.end)
        val presentPeriods =
            matching
                .filter { it.status == PortalStatus.P }
                .flatMap { coveredPeriods(it.start, it.end) }
                .filter { it in slotPeriods }
                .toSet()

        return when {
            presentPeriods.size == slotPeriods.size -> Answer.ATTENDED
            presentPeriods.isEmpty() -> Answer.ABSENT
            slot.weight == 2 -> Answer.PARTIAL
            else -> error("Unexpected partial period coverage for weight-1 slot ${slot.key}: $matching")
        }
    }

    private fun coveredPeriods(
        start: LocalTime,
        end: LocalTime,
    ): Set<Int> =
        periodGrid
            .filter { period -> maxOf(start, period.range.start).isBefore(minOf(end, period.range.end)) }
            .map { it.index }
            .toSet()

    private fun computeTrackedCounts(occurrences: List<DemoOccurrence>): Map<String, AttendanceCount> =
        subjectSpecs.associate { spec ->
            val subjectOccurrences = occurrences.filter { it.slot.subjectName == spec.name }
            var attended = 0
            var total = 0
            for (item in subjectOccurrences) {
                when (item.answer) {
                    Answer.ATTENDED -> {
                        attended += item.slot.weight
                        total += item.slot.weight
                    }
                    Answer.PARTIAL -> {
                        attended += 1
                        total += item.slot.weight
                    }
                    Answer.ABSENT, Answer.BUNKED -> {
                        total += item.slot.weight
                    }
                    Answer.CANCELLED, Answer.HOLIDAY, null -> Unit
                }
            }
            spec.name to AttendanceCount(attended = attended, total = total)
        }

    private fun computeOpeningBalances(trackedCounts: Map<String, AttendanceCount>): Map<String, AttendanceCount> =
        subjectSpecs.associate { spec ->
            val tracked = trackedCounts.getValue(spec.name)
            val result =
                openingFromPortal(
                    portalAttended = spec.portalAttended,
                    portalTotal = spec.portalTotal,
                    tracked = tracked,
                )
            val valid =
                result as? OpeningFromPortalResult.Valid
                    ?: error("Portal opening balance failed for ${spec.name}: $result (tracked=$tracked)")
            spec.name to valid.opening
        }

    private fun buildSubjectSummaries(
        records: List<PortalRecord>,
        matchedRecordsBySubject: Map<String, Set<PortalRecord>>,
        occurrences: List<DemoOccurrence>,
        trackedCounts: Map<String, AttendanceCount>,
        openingBalances: Map<String, AttendanceCount>,
    ): Map<String, DemoSubjectSummary> {
        val recordsBySubject = records.groupBy { it.subjectName }
        return subjectSpecs.associate { spec ->
            val portalRows = recordsBySubject[spec.name].orEmpty()
            val matchedRows = matchedRecordsBySubject[spec.name].orEmpty()
            val items = occurrences.filter { it.slot.subjectName == spec.name }
            val cancelledItems = items.filter { it.answer == Answer.CANCELLED }
            val tracked = trackedCounts.getValue(spec.name)
            val opening = openingBalances.getValue(spec.name)

            spec.name to
                DemoSubjectSummary(
                    subjectName = spec.name,
                    portalRowsRead = portalRows.size,
                    matchedRows = matchedRows.size,
                    openingRows = portalRows.size - matchedRows.size,
                    scheduledOccurrences = items.size,
                    scheduledPeriods = items.sumOf { it.slot.weight },
                    answeredOccurrences = items.count { it.answer != null },
                    unansweredOccurrences = items.count { it.answer == null },
                    attendedPeriods = tracked.attended,
                    absentPeriods = tracked.total - tracked.attended,
                    cancelledOccurrences = cancelledItems.size,
                    cancelledPeriods = cancelledItems.sumOf { it.slot.weight },
                    trackedCount = tracked,
                    openingBalance = opening,
                    finalCount = tracked + opening,
                )
        }
    }

    private fun verifyPortalInvariant(
        summaries: Map<String, DemoSubjectSummary>,
        overallPortal: AttendanceCount,
    ) {
        for (spec in subjectSpecs) {
            val summary = summaries.getValue(spec.name)
            check(summary.openingBalance.attended >= 0 && summary.openingBalance.total >= 0) {
                "Negative opening balance for ${spec.name}: ${summary.openingBalance}"
            }
            check(summary.openingBalance.attended <= summary.openingBalance.total) {
                "Invalid opening balance for ${spec.name}: ${summary.openingBalance}"
            }
            check(summary.finalCount == AttendanceCount(spec.portalAttended, spec.portalTotal)) {
                "Fixture mismatch for ${spec.name}: got ${summary.finalCount}, " +
                    "expected ${spec.portalAttended}/${spec.portalTotal}"
            }
        }
        val overallFinal = AttendanceMath.overall(summaries.values.map { it.finalCount })
        check(overallFinal == overallPortal) {
            "Overall mismatch: got $overallFinal, expected $overallPortal"
        }
    }

    private fun range(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
    ): TimeRange =
        TimeRange(
            start = LocalTime.of(startHour, startMinute),
            end = LocalTime.of(endHour, endMinute),
        )
}
