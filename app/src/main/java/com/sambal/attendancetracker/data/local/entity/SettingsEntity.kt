package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey
    val id: Int = SINGLE_ROW_ID,
    val periodMinutes: Int,
    val targetPercent: Int,
    val setupState: String,
    val setupNextWeekday: Int,
    val updatedAt: Long,
    val version: Int = 1,
) {
    companion object {
        const val SINGLE_ROW_ID = 1
    }
}
