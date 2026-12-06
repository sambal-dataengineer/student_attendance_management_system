package com.sambal.attendancetracker.presentation.components

import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.schedule.TimeRange

data class SlotDisplayItem(
    val id: String,
    val subjectId: String,
    val subjectName: String,
    val weekday: Int,
    val timeRange: TimeRange,
    val formattedTimeRange: String,
    val weight: Int,
)

fun List<ClassSlot>.toDisplayItems(subjects: List<SubjectWithBalance>): List<SlotDisplayItem> {
    val subjectNamesById = subjects.associate { it.subject.id to it.subject.name }
    return sortedBy { it.timeRange.start }.mapNotNull { slot ->
        val subjectName = subjectNamesById[slot.subjectId] ?: return@mapNotNull null
        SlotDisplayItem(
            id = slot.id,
            subjectId = slot.subjectId,
            subjectName = subjectName,
            weekday = slot.weekday,
            timeRange = slot.timeRange,
            formattedTimeRange = TimeFormatter.formatRange12Hour(slot.timeRange),
            weight = slot.weight,
        )
    }
}
