package com.sambal.attendancetracker.domain.attendance

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount

private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2

object Contribution {
    /**
     * Converts one check-in's [answer] and [weight] into its period contribution so UI and
     * background workers share identical counting rules.
     */
    fun of(
        answer: Answer,
        weight: Int,
    ): AttendanceCount {
        require(weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
            "Class weight must be 1 or 2, got $weight."
        }
        return when (answer) {
            Answer.ATTENDED -> AttendanceCount(attended = weight, total = weight)
            Answer.PARTIAL -> {
                require(weight == WEIGHT_TWO) {
                    "PARTIAL attendance is only valid for weight-2 classes, got weight $weight."
                }
                // Partial attendance credits 1 of 2 periods; the remaining period counts as absent.
                AttendanceCount(attended = WEIGHT_ONE, total = WEIGHT_TWO)
            }
            Answer.ABSENT, Answer.BUNKED -> AttendanceCount(attended = 0, total = weight)
            Answer.CANCELLED, Answer.HOLIDAY -> AttendanceCount.ZERO
        }
    }
}
