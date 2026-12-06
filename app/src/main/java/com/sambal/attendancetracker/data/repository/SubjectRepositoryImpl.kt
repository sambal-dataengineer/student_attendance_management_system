package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.SemesterDao
import com.sambal.attendancetracker.data.local.dao.SlotDao
import com.sambal.attendancetracker.data.local.dao.SubjectDao
import com.sambal.attendancetracker.data.local.entity.OpeningBalanceEntity
import com.sambal.attendancetracker.data.local.entity.SubjectEntity
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.model.DuplicateSubjectException
import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectLimitExceededException
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.text.CleanNameResult
import com.sambal.attendancetracker.domain.text.TextHygiene
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject

private const val MAX_ACTIVE_SUBJECTS_PER_SEMESTER = 30
private const val MAX_SUBJECT_NAME_LENGTH = 40

@Suppress("TooManyFunctions")
class SubjectRepositoryImpl
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val semesterDao: SemesterDao,
        private val subjectDao: SubjectDao,
        private val slotDao: SlotDao,
        private val clock: Clock,
    ) : SubjectRepository {
        constructor(
            database: AttendanceDatabase,
            semesterDao: SemesterDao,
            subjectDao: SubjectDao,
            slotDao: SlotDao,
        ) : this(
            database = database,
            semesterDao = semesterDao,
            subjectDao = subjectDao,
            slotDao = slotDao,
            clock = Clock.system(AppTime.ZONE_ID),
        )

        override fun observeActiveSubjects(semesterId: String): Flow<List<SubjectWithBalance>> =
            subjectDao.observeActiveWithBalance(semesterId).map { rows -> rows.map { it.toDomain() } }

        override fun observeAllSubjects(semesterId: String): Flow<List<SubjectWithBalance>> =
            subjectDao.observeAllWithBalance(semesterId).map { rows -> rows.map { it.toDomain() } }

        override fun observeAllSubjectsAcrossSemesters(): Flow<List<SubjectWithBalance>> =
            subjectDao.observeAllAcrossSemesters().map { rows -> rows.map { it.toDomain() } }

        override fun observeSubject(subjectId: String): Flow<SubjectWithBalance?> =
            subjectDao.observeWithBalance(subjectId).map { row -> row?.toDomain() }

        override suspend fun createSubject(
            semesterId: String,
            rawName: String,
            openingAttended: Int,
            openingTotal: Int,
        ): SubjectWithBalance {
            val validName = requireValidName(rawName)
            AttendanceMath.openingBalance(attended = openingAttended, total = openingTotal)

            return database.withTransaction {
                assertCanCreateSubject(semesterId = semesterId, validName = validName)

                val now = clock.millis()
                val subjectEntity =
                    SubjectEntity(
                        id = UUID.randomUUID().toString(),
                        semesterId = semesterId,
                        name = validName.clean,
                        nameKey = validName.nameKey,
                        archivedAt = null,
                        updatedAt = now,
                        version = 1,
                    )
                subjectDao.insert(subjectEntity)

                val balanceEntity =
                    if (openingTotal > 0 || openingAttended > 0) {
                        OpeningBalanceEntity(
                            subjectId = subjectEntity.id,
                            attendedPeriods = openingAttended,
                            totalPeriods = openingTotal,
                            updatedAt = now,
                            version = 1,
                        ).also { subjectDao.upsertOpeningBalance(it) }
                    } else {
                        null
                    }

                SubjectWithBalance(
                    subject = subjectEntity.toDomain(),
                    openingBalance = balanceEntity?.toDomain(),
                )
            }
        }

        override suspend fun renameSubject(
            subjectId: String,
            rawName: String,
        ): Subject {
            val validName = requireValidName(rawName)
            return database.withTransaction {
                val existing =
                    subjectDao.getById(subjectId)
                        ?: throw NoSuchElementException("Subject not found: $subjectId")
                require(existing.archivedAt == null) { "Cannot rename an archived subject." }

                val duplicate = subjectDao.findActiveByNameKey(existing.semesterId, validName.nameKey)
                if (duplicate != null && duplicate.id != subjectId) {
                    throw DuplicateSubjectException(validName.clean)
                }

                val now = clock.millis()
                val updated =
                    existing.copy(
                        name = validName.clean,
                        nameKey = validName.nameKey,
                        updatedAt = now,
                        version = existing.version + 1,
                    )
                subjectDao.update(updated)
                updated.toDomain()
            }
        }

        override suspend fun upsertOpeningBalance(
            subjectId: String,
            attendedPeriods: Int,
            totalPeriods: Int,
        ): OpeningBalance {
            AttendanceMath.openingBalance(attended = attendedPeriods, total = totalPeriods)
            return database.withTransaction {
                val subject =
                    subjectDao.getById(subjectId)
                        ?: throw NoSuchElementException("Subject not found: $subjectId")
                require(subject.archivedAt == null) {
                    "Cannot update opening balance for an archived subject."
                }
                val existing = subjectDao.getOpeningBalance(subjectId)
                val now = clock.millis()
                val entity =
                    OpeningBalanceEntity(
                        subjectId = subjectId,
                        attendedPeriods = attendedPeriods,
                        totalPeriods = totalPeriods,
                        updatedAt = now,
                        version = (existing?.version ?: 0) + 1,
                    )
                subjectDao.upsertOpeningBalance(entity)
                entity.toDomain()
            }
        }

        override suspend fun archiveSubject(subjectId: String) {
            database.withTransaction {
                val existing =
                    subjectDao.getById(subjectId)
                        ?: throw NoSuchElementException("Subject not found: $subjectId")
                if (existing.archivedAt == null) {
                    val now = clock.millis()
                    subjectDao.update(
                        existing.copy(
                            archivedAt = now,
                            updatedAt = now,
                            version = existing.version + 1,
                        ),
                    )
                    // Archive the subject's active slots so future check-ins stop while history stays intact.
                    slotDao.archiveBySubjectId(subjectId = subjectId, archivedAt = now)
                }
            }
        }

        private suspend fun assertCanCreateSubject(
            semesterId: String,
            validName: CleanNameResult.Valid,
        ) {
            requireActiveSemester(semesterId)
            assertUniqueAndUnderCap(semesterId = semesterId, validName = validName)
        }

        private suspend fun requireActiveSemester(semesterId: String) {
            val semester =
                semesterDao.getById(semesterId)
                    ?: throw NoSuchElementException("Semester not found: $semesterId")
            require(semester.archivedAt == null) {
                "Cannot add a subject to an archived semester."
            }
        }

        private suspend fun assertUniqueAndUnderCap(
            semesterId: String,
            validName: CleanNameResult.Valid,
        ) {
            if (subjectDao.findActiveByNameKey(semesterId, validName.nameKey) != null) {
                throw DuplicateSubjectException(validName.clean)
            }
            if (subjectDao.countActiveInSemester(semesterId) >= MAX_ACTIVE_SUBJECTS_PER_SEMESTER) {
                throw SubjectLimitExceededException(MAX_ACTIVE_SUBJECTS_PER_SEMESTER)
            }
        }

        private fun requireValidName(rawName: String): CleanNameResult.Valid =
            when (val result = TextHygiene.cleanName(rawName)) {
                is CleanNameResult.Valid -> result
                CleanNameResult.Empty ->
                    throw IllegalArgumentException("Subject name cannot be empty.")
                CleanNameResult.TooLong ->
                    throw IllegalArgumentException(
                        "Subject name cannot exceed $MAX_SUBJECT_NAME_LENGTH characters.",
                    )
            }
    }
