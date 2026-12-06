package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.SemesterDao
import com.sambal.attendancetracker.data.local.dao.SlotDao
import com.sambal.attendancetracker.data.local.dao.SubjectDao
import com.sambal.attendancetracker.data.local.entity.ClassSlotEntity
import com.sambal.attendancetracker.data.local.entity.SemesterEntity
import com.sambal.attendancetracker.data.local.entity.SubjectEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

private const val DEFAULT_SEMESTER_NAME = "Semester 1"

class SemesterRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val semesterDao: SemesterDao,
        private val subjectDao: SubjectDao,
        private val slotDao: SlotDao,
        private val clock: Clock,
    ) : SemesterRepository {
        constructor(
            database: AttendanceDatabase,
            semesterDao: SemesterDao,
            clock: Clock = Clock.system(AppTime.ZONE_ID),
        ) : this(
            database = database,
            semesterDao = semesterDao,
            subjectDao = database.subjectDao(),
            slotDao = database.slotDao(),
            clock = clock,
        )

        override fun observeCurrentSemester(): Flow<Semester?> =
            semesterDao.observeCurrent().map { entity -> entity?.toDomain() }

        override fun observeActiveSemesters(): Flow<List<Semester>> =
            semesterDao.observeActive().map { entities -> entities.map { it.toDomain() } }

        override suspend fun getOrCreateCurrentSemester(): Semester =
            database.withTransaction {
                val existing = semesterDao.getCurrent()
                if (existing != null) {
                    existing.toDomain()
                } else {
                    val now = clock.millis()
                    val entity =
                        SemesterEntity(
                            id = UUID.randomUUID().toString(),
                            name = DEFAULT_SEMESTER_NAME,
                            startedOn = clock.currentAppDate().toString(),
                            endedOn = null,
                            isCurrent = true,
                            updatedAt = now,
                            version = 1,
                            archivedAt = null,
                        )
                    semesterDao.insert(entity)
                    entity.toDomain()
                }
            }

        override suspend fun startNewSemester(
            name: String,
            startedOn: LocalDate,
        ): Semester =
            startNewSemester(
                name = name,
                startedOn = startedOn,
                copyTimetable = false,
                createdAt = clock.instant(),
            )

        override suspend fun startNewSemester(
            name: String,
            startedOn: LocalDate,
            copyTimetable: Boolean,
            createdAt: Instant,
        ): Semester {
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty()) { "Semester name cannot be blank." }
            return database.withTransaction {
                val now = createdAt.toEpochMilli()
                val previous = semesterDao.getCurrent()
                if (previous != null) {
                    semesterDao.update(
                        previous.copy(
                            endedOn = previous.endedOn ?: startedOn.toString(),
                            isCurrent = false,
                            updatedAt = now,
                            version = previous.version + 1,
                        ),
                    )
                }
                // Clear any stray current flags so the single-current-semester invariant always holds.
                semesterDao.clearCurrentFlags(now)
                val created =
                    SemesterEntity(
                        id = UUID.randomUUID().toString(),
                        name = trimmedName,
                        startedOn = startedOn.toString(),
                        endedOn = null,
                        isCurrent = true,
                        updatedAt = now,
                        version = 1,
                        archivedAt = null,
                    )
                semesterDao.insert(created)

                if (copyTimetable && previous != null) {
                    copyTimetableToSemester(
                        sourceSemesterId = previous.id,
                        targetSemesterId = created.id,
                        nowMillis = now,
                    )
                }

                created.toDomain()
            }
        }

        private suspend fun copyTimetableToSemester(
            sourceSemesterId: String,
            targetSemesterId: String,
            nowMillis: Long,
        ) {
            val activeSubjects = subjectDao.getActiveBySemester(sourceSemesterId)
            for (oldSubject in activeSubjects) {
                val newSubjectId = UUID.randomUUID().toString()
                subjectDao.insert(
                    SubjectEntity(
                        id = newSubjectId,
                        semesterId = targetSemesterId,
                        name = oldSubject.name,
                        nameKey = oldSubject.nameKey,
                        archivedAt = null,
                        updatedAt = nowMillis,
                        version = 1,
                    ),
                )
                // Opening balances are intentionally NOT copied: attendance starts fresh.
                val activeSlots = slotDao.getActiveBySubjectId(oldSubject.id)
                for (oldSlot in activeSlots) {
                    slotDao.insert(
                        ClassSlotEntity(
                            id = UUID.randomUUID().toString(),
                            subjectId = newSubjectId,
                            weekday = oldSlot.weekday,
                            startTime = oldSlot.startTime,
                            endTime = oldSlot.endTime,
                            weight = oldSlot.weight,
                            archivedAt = null,
                            createdAt = nowMillis,
                            updatedAt = nowMillis,
                            version = 1,
                        ),
                    )
                }
            }
        }

        override suspend fun archiveSemester(semesterId: String) {
            database.withTransaction {
                val existing =
                    semesterDao.getById(semesterId)
                        ?: throw NoSuchElementException("Semester not found: $semesterId")
                if (existing.archivedAt == null) {
                    val now = clock.millis()
                    semesterDao.update(
                        existing.copy(
                            archivedAt = now,
                            isCurrent = false,
                            updatedAt = now,
                            version = existing.version + 1,
                        ),
                    )
                }
            }
        }
    }
