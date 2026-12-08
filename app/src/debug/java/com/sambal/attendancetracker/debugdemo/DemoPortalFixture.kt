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
    val answer: Answer,
)

data class DemoSubjectSummary(
    val subjectName: String,
    val scheduledOccurrences: Int,
    val scheduledPeriods: Int,
    val answeredOccurrences: Int,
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

/**
 * Single deterministic demo dataset calibrated to the college portal totals (159/201 = 79.10%).
 *
 * Notice on CN (49/59) and Sports (0/21): every scheduled CN and Sports slot in this timetable has
 * weight 2, so tracked check-in totals are always even numbers (e.g. 58 or 20). To reach the exact
 * odd portal denominators (59 and 21), `openingFromPortal` contributes the exact opening-balance
 * adjustments (CN 1/1 on top of 48/58, Sports 0/1 on top of 0/20, ML-2 4/4 on top of 41/42).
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
    val DATA_END_DATE: LocalDate = LocalDate.of(2026, 11, 12)
    val FIXTURE_TEST_NOW: Instant =
        ZonedDateTime.of(2026, 11, 12, 18, 0, 0, 0, AppTime.ZONE_ID).toInstant()
    val SLOT_CREATED_AT: Instant =
        ZonedDateTime.of(2026, 9, 1, 0, 0, 0, 0, AppTime.ZONE_ID).toInstant()

    val HOLIDAY_OCT_2: LocalDate = LocalDate.of(2026, 10, 2)
    val HOLIDAY_OCT_23: LocalDate = LocalDate.of(2026, 10, 23)
    val HOLIDAYS: Set<LocalDate> = setOf(HOLIDAY_OCT_2, HOLIDAY_OCT_23)

    val DAY_SEP_07_GREEN: LocalDate = LocalDate.of(2026, 9, 7)
    val DAY_SEP_08_BLUE_PARTIAL: LocalDate = LocalDate.of(2026, 9, 8)
    val DAY_SEP_09_BLUE_PARTIAL: LocalDate = LocalDate.of(2026, 9, 9)
    val DAY_SEP_14_BLUE_MIXED: LocalDate = LocalDate.of(2026, 9, 14)
    val DAY_SEP_16_CN_PARTIAL: LocalDate = LocalDate.of(2026, 9, 16)
    val DAY_OCT_08_RED: LocalDate = LocalDate.of(2026, 10, 8)
    val DAY_NOV_02_GREEN: LocalDate = LocalDate.of(2026, 11, 2)
    val DAY_NOV_03_BLUE_MIXED: LocalDate = LocalDate.of(2026, 11, 3)
    val DAY_NOV_05_RED: LocalDate = LocalDate.of(2026, 11, 5)
    val DAY_NOV_12_BLUE_TODAY: LocalDate = LocalDate.of(2026, 11, 12)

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

    private const val WEEKDAY_TUESDAY = 1
    private const val WEEKDAY_WEDNESDAY = 2
    private const val WEEKDAY_THURSDAY = 3

    private val pinnedAnswers: Map<Pair<LocalDate, String>, Answer> =
        mapOf(
            // Sep 7 (Mon): all attended -> GREEN
            (DAY_SEP_07_GREEN to "mon-ml2") to Answer.ATTENDED,
            (DAY_SEP_07_GREEN to "mon-cn") to Answer.ATTENDED,
            (DAY_SEP_07_GREEN to "mon-cv") to Answer.ATTENDED,
            (DAY_SEP_07_GREEN to "mon-os") to Answer.ATTENDED,
            // Sep 8 (Tue): ML-2 partial -> BLUE
            (DAY_SEP_08_BLUE_PARTIAL to "tue-cn") to Answer.ATTENDED,
            (DAY_SEP_08_BLUE_PARTIAL to "tue-gt") to Answer.ATTENDED,
            (DAY_SEP_08_BLUE_PARTIAL to "tue-ml2") to Answer.PARTIAL,
            (DAY_SEP_08_BLUE_PARTIAL to "tue-os") to Answer.ATTENDED,
            // Sep 9 (Wed): CN partial -> BLUE
            (DAY_SEP_09_BLUE_PARTIAL to "wed-cn") to Answer.PARTIAL,
            (DAY_SEP_09_BLUE_PARTIAL to "wed-cv") to Answer.ATTENDED,
            (DAY_SEP_09_BLUE_PARTIAL to "wed-os") to Answer.ATTENDED,
            (DAY_SEP_09_BLUE_PARTIAL to "wed-apt") to Answer.CANCELLED,
            // Sep 14 (Mon): CN absent, rest attended -> BLUE (mixed)
            (DAY_SEP_14_BLUE_MIXED to "mon-ml2") to Answer.ATTENDED,
            (DAY_SEP_14_BLUE_MIXED to "mon-cn") to Answer.ABSENT,
            (DAY_SEP_14_BLUE_MIXED to "mon-cv") to Answer.ATTENDED,
            (DAY_SEP_14_BLUE_MIXED to "mon-os") to Answer.ATTENDED,
            // Sep 16 (Wed): CN 2nd partial so tracked CN attended periods stays even (48/58)
            (DAY_SEP_16_CN_PARTIAL to "wed-cn") to Answer.PARTIAL,
            // Oct 8 (Thu): all absent -> RED
            (DAY_OCT_08_RED to "thu-gt") to Answer.ABSENT,
            (DAY_OCT_08_RED to "thu-cv") to Answer.ABSENT,
            (DAY_OCT_08_RED to "thu-sports") to Answer.ABSENT,
            // Nov 2 (Mon): all attended -> GREEN in November
            (DAY_NOV_02_GREEN to "mon-ml2") to Answer.ATTENDED,
            (DAY_NOV_02_GREEN to "mon-cn") to Answer.ATTENDED,
            (DAY_NOV_02_GREEN to "mon-cv") to Answer.ATTENDED,
            (DAY_NOV_02_GREEN to "mon-os") to Answer.ATTENDED,
            // Nov 3 (Tue): OS absent, rest attended -> BLUE in November
            (DAY_NOV_03_BLUE_MIXED to "tue-cn") to Answer.ATTENDED,
            (DAY_NOV_03_BLUE_MIXED to "tue-gt") to Answer.ATTENDED,
            (DAY_NOV_03_BLUE_MIXED to "tue-ml2") to Answer.ATTENDED,
            (DAY_NOV_03_BLUE_MIXED to "tue-os") to Answer.ABSENT,
            // Nov 5 (Thu): all absent -> RED in November
            (DAY_NOV_05_RED to "thu-gt") to Answer.ABSENT,
            (DAY_NOV_05_RED to "thu-cv") to Answer.ABSENT,
            (DAY_NOV_05_RED to "thu-sports") to Answer.ABSENT,
            // Nov 12 (Thu, fixture today): GT & CV attended, Sports absent -> BLUE
            (DAY_NOV_12_BLUE_TODAY to "thu-gt") to Answer.ATTENDED,
            (DAY_NOV_12_BLUE_TODAY to "thu-cv") to Answer.ATTENDED,
            (DAY_NOV_12_BLUE_TODAY to "thu-sports") to Answer.ABSENT,
        )

    fun buildDataset(): DemoFixtureDataset {
        val rawOccurrences = collectScheduledOccurrences()
        val assigned = assignAllAnswers(rawOccurrences)
        val trackedCounts = computeTrackedCounts(assigned)
        val openingBalances = computeOpeningBalances(trackedCounts)
        val summaries = buildSubjectSummaries(assigned, trackedCounts, openingBalances)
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
            holidays = HOLIDAYS,
            occurrences = assigned,
            openingBalances = openingBalances,
            subjectSummaries = summaries,
            overallPortalCount = overallPortal,
        )
    }

    private fun collectScheduledOccurrences(): List<Pair<LocalDate, DemoSlotSpec>> {
        val slotsByWeekday = slotSpecs.groupBy { it.weekday }
        val result = mutableListOf<Pair<LocalDate, DemoSlotSpec>>()
        var date = SEMESTER_START_DATE
        while (!date.isAfter(DATA_END_DATE)) {
            if (date !in HOLIDAYS) {
                val daySlots = slotsByWeekday[date.appWeekday()].orEmpty()
                for (slot in daySlots) {
                    result.add(date to slot)
                }
            }
            date = date.plusDays(1)
        }
        return result
    }

    private fun assignAllAnswers(rawOccurrences: List<Pair<LocalDate, DemoSlotSpec>>): List<DemoOccurrence> {
        val unpinnedBySubjectAndSlot =
            rawOccurrences
                .filter { (date, slot) -> (date to slot.key) !in pinnedAnswers }
                .groupBy { (_, slot) -> slot.subjectName }

        val dynamicAnswers = mutableMapOf<Pair<LocalDate, String>, Answer>()
        assignAptitude(unpinnedBySubjectAndSlot[SUBJECT_APTITUDE].orEmpty(), dynamicAnswers)
        assignMl2(unpinnedBySubjectAndSlot[SUBJECT_ML2].orEmpty(), dynamicAnswers)
        assignCn(unpinnedBySubjectAndSlot[SUBJECT_CN].orEmpty(), dynamicAnswers)
        assignGraphTheory(unpinnedBySubjectAndSlot[SUBJECT_GRAPH_THEORY].orEmpty(), dynamicAnswers)
        assignOs(unpinnedBySubjectAndSlot[SUBJECT_OS].orEmpty(), dynamicAnswers)
        assignComputerVision(unpinnedBySubjectAndSlot[SUBJECT_COMPUTER_VISION].orEmpty(), dynamicAnswers)
        assignSports(unpinnedBySubjectAndSlot[SUBJECT_SPORTS].orEmpty(), dynamicAnswers)

        return rawOccurrences.map { (date, slot) ->
            val key = date to slot.key
            val answer =
                pinnedAnswers[key]
                    ?: dynamicAnswers[key]
                    ?: error("Missing deterministic answer for $key")
            DemoOccurrence(date = date, slot = slot, answer = answer)
        }
    }

    private fun assignAptitude(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        occurrences.forEach { (date, slot) -> out[date to slot.key] = Answer.CANCELLED }
    }

    private fun assignMl2(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        occurrences.forEach { (date, slot) -> out[date to slot.key] = Answer.ATTENDED }
    }

    private fun assignCn(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        // 25 unpinned CN [2] occurrences: 19 ATTENDED + 3 ABSENT + 3 CANCELLED -> tracked 48/58.
        occurrences.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] =
                when {
                    index < 19 -> Answer.ATTENDED
                    index < 22 -> Answer.ABSENT
                    else -> Answer.CANCELLED
                }
        }
    }

    private fun assignGraphTheory(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        // Need +14/+14 attended: 6 tue-gt [1] (+6) + 4 thu-gt [2] (+8) = +14; rest CANCELLED.
        val tueUnpinned = occurrences.filter { it.second.key == "tue-gt" }
        val thuUnpinned = occurrences.filter { it.second.key == "thu-gt" }
        tueUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 6) Answer.ATTENDED else Answer.CANCELLED
        }
        thuUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 4) Answer.ATTENDED else Answer.CANCELLED
        }
    }

    private fun assignOs(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        // Need +23 attended & +2 absent: 1 tue-os ABSENT, 7 tue-os + 5 mon-os + 4 wed-os ATTENDED.
        val monUnpinned = occurrences.filter { it.second.key == "mon-os" }
        val tueUnpinned = occurrences.filter { it.second.key == "tue-os" }
        val wedUnpinned = occurrences.filter { it.second.key == "wed-os" }
        tueUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] =
                when {
                    index == 0 -> Answer.ABSENT
                    index < 8 -> Answer.ATTENDED
                    else -> Answer.CANCELLED
                }
        }
        monUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 5) Answer.ATTENDED else Answer.CANCELLED
        }
        wedUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 4) Answer.ATTENDED else Answer.CANCELLED
        }
    }

    private fun assignComputerVision(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        // Need +12/+12 attended: 4 wed-cv [2] (+8) + 4 mon-cv [1] (+4); rest CANCELLED.
        val monUnpinned = occurrences.filter { it.second.key == "mon-cv" }
        val wedUnpinned = occurrences.filter { it.second.key == "wed-cv" }
        val thuUnpinned = occurrences.filter { it.second.key == "thu-cv" }
        wedUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 4) Answer.ATTENDED else Answer.CANCELLED
        }
        monUnpinned.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 4) Answer.ATTENDED else Answer.CANCELLED
        }
        thuUnpinned.forEach { (date, slot) ->
            out[date to slot.key] = Answer.CANCELLED
        }
    }

    private fun assignSports(
        occurrences: List<Pair<LocalDate, DemoSlotSpec>>,
        out: MutableMap<Pair<LocalDate, String>, Answer>,
    ) {
        // 8 unpinned thu-sports [2]: 7 ABSENT (0/14) + 1 CANCELLED -> tracked 0/20.
        occurrences.forEachIndexed { index, (date, slot) ->
            out[date to slot.key] = if (index < 7) Answer.ABSENT else Answer.CANCELLED
        }
    }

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
                    Answer.CANCELLED, Answer.HOLIDAY -> Unit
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
        occurrences: List<DemoOccurrence>,
        trackedCounts: Map<String, AttendanceCount>,
        openingBalances: Map<String, AttendanceCount>,
    ): Map<String, DemoSubjectSummary> =
        subjectSpecs.associate { spec ->
            val items = occurrences.filter { it.slot.subjectName == spec.name }
            val scheduledPeriods = items.sumOf { it.slot.weight }
            val cancelledItems = items.filter { it.answer == Answer.CANCELLED }
            val tracked = trackedCounts.getValue(spec.name)
            val opening = openingBalances.getValue(spec.name)
            val finalCount = tracked + opening
            val absentPeriods = tracked.total - tracked.attended

            spec.name to
                DemoSubjectSummary(
                    subjectName = spec.name,
                    scheduledOccurrences = items.size,
                    scheduledPeriods = scheduledPeriods,
                    answeredOccurrences = items.size,
                    attendedPeriods = tracked.attended,
                    absentPeriods = absentPeriods,
                    cancelledOccurrences = cancelledItems.size,
                    cancelledPeriods = cancelledItems.sumOf { it.slot.weight },
                    trackedCount = tracked,
                    openingBalance = opening,
                    finalCount = finalCount,
                )
        }

    private fun verifyPortalInvariant(
        summaries: Map<String, DemoSubjectSummary>,
        overallPortal: AttendanceCount,
    ) {
        for (spec in subjectSpecs) {
            val summary = summaries.getValue(spec.name)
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
