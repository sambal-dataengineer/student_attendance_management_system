package com.sambal.attendancetracker.domain.model

import java.time.Instant

data class Subject(
    val id: String,
    val semesterId: String,
    val name: String,
    val nameKey: String,
    val archivedAt: Instant? = null,
    val updatedAt: Instant,
    val version: Int = 1,
)

data class OpeningBalance(
    val subjectId: String,
    val attendedPeriods: Int,
    val totalPeriods: Int,
) {
    init {
        require(attendedPeriods >= 0) {
            "Opening attended periods must be >= 0, got $attendedPeriods."
        }
        require(attendedPeriods <= totalPeriods) {
            "Opening attended ($attendedPeriods) cannot exceed opening total ($totalPeriods)."
        }
    }
}

data class SubjectWithBalance(
    val subject: Subject,
    val openingBalance: OpeningBalance?,
)
