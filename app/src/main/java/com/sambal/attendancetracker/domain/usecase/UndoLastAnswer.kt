package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import java.time.Clock
import java.time.Instant

private const val UNDO_WINDOW_DAYS = 7L
private const val SECONDS_PER_DAY = 86_400L
private const val NOTHING_TO_UNDO_MESSAGE = "Nothing to undo"

sealed interface UndoResult {
    data class Undone(
        val checkIn: CheckIn,
    ) : UndoResult

    data class NothingToUndo(
        val message: String,
    ) : UndoResult
}

class UndoLastAnswer(
    private val clock: Clock,
    private val checkInRepository: CheckInRepository,
) {
    suspend operator fun invoke(now: Instant = clock.instant()): UndoResult {
        val minAnsweredAt = now.minusSeconds(UNDO_WINDOW_DAYS * SECONDS_PER_DAY)
        val latest = checkInRepository.getMostRecentlyAnswered(minAnsweredAt)
        return if (latest == null) {
            UndoResult.NothingToUndo(NOTHING_TO_UNDO_MESSAGE)
        } else {
            val reverted = checkInRepository.undoCheckIn(checkInId = latest.id, source = EventSource.USER)
            UndoResult.Undone(reverted)
        }
    }
}
