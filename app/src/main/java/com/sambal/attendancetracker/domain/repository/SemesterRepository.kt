package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.Semester
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

interface SemesterRepository {
    /** Observes the single active current semester, or null before first-use initialization. */
    fun observeCurrentSemester(): Flow<Semester?>

    /** Observes all non-archived semesters ordered newest first. */
    fun observeActiveSemesters(): Flow<List<Semester>>

    /** Returns the current semester, creating "Semester 1" automatically if none exists. */
    suspend fun getOrCreateCurrentSemester(): Semester

    /** Starts a new current semester while closing and unmarking the previous current semester. */
    suspend fun startNewSemester(
        name: String,
        startedOn: LocalDate = LocalDate.now(),
    ): Semester

    /**
     * Starts a new current semester in a single transaction, optionally copying active subjects
     * and timetable slots (without opening balances, using [createdAt] for E11).
     */
    suspend fun startNewSemester(
        name: String,
        startedOn: LocalDate,
        copyTimetable: Boolean,
        createdAt: Instant,
    ): Semester = startNewSemester(name = name, startedOn = startedOn)

    /** Soft-deletes a semester while ensuring another active semester stays usable if needed. */
    suspend fun archiveSemester(semesterId: String)
}
