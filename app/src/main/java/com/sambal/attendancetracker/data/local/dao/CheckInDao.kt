package com.sambal.attendancetracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sambal.attendancetracker.data.local.entity.CheckInEntity
import kotlinx.coroutines.flow.Flow

data class SubjectAttendanceRaw(
    val subjectId: String,
    val attended: Int,
    val total: Int,
)

@Dao
@Suppress("TooManyFunctions")
interface CheckInDao {
    @Query("SELECT * FROM check_ins WHERE localDate = :localDate ORDER BY startTime ASC")
    fun observeForDate(localDate: String): Flow<List<CheckInEntity>>

    @Query("SELECT * FROM check_ins WHERE localDate = :localDate ORDER BY startTime ASC")
    suspend fun getForDate(localDate: String): List<CheckInEntity>

    @Query(
        """
        SELECT c.* FROM check_ins c
        INNER JOIN subjects s ON c.subjectId = s.id
        INNER JOIN semesters sem ON s.semesterId = sem.id
        WHERE sem.isCurrent = 1
          AND sem.archivedAt IS NULL
          AND c.answer IS NULL
          AND c.status IN ('NOTIFIED', 'MISSED')
          AND c.dueAt >= :minDueAtMillis
        ORDER BY c.dueAt DESC
        """,
    )
    fun observeAwaitingAnswer(minDueAtMillis: Long): Flow<List<CheckInEntity>>

    @Query(
        """
        SELECT c.* FROM check_ins c
        INNER JOIN subjects s ON c.subjectId = s.id
        WHERE s.semesterId = :semesterId
        ORDER BY c.localDate ASC, c.startTime ASC
        """,
    )
    fun observeForSemester(semesterId: String): Flow<List<CheckInEntity>>

    @Query(
        """
        SELECT c.* FROM check_ins c
        INNER JOIN subjects s ON c.subjectId = s.id
        WHERE s.semesterId = :semesterId
          AND c.localDate >= :startDate
          AND c.localDate <= :endDate
        ORDER BY c.localDate ASC, c.startTime ASC
        """,
    )
    fun observeForSemesterInDateRange(
        semesterId: String,
        startDate: String,
        endDate: String,
    ): Flow<List<CheckInEntity>>

    @Query(
        """
        SELECT
            s.id AS subjectId,
            COALESCE(ob.attendedPeriods, 0) + COALESCE(SUM(
                CASE WHEN c.answer IN ('ATTENDED', 'PARTIAL', 'ABSENT', 'BUNKED')
                     THEN c.attendedPeriods ELSE 0 END
            ), 0) AS attended,
            COALESCE(ob.totalPeriods, 0) + COALESCE(SUM(
                CASE WHEN c.answer IN ('ATTENDED', 'PARTIAL', 'ABSENT', 'BUNKED')
                     THEN c.weight ELSE 0 END
            ), 0) AS total
        FROM subjects s
        LEFT JOIN opening_balances ob ON ob.subjectId = s.id
        LEFT JOIN check_ins c ON c.subjectId = s.id
        WHERE s.semesterId = :semesterId AND s.archivedAt IS NULL
        GROUP BY s.id
        """,
    )
    fun observeSubjectCounts(semesterId: String): Flow<List<SubjectAttendanceRaw>>

    @Query(
        """
        SELECT
            s.id AS subjectId,
            COALESCE(ob.attendedPeriods, 0) + COALESCE(SUM(
                CASE WHEN c.answer IN ('ATTENDED', 'PARTIAL', 'ABSENT', 'BUNKED')
                     THEN c.attendedPeriods ELSE 0 END
            ), 0) AS attended,
            COALESCE(ob.totalPeriods, 0) + COALESCE(SUM(
                CASE WHEN c.answer IN ('ATTENDED', 'PARTIAL', 'ABSENT', 'BUNKED')
                     THEN c.weight ELSE 0 END
            ), 0) AS total
        FROM subjects s
        LEFT JOIN opening_balances ob ON ob.subjectId = s.id
        LEFT JOIN check_ins c ON c.subjectId = s.id
        WHERE s.id = :subjectId
        GROUP BY s.id
        """,
    )
    fun observeSubjectCount(subjectId: String): Flow<SubjectAttendanceRaw?>

    @Query(
        """
        SELECT
            s.id AS subjectId,
            COALESCE(SUM(
                CASE WHEN c.answer IN ('ATTENDED', 'PARTIAL', 'ABSENT', 'BUNKED')
                     THEN c.attendedPeriods ELSE 0 END
            ), 0) AS attended,
            COALESCE(SUM(
                CASE WHEN c.answer IN ('ATTENDED', 'PARTIAL', 'ABSENT', 'BUNKED')
                     THEN c.weight ELSE 0 END
            ), 0) AS total
        FROM subjects s
        LEFT JOIN check_ins c ON c.subjectId = s.id
        WHERE s.semesterId = :semesterId AND s.archivedAt IS NULL
        GROUP BY s.id
        """,
    )
    fun observeTrackedSubjectCounts(semesterId: String): Flow<List<SubjectAttendanceRaw>>

    @Query(
        """
        SELECT * FROM check_ins
        WHERE answer IS NOT NULL
        ORDER BY answeredAt DESC, updatedAt DESC, rowid DESC
        """,
    )
    fun observeAnswered(): Flow<List<CheckInEntity>>

    @Query(
        """
        SELECT * FROM check_ins
        WHERE answer IS NOT NULL AND answeredAt >= :minAnsweredAtMillis
        ORDER BY answeredAt DESC, updatedAt DESC, rowid DESC
        LIMIT 1
        """,
    )
    suspend fun getMostRecentlyAnswered(minAnsweredAtMillis: Long): CheckInEntity?

    @Query("SELECT * FROM check_ins WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CheckInEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: CheckInEntity): Long

    @Update
    suspend fun update(entity: CheckInEntity)

    @Query(
        """
        UPDATE check_ins
        SET notificationSuppressed = 1, updatedAt = :updatedAtMillis, version = version + 1
        WHERE localDate = :localDate
          AND answer IS NULL
          AND dueAt <= :nowMillis
          AND notificationSuppressed = 0
        """,
    )
    suspend fun suppressNotificationsForEndedOnDate(
        localDate: String,
        nowMillis: Long,
        updatedAtMillis: Long,
    )
}
