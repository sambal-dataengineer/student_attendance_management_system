package com.sambal.attendancetracker.domain.model

import java.time.Instant

enum class EventType {
    ANSWERED,
    CHANGED,
    UNDONE,
    HOLIDAY_APPLIED,
    SYSTEM_EXPIRED,
}

enum class EventSource {
    USER,
    SYSTEM,
}

data class AttendanceEvent(
    val id: String,
    val checkInId: String,
    val eventType: EventType,
    val oldAnswer: Answer?,
    val newAnswer: Answer?,
    val oldAttended: Int?,
    val newAttended: Int?,
    val source: EventSource,
    val createdAt: Instant,
)
