package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notification_log",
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
    ],
)
data class NotificationLogEntity(
    @PrimaryKey
    val id: String,
    val checkInId: String,
    val scheduledFor: Long,
    val deliveredAt: Long,
)
