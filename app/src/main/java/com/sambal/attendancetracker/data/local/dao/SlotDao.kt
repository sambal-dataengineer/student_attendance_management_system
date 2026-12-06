package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sambal.attendancetracker.data.local.entity.ClassSlotEntity
import kotlinx.coroutines.flow.Flow

data class SlotWithSubjectLabel(
    val id: String,
    val subjectName: String,
    val startTime: Int,
    val endTime: Int,
)

@Dao
interface SlotDao {
    @Query(
        """
        SELECT cs.* FROM class_slots cs
        INNER JOIN subjects s ON cs.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE cs.archivedAt IS NULL AND s.archivedAt IS NULL AND sem.isCurrent = 1 AND sem.archivedAt IS NULL
        ORDER BY cs.weekday ASC, cs.startTime ASC
        """,
    )
    fun observeActive(): Flow<List<ClassSlotEntity>>

    @Query(
        """
        SELECT cs.* FROM class_slots cs
        INNER JOIN subjects s ON cs.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE cs.weekday = :weekday
          AND cs.archivedAt IS NULL
          AND s.archivedAt IS NULL
          AND sem.isCurrent = 1
          AND sem.archivedAt IS NULL
        ORDER BY cs.startTime ASC
        """,
    )
    fun observeForWeekday(weekday: Int): Flow<List<ClassSlotEntity>>

    @Query(
        """
        SELECT cs.* FROM class_slots cs
        INNER JOIN subjects s ON cs.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE cs.weekday = :weekday
          AND cs.archivedAt IS NULL
          AND s.archivedAt IS NULL
          AND sem.isCurrent = 1
          AND sem.archivedAt IS NULL
        ORDER BY cs.startTime ASC
        """,
    )
    suspend fun getForWeekday(weekday: Int): List<ClassSlotEntity>

    @Query(
        """
        SELECT cs.id AS id, s.name AS subjectName, cs.startTime AS startTime, cs.endTime AS endTime
        FROM class_slots cs
        INNER JOIN subjects s ON cs.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE cs.weekday = :weekday
          AND cs.archivedAt IS NULL
          AND s.archivedAt IS NULL
          AND sem.isCurrent = 1
          AND sem.archivedAt IS NULL
        ORDER BY cs.startTime ASC
        """,
    )
    suspend fun getActiveSlotRangesForWeekday(weekday: Int): List<SlotWithSubjectLabel>

    @Query(
        """
        SELECT COUNT(*) FROM class_slots cs
        INNER JOIN subjects s ON cs.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE cs.weekday = :weekday
          AND cs.archivedAt IS NULL
          AND s.archivedAt IS NULL
          AND sem.isCurrent = 1
          AND sem.archivedAt IS NULL
          AND (:excludeSlotId IS NULL OR cs.id != :excludeSlotId)
        """,
    )
    suspend fun countActiveForWeekday(
        weekday: Int,
        excludeSlotId: String?,
    ): Int

    @Query(
        """
        SELECT COUNT(*) FROM class_slots cs
        INNER JOIN subjects s ON cs.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE cs.archivedAt IS NULL AND s.archivedAt IS NULL AND sem.isCurrent = 1 AND sem.archivedAt IS NULL
        """,
    )
    suspend fun countActiveTotal(): Int

    @Query(
        """
        SELECT * FROM class_slots
        WHERE subjectId = :subjectId AND archivedAt IS NULL
        ORDER BY weekday ASC, startTime ASC
        """,
    )
    suspend fun getActiveBySubjectId(subjectId: String): List<ClassSlotEntity>

    @Query("SELECT * FROM class_slots WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ClassSlotEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ClassSlotEntity)

    @Update
    suspend fun update(entity: ClassSlotEntity)

    @Query(
        """
        UPDATE class_slots
        SET archivedAt = :archivedAt, version = version + 1, updatedAt = :archivedAt
        WHERE subjectId = :subjectId AND archivedAt IS NULL
        """,
    )
    suspend fun archiveBySubjectId(
        subjectId: String,
        archivedAt: Long,
    )
}
