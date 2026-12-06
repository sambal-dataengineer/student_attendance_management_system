package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface SubjectRepository {
    /** Observes active subjects in [semesterId] paired with any opening balances. */
    fun observeActiveSubjects(semesterId: String): Flow<List<SubjectWithBalance>>

    /** Observes all subjects (including archived) in [semesterId] for historical display labels. */
    fun observeAllSubjects(semesterId: String): Flow<List<SubjectWithBalance>> = observeActiveSubjects(semesterId)

    /** Observes all subjects across all semesters for History display labels. */
    fun observeAllSubjectsAcrossSemesters(): Flow<List<SubjectWithBalance>> = flowOf(emptyList())

    /** Observes one subject and its opening balance by [subjectId]. */
    fun observeSubject(subjectId: String): Flow<SubjectWithBalance?>

    /** Creates a subject after TextHygiene validation, uniqueness check, and 30-subject cap check. */
    suspend fun createSubject(
        semesterId: String,
        rawName: String,
        openingAttended: Int = 0,
        openingTotal: Int = 0,
    ): SubjectWithBalance

    /** Renames an active subject while enforcing TextHygiene and case-insensitive uniqueness. */
    suspend fun renameSubject(
        subjectId: String,
        rawName: String,
    ): Subject

    /** Validates and stores an opening balance in periods for an existing subject. */
    suspend fun upsertOpeningBalance(
        subjectId: String,
        attendedPeriods: Int,
        totalPeriods: Int,
    ): OpeningBalance

    /** Soft-deletes the subject and its active slots while preserving historical check-in records. */
    suspend fun archiveSubject(subjectId: String)
}
