package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sambal.attendancetracker.data.local.entity.NotificationLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationLogDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: NotificationLogEntity)

    @Query("SELECT * FROM notification_log WHERE checkInId = :checkInId ORDER BY deliveredAt DESC")
    suspend fun getForCheckIn(checkInId: String): List<NotificationLogEntity>

    @Query("SELECT * FROM notification_log ORDER BY deliveredAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<NotificationLogEntity>>
}
