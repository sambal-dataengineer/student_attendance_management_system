package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "holidays",
    indices = [
        Index(value = ["holidayDate"], unique = true),
    ],
)
data class HolidayEntity(
    @PrimaryKey
    val id: String,
    val holidayDate: String,
    val createdAt: Long,
    val updatedAt: Long,
    val version: Int,
)
