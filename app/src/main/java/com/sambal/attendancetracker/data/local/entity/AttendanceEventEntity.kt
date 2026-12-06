package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "attendance_events",
    foreignKeys = [
        ForeignKey(
            entity = CheckInEntity::class,
            parentColumns = ["id"],
            childColumns = ["checkInId"],
            onDelete = ForeignKey.NO_ACTION,
        ),
    ],
    indices = [
        Index(value = ["checkInId"]),
        Index(value = ["createdAt"]),
    ],
)
data class AttendanceEventEntity(
    @PrimaryKey
    val id: String,
    val checkInId: String,
    val eventType: String,
    val oldAnswer: String?,
    val newAnswer: String?,
    val oldAttended: Int?,
    val newAttended: Int?,
    val source: String,
    val createdAt: Long,
)
