package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.SlotDao
import com.sambal.attendancetracker.data.local.dao.SubjectDao
import com.sambal.attendancetracker.data.local.entity.ClassSlotEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.data.local.mapper.toLocalTime
import com.sambal.attendancetracker.data.local.mapper.toMinutesOfDay
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SlotLimitExceededException
import com.sambal.attendancetracker.domain.model.SlotOverlapException
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.SlotRange
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.schedule.findOverlap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

private const val MIN_WEEKDAY = 0
private const val MAX_WEEKDAY = 6
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2
private const val MAX_SLOTS_PER_WEEKDAY = 12
private const val MAX_SLOTS_TOTAL = 60

class SlotRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val slotDao: SlotDao,
        private val subjectDao: SubjectDao,
        private val clock: Clock,
    ) : SlotRepository {
        constructor(
            database: AttendanceDatabase,
            slotDao: SlotDao,
            subjectDao: SubjectDao,
        ) : this(
            database = database,
            slotDao = slotDao,
            subjectDao = subjectDao,
            clock = Clock.system(AppTime.ZONE_ID),
        )

        override fun observeActiveSlots(): Flow<List<ClassSlot>> =
            slotDao.observeActive().map { entities -> entities.map { it.toDomain() } }

        override fun observeSlotsForWeekday(weekday: Int): Flow<List<ClassSlot>> {
            requireWeekday(weekday)
            return slotDao.observeForWeekday(weekday).map { entities -> entities.map { it.toDomain() } }
        }

        override suspend fun getSlotsForWeekday(weekday: Int): List<ClassSlot> {
            requireWeekday(weekday)
            return slotDao.getForWeekday(weekday).map { it.toDomain() }
        }

        override suspend fun createSlot(
            subjectId: String,
            weekday: Int,
            timeRange: TimeRange,
            weight: Int,
        ): ClassSlot {
            requireWeekday(weekday)
            requireWeight(weight)

            return database.withTransaction {
                requireActiveSubject(subjectId)
                assertSlotLimits(weekday = weekday, excludeSlotId = null, checkTotalCap = true)
                assertNoOverlap(weekday = weekday, candidate = timeRange, ignoreId = null)

                val now = clock.millis()
                val entity =
                    ClassSlotEntity(
                        id = UUID.randomUUID().toString(),
                        subjectId = subjectId,
                        weekday = weekday,
                        startTime = timeRange.start.toMinutesOfDay(),
                        endTime = timeRange.end.toMinutesOfDay(),
                        weight = weight,
                        archivedAt = null,
                        createdAt = now,
                        updatedAt = now,
                        version = 1,
                    )
                slotDao.insert(entity)
                entity.toDomain()
            }
        }

        override suspend fun updateSlot(
            slotId: String,
            weekday: Int,
            timeRange: TimeRange,
            weight: Int,
        ): ClassSlot {
            requireWeekday(weekday)
            requireWeight(weight)

            return database.withTransaction {
                val existing =
                    slotDao.getById(slotId)
                        ?: throw NoSuchElementException("Slot not found: $slotId")
                require(existing.archivedAt == null) { "Cannot update an archived slot." }
                requireActiveSubject(existing.subjectId)
                assertSlotLimits(weekday = weekday, excludeSlotId = slotId, checkTotalCap = false)
                assertNoOverlap(weekday = weekday, candidate = timeRange, ignoreId = slotId)

                val now = clock.millis()
                val updated =
                    existing.copy(
                        weekday = weekday,
                        startTime = timeRange.start.toMinutesOfDay(),
                        endTime = timeRange.end.toMinutesOfDay(),
                        weight = weight,
                        updatedAt = now,
                        version = existing.version + 1,
                    )
                slotDao.update(updated)
                updated.toDomain()
            }
        }

        override suspend fun archiveSlot(slotId: String) {
            database.withTransaction {
                val existing =
                    slotDao.getById(slotId)
                        ?: throw NoSuchElementException("Slot not found: $slotId")
                if (existing.archivedAt == null) {
                    val now = clock.millis()
                    slotDao.update(
                        existing.copy(
                            archivedAt = now,
                            updatedAt = now,
                            version = existing.version + 1,
                        ),
                    )
                }
            }
        }

        private suspend fun requireActiveSubject(subjectId: String) {
            val subject =
                subjectDao.getById(subjectId)
                    ?: throw NoSuchElementException("Subject not found: $subjectId")
            require(subject.archivedAt == null) {
                "Cannot modify a slot for an archived subject."
            }
        }

        private suspend fun assertSlotLimits(
            weekday: Int,
            excludeSlotId: String?,
            checkTotalCap: Boolean,
        ) {
            val weekdayCount = slotDao.countActiveForWeekday(weekday = weekday, excludeSlotId = excludeSlotId)
            if (weekdayCount >= MAX_SLOTS_PER_WEEKDAY) {
                throw SlotLimitExceededException(
                    "Cannot have more than $MAX_SLOTS_PER_WEEKDAY active slots on a single day.",
                )
            }
            if (checkTotalCap && slotDao.countActiveTotal() >= MAX_SLOTS_TOTAL) {
                throw SlotLimitExceededException(
                    "Cannot have more than $MAX_SLOTS_TOTAL active slots in total.",
                )
            }
        }

        private suspend fun assertNoOverlap(
            weekday: Int,
            candidate: TimeRange,
            ignoreId: String?,
        ) {
            val existingRanges =
                slotDao.getActiveSlotRangesForWeekday(weekday).map { row ->
                    SlotRange(
                        id = row.id,
                        subjectLabel = row.subjectName,
                        range = TimeRange(row.startTime.toLocalTime(), row.endTime.toLocalTime()),
                    )
                }
            val conflict = findOverlap(candidate = candidate, existing = existingRanges, ignoreId = ignoreId)
            if (conflict != null) {
                throw SlotOverlapException(conflict)
            }
        }

        private fun requireWeekday(weekday: Int) {
            require(weekday in MIN_WEEKDAY..MAX_WEEKDAY) {
                "Weekday must be within $MIN_WEEKDAY..$MAX_WEEKDAY, got $weekday."
            }
        }

        private fun requireWeight(weight: Int) {
            require(weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
                "Class weight must be $WEIGHT_ONE or $WEIGHT_TWO, got $weight."
            }
        }
    }
