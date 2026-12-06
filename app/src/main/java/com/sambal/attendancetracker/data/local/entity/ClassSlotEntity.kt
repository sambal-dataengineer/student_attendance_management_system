package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "class_slots",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["subjectId"]),
        Index(value = ["weekday", "startTime"]),
    ],
)
data class ClassSlotEntity(
    @PrimaryKey
    val id: String,
    val subjectId: String,
    val weekday: Int,
    val startTime: Int,
    val endTime: Int,
    val weight: Int,
    val archivedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val version: Int,
)
