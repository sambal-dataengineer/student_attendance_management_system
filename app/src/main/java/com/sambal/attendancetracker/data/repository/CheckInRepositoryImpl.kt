package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.AttendanceEventDao
import com.sambal.attendancetracker.data.local.dao.CheckInDao
import com.sambal.attendancetracker.data.local.entity.AttendanceEventEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.data.local.mapper.toEntity
import com.sambal.attendancetracker.domain.attendance.Contribution
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

@Suppress("TooManyFunctions")
class CheckInRepositoryImpl internal constructor(
    private val database: AttendanceDatabase,
    private val checkInDao: CheckInDao,
    private val attendanceEventDao: AttendanceEventDao,
    private val clock: Clock,
    private val onBeforeEventInsert: () -> Unit = {},
) : CheckInRepository {
    @Inject
    constructor(
        database: AttendanceDatabase,
        checkInDao: CheckInDao,
        attendanceEventDao: AttendanceEventDao,
        clock: Clock,
    ) : this(
        database = database,
        checkInDao = checkInDao,
        attendanceEventDao = attendanceEventDao,
        clock = clock,
        onBeforeEventInsert = {},
    )

    constructor(
        database: AttendanceDatabase,
        checkInDao: CheckInDao,
        attendanceEventDao: AttendanceEventDao,
        onBeforeEventInsert: () -> Unit = {},
    ) : this(
        database = database,
        checkInDao = checkInDao,
        attendanceEventDao = attendanceEventDao,
        clock = Clock.system(AppTime.ZONE_ID),
        onBeforeEventInsert = onBeforeEventInsert,
    )

    override fun observeForDate(localDate: LocalDate): Flow<List<CheckIn>> =
        checkInDao.observeForDate(localDate.toString()).map { entities -> entities.map { it.toDomain() } }

    override fun observeAwaitingAnswer(minDueAt: Instant): Flow<List<CheckIn>> =
        checkInDao.observeAwaitingAnswer(minDueAt.toEpochMilli()).map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeSubjectCounts(semesterId: String): Flow<Map<String, AttendanceCount>> =
        checkInDao.observeSubjectCounts(semesterId).map { rows ->
            rows.associate { row ->
                row.subjectId to AttendanceCount(attended = row.attended, total = row.total)
            }
        }

    override fun observeSubjectCount(subjectId: String): Flow<AttendanceCount?> =
        checkInDao.observeSubjectCount(subjectId).map { row ->
            row?.let { AttendanceCount(attended = it.attended, total = it.total) }
        }

    override fun observeTrackedSubjectCounts(semesterId: String): Flow<Map<String, AttendanceCount>> =
        checkInDao.observeTrackedSubjectCounts(semesterId).map { rows ->
            rows.associate { row ->
                row.subjectId to AttendanceCount(attended = row.attended, total = row.total)
            }
        }

    override fun observeAnswered(): Flow<List<CheckIn>> =
        checkInDao.observeAnswered().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getMostRecentlyAnswered(minAnsweredAt: Instant): CheckIn? =
        checkInDao.getMostRecentlyAnswered(minAnsweredAt.toEpochMilli())?.toDomain()

    override suspend fun getById(checkInId: String): CheckIn? = checkInDao.getById(checkInId)?.toDomain()

    override suspend fun insertIdempotently(checkIn: CheckIn): Boolean =
        checkInDao.insertIgnore(checkIn.toEntity()) != -1L

    override suspend fun answerCheckIn(
        checkInId: String,
        answer: Answer,
        source: EventSource,
        answeredAt: Instant,
    ): CheckIn =
        database.withTransaction {
            val existing =
                checkInDao.getById(checkInId)
                    ?: throw NoSuchElementException("Check-in not found: $checkInId")
            val contribution = Contribution.of(answer = answer, weight = existing.weight)
            val now = clock.millis()
            val oldAnswer = existing.answer?.let(Answer::valueOf)
            val oldAttended = if (oldAnswer != null) existing.attendedPeriods else null
            val updated =
                existing.copy(
                    answer = answer.name,
                    attendedPeriods = contribution.attended,
                    answeredAt = answeredAt.toEpochMilli(),
                    updatedAt = now,
                    version = existing.version + 1,
                )
            checkInDao.update(updated)
            // Test hook runs inside the transaction before inserting the audit event.
            onBeforeEventInsert()
            val eventType =
                when {
                    answer == Answer.HOLIDAY -> EventType.HOLIDAY_APPLIED
                    oldAnswer == null -> EventType.ANSWERED
                    else -> EventType.CHANGED
                }
            attendanceEventDao.insert(
                AttendanceEventEntity(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkInId,
                    eventType = eventType.name,
                    oldAnswer = oldAnswer?.name,
                    newAnswer = answer.name,
                    oldAttended = oldAttended,
                    newAttended = contribution.attended,
                    source = source.name,
                    createdAt = now,
                ),
            )
            updated.toDomain()
        }

    override suspend fun undoCheckIn(
        checkInId: String,
        source: EventSource,
    ): CheckIn =
        database.withTransaction {
            val existing =
                checkInDao.getById(checkInId)
                    ?: throw NoSuchElementException("Check-in not found: $checkInId")
            val oldAnswer =
                existing.answer?.let(Answer::valueOf)
                    ?: throw IllegalStateException("Cannot undo an unanswered check-in: $checkInId")
            val now = clock.millis()
            val updated =
                existing.copy(
                    answer = null,
                    attendedPeriods = 0,
                    answeredAt = null,
                    updatedAt = now,
                    version = existing.version + 1,
                )
            checkInDao.update(updated)
            onBeforeEventInsert()
            attendanceEventDao.insert(
                AttendanceEventEntity(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkInId,
                    eventType = EventType.UNDONE.name,
                    oldAnswer = oldAnswer.name,
                    newAnswer = null,
                    oldAttended = existing.attendedPeriods,
                    newAttended = null,
                    source = source.name,
                    createdAt = now,
                ),
            )
            updated.toDomain()
        }

    override fun observeForSemester(semesterId: String): Flow<List<CheckIn>> =
        checkInDao.observeForSemester(semesterId).map { entities -> entities.map { it.toDomain() } }

    override fun observeForSemesterInDateRange(
        semesterId: String,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<List<CheckIn>> =
        checkInDao
            .observeForSemesterInDateRange(
                semesterId = semesterId,
                startDate = startDate.toString(),
                endDate = endDate.toString(),
            ).map { entities -> entities.map { it.toDomain() } }

    override suspend fun updateStatus(
        checkInId: String,
        status: CheckInStatus,
        isLate: Boolean,
    ): CheckIn =
        database.withTransaction {
            val existing =
                checkInDao.getById(checkInId)
                    ?: throw NoSuchElementException("Check-in not found: $checkInId")
            val now = clock.millis()
            val updated =
                existing.copy(
                    status = status.name,
                    isLate = isLate,
                    updatedAt = now,
                    version = existing.version + 1,
                )
            checkInDao.update(updated)
            updated.toDomain()
        }

    override suspend fun suppressNotificationsForEndedOnDate(
        date: LocalDate,
        now: Instant,
    ) {
        checkInDao.suppressNotificationsForEndedOnDate(
            localDate = date.toString(),
            nowMillis = now.toEpochMilli(),
            updatedAtMillis = now.toEpochMilli(),
        )
    }
}
