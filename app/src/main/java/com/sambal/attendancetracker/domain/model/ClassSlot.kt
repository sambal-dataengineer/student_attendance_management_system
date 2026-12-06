package com.sambal.attendancetracker.domain.model

import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.Instant

private const val MIN_WEEKDAY = 0
private const val MAX_WEEKDAY = 6
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2

data class ClassSlot(
    val id: String,
    val subjectId: String,
    val weekday: Int,
    val timeRange: TimeRange,
    val weight: Int,
    val archivedAt: Instant? = null,
    val updatedAt: Instant,
    val createdAt: Instant = updatedAt,
    val version: Int = 1,
) {
    init {
        require(weekday in MIN_WEEKDAY..MAX_WEEKDAY) {
            "Weekday must be within $MIN_WEEKDAY..$MAX_WEEKDAY, got $weekday."
        }
        require(weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
            "Class weight must be $WEIGHT_ONE or $WEIGHT_TWO, got $weight."
        }
    }
}
