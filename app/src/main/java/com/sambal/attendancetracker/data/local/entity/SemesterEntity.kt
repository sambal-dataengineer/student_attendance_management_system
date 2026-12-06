package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "semesters",
    indices = [
        Index(value = ["isCurrent"]),
        Index(value = ["archivedAt"]),
    ],
)
data class SemesterEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val startedOn: String,
    val endedOn: String?,
    val isCurrent: Boolean,
    val updatedAt: Long,
    val version: Int,
    val archivedAt: Long?,
)
