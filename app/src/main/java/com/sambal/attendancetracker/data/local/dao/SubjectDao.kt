package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.sambal.attendancetracker.data.local.entity.OpeningBalanceEntity
import com.sambal.attendancetracker.data.local.entity.SubjectEntity
import kotlinx.coroutines.flow.Flow

data class SubjectWithBalanceRow(
    @Embedded
    val subject: SubjectEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "subjectId",
    )
    val openingBalance: OpeningBalanceEntity?,
)

@Dao
@Suppress("TooManyFunctions")
interface SubjectDao {
    @Transaction
    @Query("SELECT * FROM subjects WHERE semesterId = :semesterId AND archivedAt IS NULL ORDER BY nameKey ASC")
    fun observeActiveWithBalance(semesterId: String): Flow<List<SubjectWithBalanceRow>>

    @Transaction
    @Query("SELECT * FROM subjects WHERE semesterId = :semesterId ORDER BY nameKey ASC")
    fun observeAllWithBalance(semesterId: String): Flow<List<SubjectWithBalanceRow>>

    @Transaction
    @Query("SELECT * FROM subjects ORDER BY nameKey ASC")
    fun observeAllAcrossSemesters(): Flow<List<SubjectWithBalanceRow>>

    @Query("SELECT * FROM subjects WHERE semesterId = :semesterId AND archivedAt IS NULL ORDER BY nameKey ASC")
    suspend fun getActiveBySemester(semesterId: String): List<SubjectEntity>

    @Transaction
    @Query("SELECT * FROM subjects WHERE id = :subjectId LIMIT 1")
    fun observeWithBalance(subjectId: String): Flow<SubjectWithBalanceRow?>

    @Query(
        """
        SELECT * FROM subjects
        WHERE semesterId = :semesterId AND nameKey = :nameKey AND archivedAt IS NULL
        LIMIT 1
        """,
    )
    suspend fun findActiveByNameKey(
        semesterId: String,
        nameKey: String,
    ): SubjectEntity?

    @Query("SELECT COUNT(*) FROM subjects WHERE semesterId = :semesterId AND archivedAt IS NULL")
    suspend fun countActiveInSemester(semesterId: String): Int

    @Query("SELECT * FROM subjects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SubjectEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: SubjectEntity)

    @Update
    suspend fun update(entity: SubjectEntity)

    @Upsert
    suspend fun upsertOpeningBalance(entity: OpeningBalanceEntity)

    @Query("SELECT * FROM opening_balances WHERE subjectId = :subjectId LIMIT 1")
    suspend fun getOpeningBalance(subjectId: String): OpeningBalanceEntity?
}
