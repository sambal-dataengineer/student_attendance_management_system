package com.sambal.attendancetracker.presentation.today

import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.Instant
import java.time.LocalDate

enum class TodayClassStatus {
    UPCOMING,
    AWAITING_ANSWER,
    ANSWERED,
    ENDED_NO_CHECKIN,
    HOLIDAY,
}

data class TodayClassItem(
    val key: String,
    val slotId: String?,
    val checkInId: String?,
    val subjectId: String,
    val subjectName: String,
    val timeRange: TimeRange,
    val formattedTimeRange: String,
    val formattedEndTime: String,
    val weight: Int,
    val isLate: Boolean,
    val statusKind: TodayClassStatus,
    val answer: Answer?,
    val subjectCount: AttendanceCount,
    val subjectPercent: Double?,
    val subjectTargetStatus: TargetStatus,
    val targetPercent: Int,
)

internal fun buildTodayClassItems(
    todayDate: LocalDate,
    now: Instant,
    slots: List<ClassSlot>,
    checkIns: List<CheckIn>,
    allSubjects: List<SubjectWithBalance>,
    countsBySubject: Map<String, AttendanceCount>,
    settings: AppSettings,
    isHolidayToday: Boolean = false,
): List<TodayClassItem> {
    val activeSubjectNames =
        allSubjects
            .filter { it.subject.archivedAt == null }
            .associate { it.subject.id to it.subject.name }
    val allSubjectNames = allSubjects.associate { it.subject.id to it.subject.name }
    val checkInsBySlotId = checkIns.filter { it.slotId != null }.associateBy { it.slotId!! }
    val matchedCheckInIds = mutableSetOf<String>()

    val items = mutableListOf<TodayClassItem>()
    for (slot in slots) {
        if (slot.subjectId in activeSubjectNames) {
            val checkIn = checkInsBySlotId[slot.id]
            if (checkIn != null) {
                matchedCheckInIds.add(checkIn.id)
                items.add(
                    fromCheckIn(
                        checkIn = checkIn,
                        subjectName = allSubjectNames[checkIn.subjectId].orEmpty(),
                        countsBySubject = countsBySubject,
                        targetPercent = settings.targetPercent,
                        isHolidayToday = isHolidayToday,
                    ),
                )
            } else {
                val endInstant = todayDate.atTime(slot.timeRange.end).atZone(AppTime.ZONE_ID).toInstant()
                val statusKind =
                    when {
                        isHolidayToday -> TodayClassStatus.HOLIDAY
                        endInstant.isAfter(now) -> TodayClassStatus.UPCOMING
                        else -> TodayClassStatus.ENDED_NO_CHECKIN
                    }
                items.add(
                    fromSlotWithoutCheckIn(
                        slot = slot,
                        subjectName = activeSubjectNames.getValue(slot.subjectId),
                        statusKind = statusKind,
                        countsBySubject = countsBySubject,
                        targetPercent = settings.targetPercent,
                    ),
                )
            }
        }
    }

    // Preserve check-ins whose slot was archived or deleted after the occurrence was created.
    for (checkIn in checkIns) {
        if (checkIn.id !in matchedCheckInIds) {
            val subjectName = allSubjectNames[checkIn.subjectId] ?: continue
            items.add(
                fromCheckIn(
                    checkIn = checkIn,
                    subjectName = subjectName,
                    countsBySubject = countsBySubject,
                    targetPercent = settings.targetPercent,
                    isHolidayToday = isHolidayToday,
                ),
            )
        }
    }

    return items.sortedBy { it.timeRange.start }
}

private fun fromCheckIn(
    checkIn: CheckIn,
    subjectName: String,
    countsBySubject: Map<String, AttendanceCount>,
    targetPercent: Int,
    isHolidayToday: Boolean,
): TodayClassItem {
    val count = countsBySubject[checkIn.subjectId] ?: AttendanceCount.ZERO
    val statusKind =
        when {
            checkIn.answer == Answer.HOLIDAY -> TodayClassStatus.HOLIDAY
            checkIn.answer != null -> TodayClassStatus.ANSWERED
            isHolidayToday -> TodayClassStatus.HOLIDAY
            checkIn.status == CheckInStatus.NOTIFIED || checkIn.status == CheckInStatus.MISSED ->
                TodayClassStatus.AWAITING_ANSWER
            else -> TodayClassStatus.ENDED_NO_CHECKIN
        }
    return TodayClassItem(
        key = "checkin-${checkIn.id}",
        slotId = checkIn.slotId,
        checkInId = checkIn.id,
        subjectId = checkIn.subjectId,
        subjectName = subjectName,
        timeRange = checkIn.timeRange,
        formattedTimeRange = TimeFormatter.formatRange12Hour(checkIn.timeRange),
        formattedEndTime = TimeFormatter.formatTime12Hour(checkIn.timeRange.end),
        weight = checkIn.weight,
        isLate = checkIn.isLate,
        statusKind = statusKind,
        answer = checkIn.answer,
        subjectCount = count,
        subjectPercent = AttendanceMath.percent(count),
        subjectTargetStatus = AttendanceMath.targetStatus(count = count, targetPercent = targetPercent),
        targetPercent = targetPercent,
    )
}

private fun fromSlotWithoutCheckIn(
    slot: ClassSlot,
    subjectName: String,
    statusKind: TodayClassStatus,
    countsBySubject: Map<String, AttendanceCount>,
    targetPercent: Int,
): TodayClassItem {
    val count = countsBySubject[slot.subjectId] ?: AttendanceCount.ZERO
    return TodayClassItem(
        key = "slot-${slot.id}",
        slotId = slot.id,
        checkInId = null,
        subjectId = slot.subjectId,
        subjectName = subjectName,
        timeRange = slot.timeRange,
        formattedTimeRange = TimeFormatter.formatRange12Hour(slot.timeRange),
        formattedEndTime = TimeFormatter.formatTime12Hour(slot.timeRange.end),
        weight = slot.weight,
        isLate = false,
        statusKind = statusKind,
        answer = null,
        subjectCount = count,
        subjectPercent = AttendanceMath.percent(count),
        subjectTargetStatus = AttendanceMath.targetStatus(count = count, targetPercent = targetPercent),
        targetPercent = targetPercent,
    )
}
