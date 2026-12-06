package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.AttendanceEvent
import kotlinx.coroutines.flow.Flow

/** Append-only audit repository for attendance events; intentionally exposes insert and read only. */
interface AttendanceEventRepository {
    /** Appends an immutable attendance event row. */
    suspend fun insert(event: AttendanceEvent)

    /** Observes events for a given [checkInId] ordered newest first. */
    fun observeForCheckIn(checkInId: String): Flow<List<AttendanceEvent>>

    /** Reads all events for a given [checkInId] ordered newest first. */
    suspend fun getForCheckIn(checkInId: String): List<AttendanceEvent>

    /** Observes all recorded attendance events ordered newest first for history views. */
    fun observeAll(): Flow<List<AttendanceEvent>>
}
