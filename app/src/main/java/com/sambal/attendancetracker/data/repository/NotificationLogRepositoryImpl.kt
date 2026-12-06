package com.sambal.attendancetracker.data.repository

import com.sambal.attendancetracker.data.local.dao.NotificationLogDao
import com.sambal.attendancetracker.data.local.mapper.toDomain
import com.sambal.attendancetracker.data.local.mapper.toEntity
import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class NotificationLogRepositoryImpl
    @Inject
    constructor(
        private val notificationLogDao: NotificationLogDao,
    ) : NotificationLogRepository {
        override suspend fun insert(entry: NotificationLogEntry) {
            notificationLogDao.insert(entry.toEntity())
        }

        override suspend fun getForCheckIn(checkInId: String): List<NotificationLogEntry> =
            notificationLogDao.getForCheckIn(checkInId).map { it.toDomain() }

        override fun observeRecent(limit: Int): Flow<List<NotificationLogEntry>> =
            notificationLogDao.observeRecent(limit).map { entities -> entities.map { it.toDomain() } }
    }
