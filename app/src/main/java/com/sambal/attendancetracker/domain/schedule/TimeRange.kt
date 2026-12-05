package com.sambal.attendancetracker.domain.schedule

import java.time.Duration
import java.time.LocalTime

data class TimeRange(
    val start: LocalTime,
    val end: LocalTime,
) {
    init {
        require(end.isAfter(start)) {
            "End time ($end) must be strictly after start time ($start)."
        }
    }

    val durationMinutes: Int
        get() = Duration.between(start, end).toMinutes().toInt()
}

data class SlotRange(
    val id: String,
    val subjectLabel: String,
    val range: TimeRange,
)

/**
 * Checks whether half-open intervals [a] and [b] overlap so touching back-to-back slots are allowed.
 */
fun overlaps(
    a: TimeRange,
    b: TimeRange,
): Boolean = a.start.isBefore(b.end) && b.start.isBefore(a.end)

/**
 * Returns the first slot overlapping [candidate], ignoring [ignoreId] so edits do not clash with
 * themselves.
 */
fun findOverlap(
    candidate: TimeRange,
    existing: List<SlotRange>,
    ignoreId: String? = null,
): SlotRange? = existing.firstOrNull { slot -> slot.id != ignoreId && overlaps(candidate, slot.range) }
