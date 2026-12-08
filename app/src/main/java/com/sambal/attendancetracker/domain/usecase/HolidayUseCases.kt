package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.MarkHolidayPersistenceResult
import com.sambal.attendancetracker.domain.repository.RemoveHolidayPersistenceResult
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import java.time.Clock
import java.time.LocalDate

sealed interface MarkHolidayResult {
    data class Marked(
        val date: LocalDate,
        val resolvedCount: Int,
        val alreadyMarked: Boolean,
    ) : MarkHolidayResult

    data object LockedPast : MarkHolidayResult

    data object LockedAnswered : MarkHolidayResult
}

sealed interface RemoveHolidayResult {
    data class Removed(
        val date: LocalDate,
        val reopenedCount: Int,
    ) : RemoveHolidayResult

    data object LockedPast : RemoveHolidayResult

    data object LockedAnswered : RemoveHolidayResult
}

/**
 * Declares [date] as a holiday when `canEditHoliday` allows it (today without real answers,
 * or any future date), resolves unanswered check-ins on that date to HOLIDAY in one transaction,
 * clears their notifications, and recomputes the next class-end alarm (E3).
 */
class MarkHoliday(
    private val clock: Clock,
    private val holidayRepository: HolidayRepository,
    private val notificationCanceller: CheckInNotificationCanceller,
    private val alarmScheduler: AlarmScheduler,
) {
    suspend operator fun invoke(date: LocalDate): MarkHolidayResult {
        val now = clock.instant()
        return when (val persisted = holidayRepository.markHolidayDate(date = date, now = now)) {
            MarkHolidayPersistenceResult.LockedPast -> MarkHolidayResult.LockedPast
            MarkHolidayPersistenceResult.LockedAnswered -> MarkHolidayResult.LockedAnswered
            is MarkHolidayPersistenceResult.Marked -> {
                for (checkInId in persisted.resolvedCheckInIds) {
                    notificationCanceller.cancelForCheckIn(checkInId)
                }
                alarmScheduler.rescheduleNextAlarm()
                MarkHolidayResult.Marked(
                    date = date,
                    resolvedCount = persisted.resolvedCheckInIds.size,
                    alreadyMarked = !persisted.newlyMarked,
                )
            }
        }
    }
}

/**
 * Removes a holiday on [date] when `canEditHoliday` allows it, reverts HOLIDAY check-ins silently
 * without posting notifications, materializes any already-ended classes on [date] without
 * notifying (E22), and recomputes the next class-end alarm.
 */
class RemoveHoliday(
    private val clock: Clock,
    private val holidayRepository: HolidayRepository,
    private val ensureCheckIns: EnsureCheckIns,
    private val checkInRepository: CheckInRepository,
    private val alarmScheduler: AlarmScheduler,
) {
    suspend operator fun invoke(date: LocalDate): RemoveHolidayResult {
        val now = clock.instant()
        return when (val persisted = holidayRepository.removeHolidayDate(date = date, now = now)) {
            RemoveHolidayPersistenceResult.LockedPast -> RemoveHolidayResult.LockedPast
            RemoveHolidayPersistenceResult.LockedAnswered -> RemoveHolidayResult.LockedAnswered
            is RemoveHolidayPersistenceResult.Removed -> {
                // Materialize ended classes on the removed holiday date, then suppress notifications so E22 holds
                // while leaving un-ended future classes on that date free to notify normally later.
                ensureCheckIns(now)
                checkInRepository.suppressNotificationsForEndedOnDate(date = date, now = now)
                alarmScheduler.rescheduleNextAlarm()
                RemoveHolidayResult.Removed(
                    date = date,
                    reopenedCount = persisted.reopenedCount,
                )
            }
        }
    }
}
