package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.Holiday
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

data class MarkHolidayPersistenceResult(
    val holiday: Holiday,
    val newlyMarked: Boolean,
    val resolvedCheckInIds: List<String>,
)

interface HolidayRepository {
    /** Observes all marked holidays ordered by date ascending. */
    fun observeAll(): Flow<List<Holiday>>

    /** Checks whether [date] is marked as a holiday. */
    suspend fun isHoliday(date: LocalDate): Boolean

    /** Marks [date] as a holiday idempotently, returning the existing or newly created record. */
    suspend fun addHoliday(date: LocalDate): Holiday

    /** Removes a holiday by [date] when the user cancels a holiday day. */
    suspend fun removeHoliday(date: LocalDate)

    /**
     * Atomically marks [date] as a holiday, resolves any unanswered check-ins on [date] to
     * HOLIDAY with audit events (while preserving already-answered check-ins), and returns
     * resolved check-in IDs for notification cancellation.
     */
    suspend fun markHolidayDate(
        date: LocalDate,
        now: Instant,
    ): MarkHolidayPersistenceResult

    /**
     * Atomically deletes the holiday on [date] and reverts any HOLIDAY-answered check-ins on
     * [date] back to unanswered with audit events and notification suppression (E22).
     */
    suspend fun removeHolidayDate(
        date: LocalDate,
        now: Instant,
    ): Int
}
