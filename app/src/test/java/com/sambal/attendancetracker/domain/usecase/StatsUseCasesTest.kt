package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.testSlot
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class StatsUseCasesTest {
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var observeStats: ObserveStats
    private val calculateWhatIf = CalculateWhatIf()

    @Before
    fun setUp() {
        settingsRepository =
            FakeSettingsRepository(AppSettings(targetPercent = 75, setupState = SetupState.ACTIVE))
        semesterRepository = FakeSemesterRepository()
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        checkInRepository = FakeCheckInRepository(subjectRepository)
        observeStats =
            ObserveStats(
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                checkInRepository = checkInRepository,
            )
    }

    @Test
    fun observeStats_computesExactTargetSkipNeedNoDataAndBunkCount() =
        runTest {
            subjectRepository.flow.value =
                listOf(
                    testSubject("s-exact", "Exact75", openingAttended = 3, openingTotal = 4),
                    testSubject("s-behind", "Behind", openingAttended = 2, openingTotal = 4),
                    testSubject("s-empty", "Empty"),
                )
            checkInRepository.checkInsFlow.value =
                listOf(
                    answeredCheckIn("c1", "s-behind", Answer.BUNKED, weight = 1),
                    answeredCheckIn("c2", "s-behind", Answer.BUNKED, weight = 1),
                )

            val summary = observeStats().first()
            assertTrue(summary.hasAnyData)

            val exact = summary.subjects.first { it.subjectId == "s-exact" }
            assertEquals(75.0, exact.percent!!, 0.001)
            assertEquals(TargetStatus.OnTrack(0), exact.targetStatus)

            // s-behind: 2/4 opening + 0/2 bunked = 2/6 -> needs 10 more at 75% (ceil((0.75*6 - 2)/0.25) = 10)
            val behind = summary.subjects.first { it.subjectId == "s-behind" }
            assertEquals(AttendanceCount(2, 6), behind.count)
            assertEquals(TargetStatus.Behind(10), behind.targetStatus)
            assertEquals(2, behind.bunkCount)

            val empty = summary.subjects.first { it.subjectId == "s-empty" }
            assertNull(empty.percent)
            assertEquals(TargetStatus.NoData, empty.targetStatus)
        }

    @Test
    fun observeStats_overallIsAggregateNotAverageOfPercentages() =
        runTest {
            // Subject A: 1/1 (100%), Subject B: 0/9 (0%). Average of % would be 50%, aggregate is 1/10 = 10%.
            subjectRepository.flow.value =
                listOf(
                    testSubject("s1", "A", openingAttended = 1, openingTotal = 1),
                    testSubject("s2", "B", openingAttended = 0, openingTotal = 9),
                )

            val summary = observeStats().first()
            assertEquals(AttendanceCount(1, 10), summary.overallCount)
            assertEquals(10.0, summary.overallPercent!!, 0.001)
            assertEquals(TargetStatus.Behind(26), summary.overallStatus)
        }

    @Test
    fun observeStats_twoPeriodDisplayRuleAppliesOnlyWhenAllActiveSlotsHaveWeightTwo() =
        runTest {
            // Lab: 18/22 -> skipAllowance = 2 -> floor(2/2) = 1 two-period class.
            // LabBehind: 15/22 -> classesNeeded = 6 -> ceil(6/2) = 3 two-period classes.
            // OddBehind: 16/22 -> classesNeeded = 2 -> wait 16/23: need 5 -> ceil(5/2) = 3.
            // Mixed: has weight 1 and weight 2 -> no two-period display.
            subjectRepository.flow.value =
                listOf(
                    testSubject("s-lab-ok", "LabOk", openingAttended = 18, openingTotal = 22),
                    testSubject("s-lab-behind", "LabBehind", openingAttended = 15, openingTotal = 23),
                    testSubject("s-mixed", "Mixed", openingAttended = 18, openingTotal = 22),
                )
            slotRepository.flow.value =
                listOf(
                    testSlot("sl1", "s-lab-ok", AppTime.MONDAY, LocalTime.of(9, 0), LocalTime.of(10, 40), weight = 2),
                    testSlot("sl2", "s-lab-behind", 1, LocalTime.of(9, 0), LocalTime.of(10, 40), weight = 2),
                    testSlot("sl3", "s-mixed", 2, LocalTime.of(9, 0), LocalTime.of(9, 50), weight = 1),
                    testSlot("sl4", "s-mixed", 3, LocalTime.of(9, 0), LocalTime.of(10, 40), weight = 2),
                )

            val summary = observeStats().first()
            val labOk = summary.subjects.first { it.subjectId == "s-lab-ok" }
            assertTrue(labOk.allSlotsWeightTwo)
            assertEquals(1, labOk.twoPeriodSkipAllowance)
            assertEquals(2, labOk.defaultWhatIfWeight)
            assertFalse(labOk.showWhatIfWeightToggle)

            // s-lab-behind: 15/23 at 75%: (0.75*23 - 15)/0.25 = 9 periods -> ceil(9/2) = 5 two-period classes
            val labBehind = summary.subjects.first { it.subjectId == "s-lab-behind" }
            assertTrue(labBehind.allSlotsWeightTwo)
            assertEquals(5, labBehind.twoPeriodClassesNeeded)

            val mixed = summary.subjects.first { it.subjectId == "s-mixed" }
            assertFalse(mixed.allSlotsWeightTwo)
            assertNull(mixed.twoPeriodSkipAllowance)
            assertNull(mixed.twoPeriodClassesNeeded)
            assertTrue(mixed.showWhatIfWeightToggle)
        }

    @Test
    fun calculateWhatIf_skipAndAttend_reuseAttendanceMathAndValidateRange() =
        runTest {
            val base = AttendanceCount(attended = 18, total = 22)

            val skipOneW2 =
                calculateWhatIf(
                    currentCount = base,
                    action = WhatIfAction.SKIP,
                    classes = 1,
                    weight = 2,
                    targetPercent = 75,
                )
            assertEquals(AttendanceCount(18, 24), skipOneW2.count)
            assertEquals(75.0, skipOneW2.percent!!, 0.001)
            assertEquals(TargetStatus.OnTrack(0), skipOneW2.targetStatus)

            val attendTwoW1 =
                calculateWhatIf(
                    currentCount = base,
                    action = WhatIfAction.ATTEND,
                    classes = 2,
                    weight = 1,
                    targetPercent = 75,
                )
            assertEquals(AttendanceCount(20, 24), attendTwoW1.count)
            assertEquals(TargetStatus.OnTrack(2), attendTwoW1.targetStatus)

            val threw =
                runCatching {
                    calculateWhatIf(base, WhatIfAction.SKIP, classes = 21, weight = 1, targetPercent = 75)
                }.isFailure
            assertTrue(threw)
        }

    private fun answeredCheckIn(
        id: String,
        subjectId: String,
        answer: Answer,
        weight: Int,
    ): CheckIn =
        CheckIn(
            id = id,
            subjectId = subjectId,
            slotId = "slot-$id",
            localDate = LocalDate.of(2026, 12, 6),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = weight,
            dueAt = Instant.parse("2026-12-06T04:20:00Z"),
            status = CheckInStatus.NOTIFIED,
            answer = answer,
            attendedPeriods = if (answer == Answer.ATTENDED) weight else 0,
            answeredAt = Instant.parse("2026-12-06T04:25:00Z"),
            updatedAt = Instant.parse("2026-12-06T04:25:00Z"),
        )
}
