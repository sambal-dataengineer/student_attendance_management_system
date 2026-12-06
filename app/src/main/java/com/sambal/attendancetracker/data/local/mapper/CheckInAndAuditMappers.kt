package com.sambal.attendancetracker.data.local.mapper

import com.sambal.attendancetracker.data.local.entity.AttendanceEventEntity
import com.sambal.attendancetracker.data.local.entity.CheckInEntity
import com.sambal.attendancetracker.data.local.entity.HolidayEntity
import com.sambal.attendancetracker.data.local.entity.NotificationLogEntity
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceEvent
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.Holiday
import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.Instant
import java.time.LocalDate

internal fun CheckInEntity.toDomain(): CheckIn =
    CheckIn(
        id = id,
        subjectId = subjectId,
        slotId = slotId,
        localDate = LocalDate.parse(localDate),
        timeRange = TimeRange(startTime.toLocalTime(), endTime.toLocalTime()),
        weight = weight,
        dueAt = Instant.ofEpochMilli(dueAt),
        status = CheckInStatus.valueOf(status),
        answer = answer?.let(Answer::valueOf),
        attendedPeriods = attendedPeriods,
        isLate = isLate,
        notificationSuppressed = notificationSuppressed,
        answeredAt = answeredAt?.let(Instant::ofEpochMilli),
        updatedAt = Instant.ofEpochMilli(updatedAt),
        version = version,
    )

internal fun CheckIn.toEntity(): CheckInEntity =
    CheckInEntity(
        id = id,
        subjectId = subjectId,
        slotId = slotId,
        localDate = localDate.toString(),
        startTime = timeRange.start.toMinutesOfDay(),
        endTime = timeRange.end.toMinutesOfDay(),
        weight = weight,
        dueAt = dueAt.toEpochMilli(),
        status = status.name,
        answer = answer?.name,
        attendedPeriods = attendedPeriods,
        isLate = isLate,
        notificationSuppressed = notificationSuppressed,
        answeredAt = answeredAt?.toEpochMilli(),
        updatedAt = updatedAt.toEpochMilli(),
        version = version,
    )

internal fun AttendanceEventEntity.toDomain(): AttendanceEvent =
    AttendanceEvent(
        id = id,
        checkInId = checkInId,
        eventType = EventType.valueOf(eventType),
        oldAnswer = oldAnswer?.let(Answer::valueOf),
        newAnswer = newAnswer?.let(Answer::valueOf),
        oldAttended = oldAttended,
        newAttended = newAttended,
        source = EventSource.valueOf(source),
        createdAt = Instant.ofEpochMilli(createdAt),
    )

internal fun AttendanceEvent.toEntity(): AttendanceEventEntity =
    AttendanceEventEntity(
        id = id,
        checkInId = checkInId,
        eventType = eventType.name,
        oldAnswer = oldAnswer?.name,
        newAnswer = newAnswer?.name,
        oldAttended = oldAttended,
        newAttended = newAttended,
        source = source.name,
        createdAt = createdAt.toEpochMilli(),
    )

internal fun HolidayEntity.toDomain(): Holiday =
    Holiday(
        id = id,
        holidayDate = LocalDate.parse(holidayDate),
        createdAt = Instant.ofEpochMilli(createdAt),
    )

internal fun NotificationLogEntity.toDomain(): NotificationLogEntry =
    NotificationLogEntry(
        id = id,
        checkInId = checkInId,
        scheduledFor = Instant.ofEpochMilli(scheduledFor),
        deliveredAt = Instant.ofEpochMilli(deliveredAt),
    )

internal fun NotificationLogEntry.toEntity(): NotificationLogEntity =
    NotificationLogEntity(
        id = id,
        checkInId = checkInId,
        scheduledFor = scheduledFor.toEpochMilli(),
        deliveredAt = deliveredAt.toEpochMilli(),
    )
