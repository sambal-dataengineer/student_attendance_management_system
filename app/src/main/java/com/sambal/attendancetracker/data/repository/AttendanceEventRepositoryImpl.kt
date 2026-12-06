package com.sambal.attendancetracker.data.repository

import com.sambal.attendancetracker.data.local.dao.AttendanceEventDao
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.data.local.mapper.toEntity
import com.sambal.attendancetracker.domain.model.AttendanceEvent
import com.sambal.attendancetracker.domain.repository.AttendanceEventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Append-only implementation of [AttendanceEventRepository]; exposes insert and read only. */
class AttendanceEventRepositoryImpl
    @Inject
    constructor(
        private val attendanceEventDao: AttendanceEventDao,
    ) : AttendanceEventRepository {
        override suspend fun insert(event: AttendanceEvent) {
            attendanceEventDao.insert(event.toEntity())
        }

        override fun observeForCheckIn(checkInId: String): Flow<List<AttendanceEvent>> =
            attendanceEventDao.observeForCheckIn(checkInId).map { entities ->
                entities.map { it.toDomain() }
            }

        override suspend fun getForCheckIn(checkInId: String): List<AttendanceEvent> =
            attendanceEventDao.getForCheckIn(checkInId).map { it.toDomain() }

        override fun observeAll(): Flow<List<AttendanceEvent>> =
            attendanceEventDao.observeAll().map { entities ->
                entities.map { it.toDomain() }
            }
    }
