package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.SemesterDao
import com.sambal.attendancetracker.data.local.entity.SemesterEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

private const val DEFAULT_SEMESTER_NAME = "Semester 1"

class SemesterRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val semesterDao: SemesterDao,
    ) : SemesterRepository {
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
                    val now = System.currentTimeMillis()
                    val entity =
                        SemesterEntity(
                            id = UUID.randomUUID().toString(),
                            name = DEFAULT_SEMESTER_NAME,
                            startedOn = LocalDate.now().toString(),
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
        ): Semester {
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty()) { "Semester name cannot be blank." }
            return database.withTransaction {
                val now = System.currentTimeMillis()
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
                created.toDomain()
            }
        }

        override suspend fun archiveSemester(semesterId: String) {
            database.withTransaction {
                val existing =
                    semesterDao.getById(semesterId)
                        ?: throw NoSuchElementException("Semester not found: $semesterId")
                if (existing.archivedAt == null) {
                    val now = System.currentTimeMillis()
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
