package com.sambal.attendancetracker.domain.attendance

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus

private const val DEFAULT_TARGET_PERCENT = 75
private const val MIN_TARGET_PERCENT = 1
private const val MAX_TARGET_PERCENT = 99
private const val PERCENT_SCALE = 100
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2

object AttendanceMath {
    /**
     * Returns the percentage for [count], or null when total is 0 so callers render "no data yet".
     */
    fun percent(count: AttendanceCount): Double? =
        if (count.total == 0) {
            null
        } else {
            count.attended * PERCENT_SCALE.toDouble() / count.total
        }

    /**
     * Computes target status using exact integer math so floating-point rounding never misleads users.
     */
    fun targetStatus(
        count: AttendanceCount,
        targetPercent: Int = DEFAULT_TARGET_PERCENT,
    ): TargetStatus {
        require(targetPercent in MIN_TARGET_PERCENT..MAX_TARGET_PERCENT) {
            "Target percent must be between $MIN_TARGET_PERCENT and $MAX_TARGET_PERCENT, " +
                "got $targetPercent."
        }
        if (count.total == 0) return TargetStatus.NoData

        // Scale to Long integer hundredths so exact boundaries (e.g. 75% of 4 = 3) never suffer FP drift.
        val attendedScaled = count.attended.toLong() * PERCENT_SCALE
        val requiredScaled = targetPercent.toLong() * count.total

        return if (attendedScaled >= requiredScaled) {
            val skipAllowance = ((attendedScaled - requiredScaled) / targetPercent).toInt()
            TargetStatus.OnTrack(skipAllowance = skipAllowance)
        } else {
            val deficit = requiredScaled - attendedScaled
            val complement = (PERCENT_SCALE - targetPercent).toLong()
            val classesNeeded = ((deficit + complement - 1) / complement).toInt()
            TargetStatus.Behind(classesNeeded = classesNeeded)
        }
    }

    /**
     * Aggregates [counts] across subjects because overall attendance is total A / total T, not an
     * average of per-subject percentages.
     */
    fun overall(counts: List<AttendanceCount>): AttendanceCount =
        counts.fold(AttendanceCount.ZERO, AttendanceCount::plus)

    /**
     * Validates an opening balance in periods so initial counts cannot violate 0 <= attended <= total.
     */
    fun openingBalance(
        attended: Int,
        total: Int,
    ): AttendanceCount = AttendanceCount(attended = attended, total = total)

    /**
     * Counts how many check-ins were marked as bunked for the stats bunk-count display.
     */
    fun bunkCount(answers: Iterable<Answer>): Int = answers.count { it == Answer.BUNKED }

    /**
     * Projects [count] after skipping [classes] of [weight] so the what-if calculator reuses core math.
     */
    fun whatIfSkip(
        count: AttendanceCount,
        classes: Int,
        weight: Int = WEIGHT_ONE,
    ): AttendanceCount {
        require(classes >= 0) { "Classes to skip must be >= 0, got $classes." }
        require(weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
            "Class weight must be 1 or 2, got $weight."
        }
        return AttendanceCount(
            attended = count.attended,
            total = count.total + classes * weight,
        )
    }

    /**
     * Projects [count] after attending [classes] of [weight] so the what-if calculator reuses core math.
     */
    fun whatIfAttend(
        count: AttendanceCount,
        classes: Int,
        weight: Int = WEIGHT_ONE,
    ): AttendanceCount {
        require(classes >= 0) { "Classes to attend must be >= 0, got $classes." }
        require(weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
            "Class weight must be 1 or 2, got $weight."
        }
        val addedPeriods = classes * weight
        return AttendanceCount(
            attended = count.attended + addedPeriods,
            total = count.total + addedPeriods,
        )
    }
}
