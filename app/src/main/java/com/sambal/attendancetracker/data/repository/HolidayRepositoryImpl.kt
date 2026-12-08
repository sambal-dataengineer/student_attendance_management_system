package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.AttendanceEventDao
import com.sambal.attendancetracker.data.local.dao.CheckInDao
import com.sambal.attendancetracker.data.local.dao.HolidayDao
import com.sambal.attendancetracker.data.local.entity.AttendanceEventEntity
import com.sambal.attendancetracker.data.local.entity.HolidayEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.domain.calendar.HolidayEditability
import com.sambal.attendancetracker.domain.calendar.canEditHoliday
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.Holiday
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.MarkHolidayPersistenceResult
import com.sambal.attendancetracker.domain.repository.RemoveHolidayPersistenceResult
import com.sambal.attendancetracker.domain.schedule.AppTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

class HolidayRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val holidayDao: HolidayDao,
        private val checkInDao: CheckInDao,
        private val attendanceEventDao: AttendanceEventDao,
        private val clock: Clock,
    ) : HolidayRepository {
        constructor(
            database: AttendanceDatabase,
            holidayDao: HolidayDao,
            clock: Clock = Clock.system(AppTime.ZONE_ID),
        ) : this(
            database = database,
            holidayDao = holidayDao,
            checkInDao = database.checkInDao(),
            attendanceEventDao = database.attendanceEventDao(),
            clock = clock,
        )

        override fun observeAll(): Flow<List<Holiday>> =
            holidayDao.observeAll().map { entities -> entities.map { it.toDomain() } }

        override suspend fun isHoliday(date: LocalDate): Boolean = holidayDao.getByDate(date.toString()) != null

        override suspend fun addHoliday(date: LocalDate): Holiday =
            database.withTransaction {
                val dateKey = date.toString()
                val existing = holidayDao.getByDate(dateKey)
                if (existing != null) {
                    existing.toDomain()
                } else {
                    val now = clock.millis()
                    val entity =
                        HolidayEntity(
                            id = UUID.randomUUID().toString(),
                            holidayDate = dateKey,
                            createdAt = now,
                            updatedAt = now,
                            version = 1,
                        )
                    holidayDao.insertIgnore(entity)
                    (holidayDao.getByDate(dateKey) ?: entity).toDomain()
                }
            }

        override suspend fun removeHoliday(date: LocalDate) {
            holidayDao.deleteByDate(date.toString())
        }

        override suspend fun markHolidayDate(
            date: LocalDate,
            now: Instant,
        ): MarkHolidayPersistenceResult =
            database.withTransaction {
                val dateKey = date.toString()
                val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
                val dateCheckIns = checkInDao.getForDate(dateKey)
                val hasAnswerOnDate =
                    dateCheckIns.any { it.answer != null && it.answer != Answer.HOLIDAY.name }

                when (canEditHoliday(date = date, today = today, hasAnswerOnDate = hasAnswerOnDate)) {
                    HolidayEditability.LOCKED_PAST -> MarkHolidayPersistenceResult.LockedPast
                    HolidayEditability.LOCKED_ANSWERED -> MarkHolidayPersistenceResult.LockedAnswered
                    HolidayEditability.ALLOWED ->
                        persistHolidayAndResolveCheckIns(
                            dateKey = dateKey,
                            dateCheckIns = dateCheckIns,
                            nowMillis = now.toEpochMilli(),
                        )
                }
            }

        private suspend fun persistHolidayAndResolveCheckIns(
            dateKey: String,
            dateCheckIns: List<com.sambal.attendancetracker.data.local.entity.CheckInEntity>,
            nowMillis: Long,
        ): MarkHolidayPersistenceResult.Marked {
            val existing = holidayDao.getByDate(dateKey)
            val holiday =
                existing ?: HolidayEntity(
                    id = UUID.randomUUID().toString(),
                    holidayDate = dateKey,
                    createdAt = nowMillis,
                    updatedAt = nowMillis,
                    version = 1,
                ).also { created -> holidayDao.insertIgnore(created) }
            val persistedHoliday = existing ?: (holidayDao.getByDate(dateKey) ?: holiday)

            val resolvedIds = mutableListOf<String>()
            for (checkIn in dateCheckIns.filter { it.answer == null }) {
                checkInDao.update(
                    checkIn.copy(
                        answer = Answer.HOLIDAY.name,
                        attendedPeriods = 0,
                        answeredAt = nowMillis,
                        updatedAt = nowMillis,
                        version = checkIn.version + 1,
                    ),
                )
                attendanceEventDao.insert(
                    AttendanceEventEntity(
                        id = UUID.randomUUID().toString(),
                        checkInId = checkIn.id,
                        eventType = EventType.HOLIDAY_APPLIED.name,
                        oldAnswer = null,
                        newAnswer = Answer.HOLIDAY.name,
                        oldAttended = null,
                        newAttended = 0,
                        source = EventSource.SYSTEM.name,
                        createdAt = nowMillis,
                    ),
                )
                resolvedIds.add(checkIn.id)
            }

            return MarkHolidayPersistenceResult.Marked(
                holiday = persistedHoliday.toDomain(),
                newlyMarked = existing == null,
                resolvedCheckInIds = resolvedIds,
            )
        }

        override suspend fun removeHolidayDate(
            date: LocalDate,
            now: Instant,
        ): RemoveHolidayPersistenceResult =
            database.withTransaction {
                val dateKey = date.toString()
                val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
                val dateCheckIns = checkInDao.getForDate(dateKey)
                val hasAnswerOnDate =
                    dateCheckIns.any { it.answer != null && it.answer != Answer.HOLIDAY.name }

                when (canEditHoliday(date = date, today = today, hasAnswerOnDate = hasAnswerOnDate)) {
                    HolidayEditability.LOCKED_PAST -> RemoveHolidayPersistenceResult.LockedPast
                    HolidayEditability.LOCKED_ANSWERED -> RemoveHolidayPersistenceResult.LockedAnswered
                    HolidayEditability.ALLOWED -> {
                        val nowMillis = now.toEpochMilli()
                        holidayDao.deleteByDate(dateKey)

                        val holidayCheckIns =
                            dateCheckIns.filter { it.answer == Answer.HOLIDAY.name }
                        for (checkIn in holidayCheckIns) {
                            checkInDao.update(
                                checkIn.copy(
                                    answer = null,
                                    attendedPeriods = 0,
                                    answeredAt = null,
                                    notificationSuppressed = true,
                                    updatedAt = nowMillis,
                                    version = checkIn.version + 1,
                                ),
                            )
                            attendanceEventDao.insert(
                                AttendanceEventEntity(
                                    id = UUID.randomUUID().toString(),
                                    checkInId = checkIn.id,
                                    eventType = EventType.UNDONE.name,
                                    oldAnswer = Answer.HOLIDAY.name,
                                    newAnswer = null,
                                    oldAttended = checkIn.attendedPeriods,
                                    newAttended = null,
                                    source = EventSource.SYSTEM.name,
                                    createdAt = nowMillis,
                                ),
                            )
                        }
                        RemoveHolidayPersistenceResult.Removed(reopenedCount = holidayCheckIns.size)
                    }
                }
            }
    }
