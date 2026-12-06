package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sambal.attendancetracker.data.local.entity.AttendanceEventEntity
import kotlinx.coroutines.flow.Flow

/** Append-only DAO for attendance_events; no update or delete operations are permitted. */
@Dao
interface AttendanceEventDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AttendanceEventEntity)

    @Query("SELECT * FROM attendance_events WHERE checkInId = :checkInId ORDER BY createdAt DESC")
    fun observeForCheckIn(checkInId: String): Flow<List<AttendanceEventEntity>>

    @Query("SELECT * FROM attendance_events WHERE checkInId = :checkInId ORDER BY createdAt DESC")
    suspend fun getForCheckIn(checkInId: String): List<AttendanceEventEntity>

    @Query("SELECT * FROM attendance_events ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AttendanceEventEntity>>
}
