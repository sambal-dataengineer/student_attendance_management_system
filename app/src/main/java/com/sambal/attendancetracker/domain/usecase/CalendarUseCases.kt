package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.calendar.CalendarClassRecord
import com.sambal.attendancetracker.domain.calendar.CalendarDayEvaluation
import com.sambal.attendancetracker.domain.calendar.CalendarMonthRange
import com.sambal.attendancetracker.domain.calendar.HolidayEditability
import com.sambal.attendancetracker.domain.calendar.answerWindow
import com.sambal.attendancetracker.domain.calendar.calendarMonthRange
import com.sambal.attendancetracker.domain.calendar.canEditHoliday
import com.sambal.attendancetracker.domain.calendar.evaluateCalendarDay
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.appWeekday
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

data class CalendarDayData(
    val date: LocalDate,
    val isToday: Boolean,
    val isHoliday: Boolean,
    val holidayEditability: HolidayEditability = HolidayEditability.LOCKED_PAST,
    val isInAnswerWindow: Boolean = false,
    val isBeforeAnswerWindow: Boolean = false,
    val evaluation: CalendarDayEvaluation,
    val classes: List<CalendarClassRecord>,
)

data class CalendarMonthData(
    val month: YearMonth,
    val today: LocalDate,
    val monthRange: CalendarMonthRange,
    val days: List<CalendarDayData>,
)

class ObserveCalendarBounds(
    private val clock: Clock,
    private val semesterRepository: SemesterRepository,
) {
    operator fun invoke(): Flow<Pair<LocalDate, CalendarMonthRange>> =
        semesterRepository.observeCurrentSemester().map { semester ->
            val today = clock.currentAppDate()
            today to calendarMonthRange(semester?.startedOn, today)
        }
}

/**
 * Loads only the requested [month] for the current semester.
 * Past dates rely exclusively on snapshotted [CheckIn] rows so later slot edits or deletions
 * never rewrite historical days.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveCalendarMonth(
    private val clock: Clock,
    private val semesterRepository: SemesterRepository,
    private val subjectRepository: SubjectRepository,
    private val slotRepository: SlotRepository,
    private val checkInRepository: CheckInRepository,
    private val holidayRepository: HolidayRepository,
) {
    operator fun invoke(month: YearMonth): Flow<CalendarMonthData> {
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        return semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
            if (semester == null) {
                val today = clock.currentAppDate()
                flowOf(
                    CalendarMonthData(
                        month = month,
                        today = today,
                        monthRange = calendarMonthRange(null, today),
                        days = buildEmptyMonthDays(month = month, today = today, holidayDates = emptySet()),
                    ),
                )
            } else {
                combine(
                    subjectRepository.observeAllSubjects(semester.id),
                    slotRepository.observeActiveSlots(),
                    checkInRepository.observeForSemesterInDateRange(
                        semesterId = semester.id,
                        startDate = monthStart,
                        endDate = monthEnd,
                    ),
                    holidayRepository.observeAll(),
                ) { allSubjects, activeSlots, monthCheckIns, holidays ->
                    val now = clock.instant()
                    val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
                    buildCalendarMonthData(
                        month = month,
                        today = today,
                        now = now,
                        semesterStartedOn = semester.startedOn,
                        allSubjects = allSubjects,
                        activeSlots = activeSlots,
                        monthCheckIns = monthCheckIns,
                        holidayDates = holidays.map { it.holidayDate }.toSet(),
                    )
                }
            }
        }
    }
}

private fun buildEmptyMonthDays(
    month: YearMonth,
    today: LocalDate,
    holidayDates: Set<LocalDate>,
): List<CalendarDayData> {
    val window = answerWindow(today)
    return (1..month.lengthOfMonth()).map { dayOfMonth ->
        val date = month.atDay(dayOfMonth)
        val isHoliday = date in holidayDates
        CalendarDayData(
            date = date,
            isToday = date == today,
            isHoliday = isHoliday,
            holidayEditability = canEditHoliday(date = date, today = today, hasAnswerOnDate = false),
            isInAnswerWindow = date in window,
            isBeforeAnswerWindow = date.isBefore(window.start),
            evaluation =
                evaluateCalendarDay(
                    date = date,
                    today = today,
                    isHoliday = isHoliday,
                    classes = emptyList(),
                ),
            classes = emptyList(),
        )
    }
}

internal fun buildCalendarMonthData(
    month: YearMonth,
    today: LocalDate,
    now: Instant,
    semesterStartedOn: LocalDate?,
    allSubjects: List<SubjectWithBalance>,
    activeSlots: List<ClassSlot>,
    monthCheckIns: List<CheckIn>,
    holidayDates: Set<LocalDate>,
): CalendarMonthData {
    val allSubjectNames = allSubjects.associate { it.subject.id to it.subject.name }
    val activeSubjectNames =
        allSubjects
            .filter { it.subject.archivedAt == null }
            .associate { it.subject.id to it.subject.name }
    val checkInsByDate = monthCheckIns.groupBy { it.localDate }
    val activeSlotsByWeekday =
        activeSlots
            .filter { it.subjectId in activeSubjectNames }
            .groupBy { it.weekday }
    val window = answerWindow(today)

    val days =
        (1..month.lengthOfMonth()).map { dayOfMonth ->
            val date = month.atDay(dayOfMonth)
            val isHoliday = date in holidayDates
            val dateCheckIns = checkInsByDate[date].orEmpty()
            val classes =
                classesForDate(
                    date = date,
                    today = today,
                    now = now,
                    isHoliday = isHoliday,
                    semesterStartedOn = semesterStartedOn,
                    dateCheckIns = dateCheckIns,
                    weekdayActiveSlots = activeSlotsByWeekday[date.appWeekday()].orEmpty(),
                    allSubjectNames = allSubjectNames,
                    activeSubjectNames = activeSubjectNames,
                )
            val hasAnswerOnDate =
                dateCheckIns.any { it.answer != null && it.answer != Answer.HOLIDAY }
            CalendarDayData(
                date = date,
                isToday = date == today,
                isHoliday = isHoliday,
                holidayEditability =
                    canEditHoliday(
                        date = date,
                        today = today,
                        hasAnswerOnDate = hasAnswerOnDate,
                    ),
                isInAnswerWindow = date in window,
                isBeforeAnswerWindow = date.isBefore(window.start),
                evaluation =
                    evaluateCalendarDay(
                        date = date,
                        today = today,
                        isHoliday = isHoliday,
                        classes = classes,
                    ),
                classes = classes,
            )
        }

    return CalendarMonthData(
        month = month,
        today = today,
        monthRange = calendarMonthRange(semesterStartedOn, today),
        days = days,
    )
}

private fun classesForDate(
    date: LocalDate,
    today: LocalDate,
    now: Instant,
    isHoliday: Boolean,
    semesterStartedOn: LocalDate?,
    dateCheckIns: List<CheckIn>,
    weekdayActiveSlots: List<ClassSlot>,
    allSubjectNames: Map<String, String>,
    activeSubjectNames: Map<String, String>,
): List<CalendarClassRecord> {
    if (isHoliday) return emptyList()

    val checkInRecords =
        dateCheckIns.mapNotNull { checkIn ->
            val subjectName = allSubjectNames[checkIn.subjectId] ?: return@mapNotNull null
            val endInstant = date.atTime(checkIn.timeRange.end).atZone(AppTime.ZONE_ID).toInstant()
            CalendarClassRecord(
                checkInId = checkIn.id,
                subjectName = subjectName,
                timeRange = checkIn.timeRange,
                weight = checkIn.weight,
                answer = checkIn.answer,
                hasEnded = date.isBefore(today) || !endInstant.isAfter(now),
            )
        }

    val combined =
        when {
            // Past dates read only snapshotted check-ins so later edits/deletes cannot alter history.
            date.isBefore(today) -> checkInRecords
            date == today -> {
                val materializedSlotIds = dateCheckIns.mapNotNull { it.slotId }.toSet()
                val upcomingSlots =
                    weekdayActiveSlots
                        .filter { it.id !in materializedSlotIds }
                        .mapNotNull { slot ->
                            val name = activeSubjectNames[slot.subjectId] ?: return@mapNotNull null
                            val endInstant = date.atTime(slot.timeRange.end).atZone(AppTime.ZONE_ID).toInstant()
                            CalendarClassRecord(
                                checkInId = null,
                                subjectName = name,
                                timeRange = slot.timeRange,
                                weight = slot.weight,
                                answer = null,
                                hasEnded = !endInstant.isAfter(now),
                            )
                        }
                checkInRecords + upcomingSlots
            }
            semesterStartedOn != null && date.isBefore(semesterStartedOn) -> emptyList()
            else ->
                weekdayActiveSlots.mapNotNull { slot ->
                    val name = activeSubjectNames[slot.subjectId] ?: return@mapNotNull null
                    CalendarClassRecord(
                        checkInId = null,
                        subjectName = name,
                        timeRange = slot.timeRange,
                        weight = slot.weight,
                        answer = null,
                        hasEnded = false,
                    )
                }
        }

    return combined.sortedBy { it.timeRange.start }
}
