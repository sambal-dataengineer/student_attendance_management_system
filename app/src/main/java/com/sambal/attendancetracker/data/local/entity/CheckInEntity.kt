package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "check_ins",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
        ForeignKey(
            entity = ClassSlotEntity::class,
            parentColumns = ["id"],
            childColumns = ["slotId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["subjectId"]),
        Index(value = ["slotId", "localDate"], unique = true),
        Index(value = ["localDate"]),
        Index(value = ["dueAt"]),
    ],
)
data class CheckInEntity(
    @PrimaryKey
    val id: String,
    val subjectId: String,
    val slotId: String?,
    val localDate: String,
    val startTime: Int,
    val endTime: Int,
    val weight: Int,
    val dueAt: Long,
    val status: String,
    val answer: String?,
    val attendedPeriods: Int,
    val isLate: Boolean,
    val notificationSuppressed: Boolean = false,
    val answeredAt: Long?,
    val updatedAt: Long,
    val version: Int,
)
