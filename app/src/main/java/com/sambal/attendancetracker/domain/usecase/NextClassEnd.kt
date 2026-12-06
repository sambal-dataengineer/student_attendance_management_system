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
 * Finds the earliest non-holiday active class END instant strictly after [now] within
 * today and the next 7 days (IST), returning all occurrences that share that instant.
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
        return if (activeSlots.isEmpty()) {
            null
        } else {
            val holidayDates =
                holidayRepository
                    .observeAll()
                    .first()
                    .map { it.holidayDate }
                    .toSet()
            val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
            val candidates = collectUpcomingOccurrences(today, now, activeSlots, holidayDates)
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

    private fun collectUpcomingOccurrences(
        today: LocalDate,
        now: Instant,
        activeSlots: List<ClassSlot>,
        holidayDates: Set<LocalDate>,
    ): List<ClassEndOccurrence> {
        val candidates = mutableListOf<ClassEndOccurrence>()
        for (daysOffset in 0L..LOOKAHEAD_DAYS) {
            val date = today.plusDays(daysOffset)
            if (date !in holidayDates) {
                collectDateOccurrences(date, now, activeSlots, candidates)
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
        const val LOOKAHEAD_DAYS = 7L
    }
}
