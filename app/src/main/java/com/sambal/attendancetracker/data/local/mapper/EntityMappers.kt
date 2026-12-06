package com.sambal.attendancetracker.data.local.mapper

import com.sambal.attendancetracker.data.local.dao.SubjectWithBalanceRow
import com.sambal.attendancetracker.data.local.entity.ClassSlotEntity
import com.sambal.attendancetracker.data.local.entity.OpeningBalanceEntity
import com.sambal.attendancetracker.data.local.entity.SemesterEntity
import com.sambal.attendancetracker.data.local.entity.SettingsEntity
import com.sambal.attendancetracker.data.local.entity.SubjectEntity
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.schedule.TimeRange
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

private const val MINUTES_PER_HOUR = 60

internal fun LocalTime.toMinutesOfDay(): Int = hour * MINUTES_PER_HOUR + minute

internal fun Int.toLocalTime(): LocalTime = LocalTime.of(this / MINUTES_PER_HOUR, this % MINUTES_PER_HOUR)

internal fun SettingsEntity.toDomain(): AppSettings =
    AppSettings(
        periodMinutes = periodMinutes,
        targetPercent = targetPercent,
        setupState = SetupState.valueOf(setupState),
        setupNextWeekday = setupNextWeekday,
        updatedAt = Instant.ofEpochMilli(updatedAt),
    )

internal fun AppSettings.toEntity(version: Int = 1): SettingsEntity =
    SettingsEntity(
        id = SettingsEntity.SINGLE_ROW_ID,
        periodMinutes = periodMinutes,
        targetPercent = targetPercent,
        setupState = setupState.name,
        setupNextWeekday = setupNextWeekday,
        updatedAt = updatedAt.toEpochMilli(),
        version = version,
    )

internal fun SemesterEntity.toDomain(): Semester =
    Semester(
        id = id,
        name = name,
        startedOn = LocalDate.parse(startedOn),
        endedOn = endedOn?.let(LocalDate::parse),
        isCurrent = isCurrent,
        updatedAt = Instant.ofEpochMilli(updatedAt),
        version = version,
        archivedAt = archivedAt?.let(Instant::ofEpochMilli),
    )

internal fun SubjectEntity.toDomain(): Subject =
    Subject(
        id = id,
        semesterId = semesterId,
        name = name,
        nameKey = nameKey,
        archivedAt = archivedAt?.let(Instant::ofEpochMilli),
        updatedAt = Instant.ofEpochMilli(updatedAt),
        version = version,
    )

internal fun OpeningBalanceEntity.toDomain(): OpeningBalance =
    OpeningBalance(
        subjectId = subjectId,
        attendedPeriods = attendedPeriods,
        totalPeriods = totalPeriods,
    )

internal fun SubjectWithBalanceRow.toDomain(): SubjectWithBalance =
    SubjectWithBalance(
        subject = subject.toDomain(),
        openingBalance = openingBalance?.toDomain(),
    )

internal fun ClassSlotEntity.toDomain(): ClassSlot =
    ClassSlot(
        id = id,
        subjectId = subjectId,
        weekday = weekday,
        timeRange = TimeRange(startTime.toLocalTime(), endTime.toLocalTime()),
        weight = weight,
        archivedAt = archivedAt?.let(Instant::ofEpochMilli),
        updatedAt = Instant.ofEpochMilli(updatedAt),
        createdAt = Instant.ofEpochMilli(createdAt),
        version = version,
    )
