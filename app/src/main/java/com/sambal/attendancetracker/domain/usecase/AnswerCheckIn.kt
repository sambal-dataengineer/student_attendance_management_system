package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.attendance.Contribution
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import java.time.Clock
import java.time.Instant

private const val WEIGHT_TWO = 2
private const val HOLIDAY_REJECT_MESSAGE =
    "That day is marked as a holiday, so there's nothing to record."

internal val USER_ALLOWED_ANSWERS: Set<Answer> =
    setOf(
        Answer.ATTENDED,
        Answer.PARTIAL,
        Answer.ABSENT,
        Answer.BUNKED,
        Answer.CANCELLED,
    )

fun Answer.emoji(): String =
    when (this) {
        Answer.ATTENDED -> "\u2705"
        Answer.PARTIAL -> "\u25D0"
        Answer.ABSENT -> "\u274C"
        Answer.BUNKED -> "\uD83C\uDFD6"
        Answer.CANCELLED -> "\uD83D\uDEAB"
        Answer.HOLIDAY -> "\uD83C\uDF89"
    }

sealed interface AnswerCheckInResult {
    data class Recorded(
        val checkIn: CheckIn,
    ) : AnswerCheckInResult

    data class AlreadySame(
        val checkIn: CheckIn,
    ) : AnswerCheckInResult

    data class AlreadyDifferent(
        val existingAnswer: Answer,
        val message: String,
    ) : AnswerCheckInResult

    data class RejectedHoliday(
        val message: String,
    ) : AnswerCheckInResult

    data object NotFound : AnswerCheckInResult

    data class InvalidAnswer(
        val message: String,
    ) : AnswerCheckInResult
}

class AnswerCheckIn(
    private val clock: Clock,
    private val checkInRepository: CheckInRepository,
    private val holidayRepository: HolidayRepository,
) {
    suspend operator fun invoke(
        checkInId: String,
        answer: Answer,
        now: Instant = clock.instant(),
    ): AnswerCheckInResult {
        val checkIn = checkInRepository.getById(checkInId)
        val validationError =
            when {
                answer !in USER_ALLOWED_ANSWERS ->
                    AnswerCheckInResult.InvalidAnswer("Unsupported answer: $answer")
                checkIn == null -> AnswerCheckInResult.NotFound
                answer == Answer.PARTIAL && checkIn.weight != WEIGHT_TWO ->
                    AnswerCheckInResult.InvalidAnswer("Partial attendance is only valid for weight-2 classes.")
                holidayRepository.isHoliday(checkIn.localDate) ->
                    AnswerCheckInResult.RejectedHoliday(HOLIDAY_REJECT_MESSAGE)
                else -> null
            }
        if (validationError != null) {
            return validationError
        }

        val target = checkIn!!
        val existingAnswer = target.answer
        return when {
            // E10: repeating the identical answer is a silent no-op with no new audit event.
            existingAnswer == answer -> AnswerCheckInResult.AlreadySame(target)
            existingAnswer != null ->
                AnswerCheckInResult.AlreadyDifferent(
                    existingAnswer = existingAnswer,
                    message =
                        "That check-in was already answered as ${existingAnswer.emoji()}. " +
                            "Use Undo to change it.",
                )
            else -> {
                Contribution.of(answer = answer, weight = target.weight)
                val updated =
                    checkInRepository.answerCheckIn(
                        checkInId = checkInId,
                        answer = answer,
                        source = EventSource.USER,
                        answeredAt = now,
                    )
                AnswerCheckInResult.Recorded(updated)
            }
        }
    }
}
