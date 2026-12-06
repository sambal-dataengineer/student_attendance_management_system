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

sealed interface ChangeAnswerResult {
    data class Changed(
        val checkIn: CheckIn,
    ) : ChangeAnswerResult

    data class Unchanged(
        val checkIn: CheckIn,
    ) : ChangeAnswerResult

    data class RejectedHoliday(
        val message: String,
    ) : ChangeAnswerResult

    data object NotFoundOrUnanswered : ChangeAnswerResult

    data class InvalidAnswer(
        val message: String,
    ) : ChangeAnswerResult
}

class ChangeAnswer(
    private val clock: Clock,
    private val checkInRepository: CheckInRepository,
    private val holidayRepository: HolidayRepository,
) {
    suspend operator fun invoke(
        checkInId: String,
        newAnswer: Answer,
        now: Instant = clock.instant(),
    ): ChangeAnswerResult {
        val checkIn = checkInRepository.getById(checkInId)
        val validationError =
            when {
                newAnswer !in USER_ALLOWED_ANSWERS ->
                    ChangeAnswerResult.InvalidAnswer("Unsupported answer: $newAnswer")
                checkIn == null || checkIn.answer == null ->
                    ChangeAnswerResult.NotFoundOrUnanswered
                newAnswer == Answer.PARTIAL && checkIn.weight != WEIGHT_TWO ->
                    ChangeAnswerResult.InvalidAnswer("Partial attendance is only valid for weight-2 classes.")
                holidayRepository.isHoliday(checkIn.localDate) ->
                    ChangeAnswerResult.RejectedHoliday(HOLIDAY_REJECT_MESSAGE)
                else -> null
            }
        if (validationError != null) {
            return validationError
        }

        val target = checkIn!!
        return if (target.answer == newAnswer) {
            // E10: choosing the existing answer again changes nothing and writes no audit event.
            ChangeAnswerResult.Unchanged(target)
        } else {
            Contribution.of(answer = newAnswer, weight = target.weight)
            val updated =
                checkInRepository.answerCheckIn(
                    checkInId = checkInId,
                    answer = newAnswer,
                    source = EventSource.USER,
                    answeredAt = now,
                )
            ChangeAnswerResult.Changed(updated)
        }
    }
}
