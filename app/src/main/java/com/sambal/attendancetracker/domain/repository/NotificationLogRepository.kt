package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import kotlinx.coroutines.flow.Flow

interface NotificationLogRepository {
    /** Records scheduled and actual delivery timestamps for real-device delay measurement. */
    suspend fun insert(entry: NotificationLogEntry)

    /** Reads delivery logs recorded for [checkInId]. */
    suspend fun getForCheckIn(checkInId: String): List<NotificationLogEntry>

    /** Observes recent notification delivery logs ordered newest first. */
    fun observeRecent(limit: Int): Flow<List<NotificationLogEntry>>
}
