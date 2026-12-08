package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.appWeekday
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * Ensures check-in rows exist for ended class occurrences over the last 14 days
 * (covering the full current-week + last-week answer window), skipping holidays and dates
 * before the current semester started.
 */
class EnsureCheckIns(
    private val clock: Clock,
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val subjectRepository: SubjectRepository,
    private val slotRepository: SlotRepository,
    private val holidayRepository: HolidayRepository,
    private val checkInRepository: CheckInRepository,
) {
    suspend operator fun invoke(now: Instant = clock.instant()): Int {
        val settings = settingsRepository.getSettings()
        val semester =
            if (settings.setupState == SetupState.ACTIVE) {
                semesterRepository.observeCurrentSemester().first()
            } else {
                null
            }
        var insertedCount = 0
        if (semester != null) {
            val activeSubjectIds =
                subjectRepository
                    .observeActiveSubjects(semester.id)
                    .first()
                    .map { it.subject.id }
                    .toSet()
            val activeSlots =
                slotRepository
                    .observeActiveSlots()
                    .first()
                    .filter { it.subjectId in activeSubjectIds }
            val holidayDates =
                holidayRepository
                    .observeAll()
                    .first()
                    .map { it.holidayDate }
                    .toSet()

            val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
            for (daysAgo in 0L..LOOKBACK_DAYS) {
                val date = today.minusDays(daysAgo)
                if (!date.isBefore(semester.startedOn) && date !in holidayDates) {
                    insertedCount += ensureDateCheckIns(date = date, now = now, activeSlots = activeSlots)
                }
            }
        }
        return insertedCount
    }

    private suspend fun ensureDateCheckIns(
        date: LocalDate,
        now: Instant,
        activeSlots: List<ClassSlot>,
    ): Int {
        val weekday = date.appWeekday()
        var insertedCount = 0
        for (slot in activeSlots) {
            if (slot.weekday == weekday) {
                val endInstant = date.atTime(slot.timeRange.end).atZone(AppTime.ZONE_ID).toInstant()
                // E11: Never materialize occurrences that ended before the slot was created, nor future ones.
                val hasEnded = !endInstant.isAfter(now)
                val existedAtEnd = !endInstant.isBefore(slot.createdAt)
                if (hasEnded && existedAtEnd) {
                    val isLate = now.isAfter(endInstant.plusSeconds(LATE_THRESHOLD_MINUTES * SECONDS_PER_MINUTE))
                    val checkIn =
                        CheckIn(
                            id = UUID.randomUUID().toString(),
                            subjectId = slot.subjectId,
                            slotId = slot.id,
                            localDate = date,
                            timeRange = slot.timeRange,
                            weight = slot.weight,
                            dueAt = endInstant,
                            status = CheckInStatus.NOTIFIED,
                            answer = null,
                            attendedPeriods = 0,
                            isLate = isLate,
                            answeredAt = null,
                            updatedAt = now,
                            version = 1,
                        )
                    if (checkInRepository.insertIdempotently(checkIn)) {
                        insertedCount++
                    }
                }
            }
        }
        return insertedCount
    }

    companion object {
        const val LOOKBACK_DAYS = 14L
        const val LATE_THRESHOLD_MINUTES = 10L
        private const val SECONDS_PER_MINUTE = 60L
    }
}
