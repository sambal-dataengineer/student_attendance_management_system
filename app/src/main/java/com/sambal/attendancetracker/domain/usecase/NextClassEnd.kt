package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SetupState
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
import java.time.temporal.ChronoUnit

data class ClassEndOccurrence(
    val slot: ClassSlot,
    val localDate: LocalDate,
    val endInstant: Instant,
)

data class NextClassEndResult(
    val endInstant: Instant,
    val occurrences: List<ClassEndOccurrence>,
)

/**
 * Finds the earliest non-holiday active class END instant strictly after [now] (IST),
 * scanning past any marked holiday stretch and honoring the semester start date.
 */
class NextClassEnd(
    private val clock: Clock,
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val subjectRepository: SubjectRepository,
    private val slotRepository: SlotRepository,
    private val holidayRepository: HolidayRepository,
) {
    suspend operator fun invoke(now: Instant = clock.instant()): NextClassEndResult? {
        val settings = settingsRepository.getSettings()
        val semester =
            if (settings.setupState == SetupState.ACTIVE) {
                semesterRepository.observeCurrentSemester().first()
            } else {
                null
            }
        val activeSlots =
            if (semester == null) {
                emptyList()
            } else {
                val activeSubjectIds =
                    subjectRepository
                        .observeActiveSubjects(semester.id)
                        .first()
                        .map { it.subject.id }
                        .toSet()
                slotRepository
                    .observeActiveSlots()
                    .first()
                    .filter { it.subjectId in activeSubjectIds }
            }
        return if (semester == null || activeSlots.isEmpty()) {
            null
        } else {
            val holidayDates =
                holidayRepository
                    .observeAll()
                    .first()
                    .map { it.holidayDate }
                    .toSet()
            val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
            val candidates =
                collectEarliestDateOccurrences(
                    today = today,
                    now = now,
                    semesterStartedOn = semester.startedOn,
                    activeSlots = activeSlots,
                    holidayDates = holidayDates,
                )
            if (candidates.isEmpty()) {
                null
            } else {
                val earliest = candidates.minOf { it.endInstant }
                NextClassEndResult(
                    endInstant = earliest,
                    occurrences = candidates.filter { it.endInstant == earliest },
                )
            }
        }
    }

    private fun collectEarliestDateOccurrences(
        today: LocalDate,
        now: Instant,
        semesterStartedOn: LocalDate,
        activeSlots: List<ClassSlot>,
        holidayDates: Set<LocalDate>,
    ): List<ClassEndOccurrence> {
        // Scan past any future holiday block (at least 365 days ahead, or 1 week past the farthest holiday)
        // and stop on the first active date with future occurrences since IST has no DST.
        val maxHolidayOffset =
            holidayDates.maxOfOrNull { ChronoUnit.DAYS.between(today, it).coerceAtLeast(0L) } ?: 0L
        val maxLookahead = maxOf(LOOKAHEAD_DAYS, maxHolidayOffset + DAYS_PER_WEEK)
        val candidates = mutableListOf<ClassEndOccurrence>()
        for (daysOffset in 0L..maxLookahead) {
            val date = today.plusDays(daysOffset)
            if (!date.isBefore(semesterStartedOn) && date !in holidayDates) {
                collectDateOccurrences(date, now, activeSlots, candidates)
                if (candidates.isNotEmpty()) {
                    break
                }
            }
        }
        return candidates
    }

    private fun collectDateOccurrences(
        date: LocalDate,
        now: Instant,
        activeSlots: List<ClassSlot>,
        destination: MutableList<ClassEndOccurrence>,
    ) {
        val weekday = date.appWeekday()
        for (slot in activeSlots) {
            if (slot.weekday == weekday) {
                val endInstant = date.atTime(slot.timeRange.end).atZone(AppTime.ZONE_ID).toInstant()
                if (endInstant.isAfter(now)) {
                    destination.add(
                        ClassEndOccurrence(
                            slot = slot,
                            localDate = date,
                            endInstant = endInstant,
                        ),
                    )
                }
            }
        }
    }

    companion object {
        const val LOOKAHEAD_DAYS = 365L
        private const val DAYS_PER_WEEK = 7L
    }
}
