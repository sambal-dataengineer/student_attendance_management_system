package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sambal.attendancetracker.data.local.entity.SemesterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterDao {
    @Query("SELECT * FROM semesters WHERE isCurrent = 1 AND archivedAt IS NULL LIMIT 1")
    fun observeCurrent(): Flow<SemesterEntity?>

    @Query("SELECT * FROM semesters WHERE isCurrent = 1 AND archivedAt IS NULL LIMIT 1")
    suspend fun getCurrent(): SemesterEntity?

    @Query("SELECT * FROM semesters WHERE archivedAt IS NULL ORDER BY startedOn DESC, updatedAt DESC")
    fun observeActive(): Flow<List<SemesterEntity>>

    @Query("SELECT * FROM semesters WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SemesterEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: SemesterEntity)

    @Update
    suspend fun update(entity: SemesterEntity)

    @Query("UPDATE semesters SET isCurrent = 0, version = version + 1, updatedAt = :updatedAt WHERE isCurrent = 1")
    suspend fun clearCurrentFlags(updatedAt: Long)
}
