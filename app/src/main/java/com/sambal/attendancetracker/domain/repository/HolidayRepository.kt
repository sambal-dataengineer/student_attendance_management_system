package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.Holiday
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface HolidayRepository {
    /** Observes all marked holidays ordered by date ascending. */
    fun observeAll(): Flow<List<Holiday>>

    /** Checks whether [date] is marked as a holiday. */
    suspend fun isHoliday(date: LocalDate): Boolean

    /** Marks [date] as a holiday idempotently, returning the existing or newly created record. */
    suspend fun addHoliday(date: LocalDate): Holiday

    /** Removes a holiday by [date] when the user cancels a holiday day. */
    suspend fun removeHoliday(date: LocalDate)
}
