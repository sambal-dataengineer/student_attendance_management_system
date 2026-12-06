package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "subjects",
    foreignKeys = [
        ForeignKey(
            entity = SemesterEntity::class,
            parentColumns = ["id"],
            childColumns = ["semesterId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["semesterId"]),
        Index(value = ["semesterId", "nameKey"]),
    ],
)
data class SubjectEntity(
    @PrimaryKey
    val id: String,
    val semesterId: String,
    val name: String,
    val nameKey: String,
    val archivedAt: Long?,
    val updatedAt: Long,
    val version: Int,
)
