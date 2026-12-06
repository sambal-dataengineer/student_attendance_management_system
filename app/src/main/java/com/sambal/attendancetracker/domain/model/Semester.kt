package com.sambal.attendancetracker.domain.model

import java.time.Instant
import java.time.LocalDate

data class Semester(
    val id: String,
    val name: String,
    val startedOn: LocalDate,
    val endedOn: LocalDate? = null,
    val isCurrent: Boolean,
    val updatedAt: Instant,
    val version: Int = 1,
    val archivedAt: Instant? = null,
)
