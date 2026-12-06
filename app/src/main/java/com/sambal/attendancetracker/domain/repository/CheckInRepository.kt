package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventSource
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

interface CheckInRepository {
    /** Observes all check-ins scheduled for [localDate] ordered by start time. */
    fun observeForDate(localDate: LocalDate): Flow<List<CheckIn>>

    /** Observes unanswered NOTIFIED or MISSED check-ins whose dueAt is within the 7-day window. */
    fun observeAwaitingAnswer(minDueAt: Instant): Flow<List<CheckIn>>

    /** Observes aggregated AttendanceCount (opening balance + counted check-ins) per active subject. */
    fun observeSubjectCounts(semesterId: String): Flow<Map<String, AttendanceCount>>

    /** Observes aggregated AttendanceCount for a single [subjectId]. */
    fun observeSubjectCount(subjectId: String): Flow<AttendanceCount?>

    /** Observes all answered check-ins ordered most recently answered first. */
    fun observeAnswered(): Flow<List<CheckIn>>

    /** Returns the most recently answered check-in with answeredAt >= [minAnsweredAt], if any. */
    suspend fun getMostRecentlyAnswered(minAnsweredAt: Instant): CheckIn?

    /** Fetches a single check-in by [checkInId]. */
    suspend fun getById(checkInId: String): CheckIn?

    /** Inserts a check-in idempotently; duplicate (slotId, localDate) returns false without altering DB. */
    suspend fun insertIdempotently(checkIn: CheckIn): Boolean

    /** Records or changes a check-in answer and appends an attendance event atomically. */
    suspend fun answerCheckIn(
        checkInId: String,
        answer: Answer,
        source: EventSource = EventSource.USER,
        answeredAt: Instant = Instant.now(),
    ): CheckIn

    /** Reverts a check-in back to unanswered and appends an UNDONE event atomically. */
    suspend fun undoCheckIn(
        checkInId: String,
        source: EventSource = EventSource.USER,
    ): CheckIn

    /** Updates delivery status (e.g. SCHEDULED -> NOTIFIED or MISSED). */
    suspend fun updateStatus(
        checkInId: String,
        status: CheckInStatus,
        isLate: Boolean = false,
    ): CheckIn
}
