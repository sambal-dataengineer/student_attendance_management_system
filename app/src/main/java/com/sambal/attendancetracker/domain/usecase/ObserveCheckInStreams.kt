package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant

private const val PENDING_WINDOW_DAYS = 7L
private const val SECONDS_PER_DAY = 86_400L

class ObservePendingCheckIns(
    private val checkInRepository: CheckInRepository,
) {
    /**
     * E1: only unanswered NOTIFIED/MISSED check-ins whose dueAt is within the last 7 days appear.
     */
    operator fun invoke(now: Instant): Flow<List<CheckIn>> {
        val minDueAt = now.minusSeconds(PENDING_WINDOW_DAYS * SECONDS_PER_DAY)
        return checkInRepository.observeAwaitingAnswer(minDueAt)
    }
}

class ObserveCheckInHistory(
    private val checkInRepository: CheckInRepository,
) {
    operator fun invoke(): Flow<List<CheckIn>> = checkInRepository.observeAnswered()
}
