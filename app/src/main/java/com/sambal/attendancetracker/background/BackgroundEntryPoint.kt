package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackgroundEntryPoint {
    fun notificationCoordinator(): CheckInNotificationCoordinator

    fun actionProcessor(): CheckInActionProcessor

    fun alarmScheduler(): AlarmScheduler

    fun notificationHelper(): NotificationHelper

    fun settingsRepository(): SettingsRepository

    fun semesterRepository(): SemesterRepository

    fun subjectRepository(): SubjectRepository

    fun slotRepository(): SlotRepository

    fun checkInRepository(): CheckInRepository

    fun holidayRepository(): HolidayRepository

    fun notificationLogRepository(): NotificationLogRepository
}
