package com.sambal.attendancetracker.domain.attendance

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceMathTest {
    @Test
    fun specWorkedExamples_matchExpectedPercentAndTargetStatus() {
        val onTrackCount = AttendanceCount(attended = 18, total = 22)
        assertEquals(81.81818181818181, AttendanceMath.percent(onTrackCount)!!, 1e-6)
        assertEquals(TargetStatus.OnTrack(skipAllowance = 2), AttendanceMath.targetStatus(onTrackCount))

        val behindCount = AttendanceCount(attended = 15, total = 22)
        assertEquals(68.18181818181819, AttendanceMath.percent(behindCount)!!, 1e-6)
        assertEquals(TargetStatus.Behind(classesNeeded = 6), AttendanceMath.targetStatus(behindCount))
    }

    @Test
    fun boundaryCountsAndTargets_returnExpectedResults() {
        assertNull(AttendanceMath.percent(AttendanceCount.ZERO))
        assertEquals(TargetStatus.NoData, AttendanceMath.targetStatus(AttendanceCount.ZERO))

        // Exactly at 75% target -> OnTrack(0)
        assertEquals(
            TargetStatus.OnTrack(skipAllowance = 0),
            AttendanceMath.targetStatus(AttendanceCount(attended = 3, total = 4), targetPercent = 75),
        )

        // All attended at 75% -> 100%, can skip 1 out of 3 (floor(3/0.75 - 3) = 1)
        assertEquals(100.0, AttendanceMath.percent(AttendanceCount(3, 3))!!, 1e-9)
        assertEquals(
            TargetStatus.OnTrack(skipAllowance = 1),
            AttendanceMath.targetStatus(AttendanceCount(3, 3), targetPercent = 75),
        )

        // Zero attended -> 0%, need 3 classes at 75% when total is 1 (3*1 - 4*0 = 3)
        assertEquals(0.0, AttendanceMath.percent(AttendanceCount(0, 1))!!, 1e-9)
        assertEquals(
            TargetStatus.Behind(classesNeeded = 3),
            AttendanceMath.targetStatus(AttendanceCount(0, 1), targetPercent = 75),
        )

        // Extreme targets: 1% and 99%
        assertEquals(
            TargetStatus.OnTrack(skipAllowance = 99),
            AttendanceMath.targetStatus(AttendanceCount(attended = 1, total = 1), targetPercent = 1),
        )
        assertEquals(
            TargetStatus.Behind(classesNeeded = 99),
            AttendanceMath.targetStatus(AttendanceCount(attended = 0, total = 1), targetPercent = 99),
        )
    }

    @Test
    fun invalidTargets_throwIllegalArgumentException() {
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.targetStatus(AttendanceCount(1, 1), targetPercent = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.targetStatus(AttendanceCount(1, 1), targetPercent = 100)
        }
    }

    @Test
    fun bruteForceProof_everyTargetAndCountSatisfiesSkipAndNeedInvariant() {
        for (target in 1..99) {
            for (total in 0..60) {
                for (attended in 0..total) {
                    val count = AttendanceCount(attended = attended, total = total)
                    val status = AttendanceMath.targetStatus(count, targetPercent = target)
                    if (total == 0) {
                        assertEquals(TargetStatus.NoData, status)
                        continue
                    }

                    when (status) {
                        TargetStatus.NoData -> error("Expected OnTrack or Behind when total > 0")
                        is TargetStatus.OnTrack -> {
                            val skip = status.skipAllowance
                            assertTrue(skip >= 0)
                            val atLimit = AttendanceMath.whatIfSkip(count, classes = skip, weight = 1)
                            assertTrue(
                                "Skipping $skip for A=$attended, T=$total, target=$target should stay >= target",
                                atLimit.attended.toLong() * 100 >= target.toLong() * atLimit.total,
                            )
                            val pastLimit = AttendanceMath.whatIfSkip(count, classes = skip + 1, weight = 1)
                            assertTrue(
                                "Skipping ${skip + 1} for A=$attended, T=$total, target=$target should drop < target",
                                pastLimit.attended.toLong() * 100 < target.toLong() * pastLimit.total,
                            )
                        }
                        is TargetStatus.Behind -> {
                            val need = status.classesNeeded
                            assertTrue(need >= 1)
                            val reached = AttendanceMath.whatIfAttend(count, classes = need, weight = 1)
                            assertTrue(
                                "Attending $need for A=$attended, T=$total, target=$target should reach target",
                                reached.attended.toLong() * 100 >= target.toLong() * reached.total,
                            )
                            val oneShort = AttendanceMath.whatIfAttend(count, classes = need - 1, weight = 1)
                            assertTrue(
                                "Attending ${need - 1} for A=$attended, T=$total, target=$target should stay < target",
                                oneShort.attended.toLong() * 100 < target.toLong() * oneShort.total,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun overall_aggregatesPeriodsRatherThanAveragingPercentages() {
        // Subject 1: 1/1 = 100%. Subject 2: 0/9 = 0%. Average = 50%, true aggregate = 1/10 = 10%.
        val overall =
            AttendanceMath.overall(
                listOf(
                    AttendanceCount(attended = 1, total = 1),
                    AttendanceCount(attended = 0, total = 9),
                ),
            )
        assertEquals(AttendanceCount(attended = 1, total = 10), overall)
        assertEquals(10.0, AttendanceMath.percent(overall)!!, 1e-9)
        assertEquals(AttendanceCount.ZERO, AttendanceMath.overall(emptyList()))
    }

    @Test
    fun whatIfAndPartialContribution_computeExpectedTotalsAndStatus() {
        val base = AttendanceCount(attended = 18, total = 22)
        val afterPartial = base + Contribution.of(Answer.PARTIAL, weight = 2)
        assertEquals(AttendanceCount(attended = 19, total = 24), afterPartial)

        val afterSkipTwoWeight2 = AttendanceMath.whatIfSkip(base, classes = 1, weight = 2)
        assertEquals(AttendanceCount(attended = 18, total = 24), afterSkipTwoWeight2)
        assertEquals(TargetStatus.OnTrack(skipAllowance = 0), AttendanceMath.targetStatus(afterSkipTwoWeight2))

        val afterAttendWeight2 = AttendanceMath.whatIfAttend(AttendanceCount(15, 22), classes = 3, weight = 2)
        assertEquals(AttendanceCount(attended = 21, total = 28), afterAttendWeight2)
        assertEquals(TargetStatus.OnTrack(skipAllowance = 0), AttendanceMath.targetStatus(afterAttendWeight2))
    }

    @Test
    fun openingBalanceAndAttendanceCount_enforceInvariants() {
        assertEquals(AttendanceCount(18, 22), AttendanceMath.openingBalance(18, 22))
        assertEquals(AttendanceCount.ZERO, AttendanceMath.openingBalance(0, 0))
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.openingBalance(attended = -1, total = 5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.openingBalance(attended = 6, total = 5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.whatIfSkip(AttendanceCount.ZERO, classes = -1, weight = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.whatIfSkip(AttendanceCount.ZERO, classes = 1, weight = 3)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.whatIfAttend(AttendanceCount.ZERO, classes = -1, weight = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AttendanceMath.whatIfAttend(AttendanceCount.ZERO, classes = 1, weight = 0)
        }
    }

    @Test
    fun bunkCount_countsOnlyBunkedAnswers() {
        val answers =
            listOf(
                Answer.ATTENDED,
                Answer.BUNKED,
                Answer.ABSENT,
                Answer.BUNKED,
                Answer.CANCELLED,
                Answer.HOLIDAY,
            )
        assertEquals(2, AttendanceMath.bunkCount(answers))
        assertEquals(0, AttendanceMath.bunkCount(emptyList()))
    }
}
