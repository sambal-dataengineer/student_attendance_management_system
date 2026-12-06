package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.sambal.attendancetracker.data.local.entity.HolidayEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HolidayDao {
    @Query("SELECT * FROM holidays ORDER BY holidayDate ASC")
    fun observeAll(): Flow<List<HolidayEntity>>

    @Query("SELECT * FROM holidays WHERE holidayDate = :holidayDate LIMIT 1")
    suspend fun getByDate(holidayDate: String): HolidayEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: HolidayEntity): Long

    @Query("DELETE FROM holidays WHERE holidayDate = :holidayDate")
    suspend fun deleteByDate(holidayDate: String)
}
