package com.sambal.attendancetracker.domain.model

import java.time.Instant
import java.time.LocalDate

data class Holiday(
    val id: String,
    val holidayDate: LocalDate,
    val createdAt: Instant,
)

data class NotificationLogEntry(
    val id: String,
    val checkInId: String,
    val scheduledFor: Instant,
    val deliveredAt: Instant,
)
