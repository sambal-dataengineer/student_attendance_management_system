package com.sambal.attendancetracker.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "opening_balances",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class OpeningBalanceEntity(
    @PrimaryKey
    val subjectId: String,
    val attendedPeriods: Int,
    val totalPeriods: Int,
    val updatedAt: Long,
    val version: Int,
)
