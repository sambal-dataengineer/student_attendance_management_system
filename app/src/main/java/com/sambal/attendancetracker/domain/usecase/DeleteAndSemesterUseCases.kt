package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.text.CleanNameResult
import com.sambal.attendancetracker.domain.text.TextHygiene
import java.time.Clock

object DeleteConfirmationValidator {
    const val REQUIRED_WORD = "DELETE"
    const val MAX_INPUT_LENGTH = 10

    fun isConfirmed(rawInput: String): Boolean = rawInput.trim() == REQUIRED_WORD
}

sealed interface StartNewSemesterResult {
    data class Started(
        val semester: Semester,
    ) : StartNewSemesterResult

    data object EmptyName : StartNewSemesterResult

    data object NameTooLong : StartNewSemesterResult
}

/**
 * Suggests `"Semester N"` using one more than the highest numbered existing semester (or count + 1).
 */
fun suggestNextSemesterName(existingSemesters: List<Semester>): String {
    val parsedMax =
        existingSemesters
            .mapNotNull { semester ->
                SEMESTER_NUMBER_REGEX
                    .matchEntire(semester.name.trim())
                    ?.groupValues
                    ?.get(1)
                    ?.toIntOrNull()
            }.maxOrNull() ?: 0
    val nextNumber = maxOf(existingSemesters.size + 1, parsedMax + 1)
    return "Semester $nextNumber"
}

private val SEMESTER_NUMBER_REGEX = Regex("^Semester\\s+(\\d+)$", RegexOption.IGNORE_CASE)

/**
 * Validates the new semester name, archives the previous current semester and optionally copies
 * active subjects and slots (without opening balances) in one transaction, clears shown
 * notifications, and reschedules the next alarm.
 */
class StartNewSemester(
    private val clock: Clock,
    private val semesterRepository: SemesterRepository,
    private val notificationCanceller: CheckInNotificationCanceller,
    private val alarmScheduler: AlarmScheduler,
) {
    suspend operator fun invoke(
        rawName: String,
        copyTimetable: Boolean,
    ): StartNewSemesterResult =
        when (val clean = TextHygiene.cleanName(rawName)) {
            CleanNameResult.Empty -> StartNewSemesterResult.EmptyName
            CleanNameResult.TooLong -> StartNewSemesterResult.NameTooLong
            is CleanNameResult.Valid -> {
                val semester =
                    semesterRepository.startNewSemester(
                        name = clean.clean,
                        startedOn = clock.currentAppDate(),
                        copyTimetable = copyTimetable,
                        createdAt = clock.instant(),
                    )
                notificationCanceller.cancelAll()
                alarmScheduler.rescheduleNextAlarm()
                StartNewSemesterResult.Started(semester)
            }
        }
}
