package com.sambal.attendancetracker.domain.model

import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.Instant
import java.time.LocalDate

private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2

enum class CheckInStatus {
    SCHEDULED,
    NOTIFIED,
    MISSED,
    SKIPPED,
}

data class CheckIn(
    val id: String,
    val subjectId: String,
    val slotId: String?,
    val localDate: LocalDate,
    val timeRange: TimeRange,
    val weight: Int,
    val dueAt: Instant,
    val status: CheckInStatus,
    val answer: Answer? = null,
    val attendedPeriods: Int = 0,
    val isLate: Boolean = false,
    val notificationSuppressed: Boolean = false,
    val answeredAt: Instant? = null,
    val updatedAt: Instant,
    val version: Int = 1,
) {
    init {
        require(weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
            "Check-in weight must be $WEIGHT_ONE or $WEIGHT_TWO, got $weight."
        }
        require(attendedPeriods in 0..weight) {
            "Attended periods ($attendedPeriods) must be within 0..$weight."
        }
    }
}
