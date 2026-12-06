package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.domain.usecase.UndoResult
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared decision logic for [AnswerActionReceiver] notification buttons (Attended, Absent, Undo).
 */
@Singleton
class CheckInActionProcessor
    @Inject
    constructor(
        private val clock: Clock,
        private val answerCheckIn: AnswerCheckIn,
        private val undoLastAnswer: UndoLastAnswer,
        private val checkInRepository: CheckInRepository,
        private val subjectRepository: SubjectRepository,
        private val settingsRepository: SettingsRepository,
        private val notifier: CheckInNotifier,
    ) {
        suspend fun handleAnswerAction(
            checkInId: String,
            answer: Answer,
            now: Instant = clock.instant(),
        ) {
            val templates = notifier.currentCopyTemplates()
            when (val result = answerCheckIn(checkInId = checkInId, answer = answer, now = now)) {
                is AnswerCheckInResult.Recorded ->
                    postConfirmationForCheckIn(result.checkIn, templates)
                is AnswerCheckInResult.AlreadySame ->
                    postConfirmationForCheckIn(result.checkIn, templates)
                is AnswerCheckInResult.AlreadyDifferent -> {
                    val text = NotificationTextBuilder.buildAlreadyAnsweredText(result.existingAnswer, templates)
                    notifier.postQuietConfirmation(
                        checkInId = checkInId,
                        confirmationText = text,
                        includeUndoAction = false,
                    )
                }
                is AnswerCheckInResult.RejectedHoliday -> {
                    val text = NotificationTextBuilder.buildHolidayRejectedText(templates)
                    notifier.postQuietConfirmation(
                        checkInId = checkInId,
                        confirmationText = text,
                        includeUndoAction = false,
                    )
                }
                AnswerCheckInResult.NotFound,
                is AnswerCheckInResult.InvalidAnswer,
                -> notifier.cancelForCheckIn(checkInId)
            }
        }

        suspend fun handleUndoAction(
            checkInId: String,
            now: Instant = clock.instant(),
        ) {
            when (val result = undoLastAnswer(now)) {
                is UndoResult.Undone -> {
                    val undone = result.checkIn
                    if (undone.id == checkInId) {
                        val subjectName = resolveSubjectName(undone.subjectId)
                        val isLate = NotificationTextBuilder.isCheckInLate(undone.dueAt, now)
                        notifier.restoreAwaitingPrompt(undone, subjectName, isLate)
                    } else {
                        notifier.cancelForCheckIn(checkInId)
                    }
                }
                is UndoResult.NothingToUndo -> notifier.cancelForCheckIn(checkInId)
            }
        }

        private suspend fun postConfirmationForCheckIn(
            checkIn: CheckIn,
            templates: NotificationCopyTemplates,
        ) {
            val answer = checkIn.answer ?: return
            val subjectName = resolveSubjectName(checkIn.subjectId)
            val count = checkInRepository.observeSubjectCount(checkIn.subjectId).first() ?: AttendanceCount.ZERO
            val targetPercent = settingsRepository.getSettings().targetPercent
            val text =
                NotificationTextBuilder.buildConfirmationText(
                    subjectName = subjectName,
                    answer = answer,
                    count = count,
                    targetPercent = targetPercent,
                    templates = templates,
                )
            notifier.postQuietConfirmation(
                checkInId = checkIn.id,
                confirmationText = text,
                includeUndoAction = true,
            )
        }

        private suspend fun resolveSubjectName(subjectId: String): String =
            subjectRepository
                .observeSubject(subjectId)
                .first()
                ?.subject
                ?.name
                .orEmpty()
    }
