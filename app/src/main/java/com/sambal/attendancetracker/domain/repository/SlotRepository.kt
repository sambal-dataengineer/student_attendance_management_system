package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.schedule.TimeRange
import kotlinx.coroutines.flow.Flow

interface SlotRepository {
    /** Observes all active slots belonging to active subjects, ordered by weekday and start time. */
    fun observeActiveSlots(): Flow<List<ClassSlot>>

    /** Observes active slots for [weekday] (0=Mon..6=Sun) ordered by start time. */
    fun observeSlotsForWeekday(weekday: Int): Flow<List<ClassSlot>>

    /** Returns active slots for [weekday] ordered by start time for scheduling and overlap checks. */
    suspend fun getSlotsForWeekday(weekday: Int): List<ClassSlot>

    /** Creates a slot after verifying bounds, weekday/total caps, and non-overlap rules. */
    suspend fun createSlot(
        subjectId: String,
        weekday: Int,
        timeRange: TimeRange,
        weight: Int,
    ): ClassSlot

    /** Updates an existing slot while ignoring itself during overlap and weekday-cap checks. */
    suspend fun updateSlot(
        slotId: String,
        weekday: Int,
        timeRange: TimeRange,
        weight: Int,
    ): ClassSlot

    /** Soft-deletes a slot so future classes stop while past check-in snapshots stay intact. */
    suspend fun archiveSlot(slotId: String)
}
