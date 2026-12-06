package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import java.time.Clock
import java.time.LocalDate

sealed interface MarkHolidayResult {
    data class Marked(
        val date: LocalDate,
        val resolvedCount: Int,
        val alreadyMarked: Boolean,
    ) : MarkHolidayResult

    data class OutOfRange(
        val minDate: LocalDate,
        val maxDate: LocalDate,
    ) : MarkHolidayResult
}

sealed interface RemoveHolidayResult {
    data class Removed(
        val date: LocalDate,
        val reopenedCount: Int,
    ) : RemoveHolidayResult
}

/**
 * Declares [date] as a holiday (allowed range: today - 7d .. today + 365d IST), resolves any
 * unanswered check-ins on that date to HOLIDAY in one transaction, clears their notifications,
 * and recomputes the next class-end alarm (E3).
 */
class MarkHoliday(
    private val clock: Clock,
    private val holidayRepository: HolidayRepository,
    private val notificationCanceller: CheckInNotificationCanceller,
    private val alarmScheduler: AlarmScheduler,
) {
    suspend operator fun invoke(date: LocalDate): MarkHolidayResult {
        val today = clock.currentAppDate()
        val minDate = today.minusDays(MAX_PAST_DAYS)
        val maxDate = today.plusDays(MAX_FUTURE_DAYS)
        if (date.isBefore(minDate) || date.isAfter(maxDate)) {
            return MarkHolidayResult.OutOfRange(minDate = minDate, maxDate = maxDate)
        }

        val now = clock.instant()
        val persisted = holidayRepository.markHolidayDate(date = date, now = now)
        for (checkInId in persisted.resolvedCheckInIds) {
            notificationCanceller.cancelForCheckIn(checkInId)
        }
        alarmScheduler.rescheduleNextAlarm()

        return MarkHolidayResult.Marked(
            date = date,
            resolvedCount = persisted.resolvedCheckInIds.size,
            alreadyMarked = !persisted.newlyMarked,
        )
    }

    companion object {
        const val MAX_PAST_DAYS = 7L
        const val MAX_FUTURE_DAYS = 365L
    }
}

/**
 * Removes a holiday on [date], reverts HOLIDAY check-ins silently without posting notifications,
 * materializes any already-ended classes on [date] so they appear in Pending without notifying
 * (E22), and recomputes the next class-end alarm.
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
        val reopenedCount = holidayRepository.removeHolidayDate(date = date, now = now)
        // Materialize ended classes on the removed holiday date, then suppress notifications so E22 holds
        // while leaving un-ended future classes on that date free to notify normally later.
        ensureCheckIns(now)
        checkInRepository.suppressNotificationsForEndedOnDate(date = date, now = now)
        alarmScheduler.rescheduleNextAlarm()
        return RemoveHolidayResult.Removed(
            date = date,
            reopenedCount = reopenedCount,
        )
    }
}
