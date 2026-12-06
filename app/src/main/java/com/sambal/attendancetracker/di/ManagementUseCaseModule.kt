package com.sambal.attendancetracker.di

import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.usecase.BuildAttendanceRecordsCsv
import com.sambal.attendancetracker.domain.usecase.BuildSubjectSummaryCsv
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.StartNewSemester
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
object ManagementUseCaseModule {
    @Provides
    fun provideMarkHoliday(
        clock: Clock,
        holidayRepository: HolidayRepository,
        notificationCanceller: CheckInNotificationCanceller,
        alarmScheduler: AlarmScheduler,
    ): MarkHoliday =
        MarkHoliday(
            clock = clock,
            holidayRepository = holidayRepository,
            notificationCanceller = notificationCanceller,
            alarmScheduler = alarmScheduler,
        )

    @Provides
    fun provideRemoveHoliday(
        clock: Clock,
        holidayRepository: HolidayRepository,
        ensureCheckIns: EnsureCheckIns,
        checkInRepository: CheckInRepository,
        alarmScheduler: AlarmScheduler,
    ): RemoveHoliday =
        RemoveHoliday(
            clock = clock,
            holidayRepository = holidayRepository,
            ensureCheckIns = ensureCheckIns,
            checkInRepository = checkInRepository,
            alarmScheduler = alarmScheduler,
        )

    @Provides
    fun provideBuildAttendanceRecordsCsv(
        clock: Clock,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        checkInRepository: CheckInRepository,
    ): BuildAttendanceRecordsCsv =
        BuildAttendanceRecordsCsv(
            clock = clock,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            checkInRepository = checkInRepository,
        )

    @Provides
    fun provideBuildSubjectSummaryCsv(
        clock: Clock,
        observeStats: ObserveStats,
    ): BuildSubjectSummaryCsv =
        BuildSubjectSummaryCsv(
            clock = clock,
            observeStats = observeStats,
        )

    @Provides
    fun provideStartNewSemester(
        clock: Clock,
        semesterRepository: SemesterRepository,
        notificationCanceller: CheckInNotificationCanceller,
        alarmScheduler: AlarmScheduler,
    ): StartNewSemester =
        StartNewSemester(
            clock = clock,
            semesterRepository = semesterRepository,
            notificationCanceller = notificationCanceller,
            alarmScheduler = alarmScheduler,
        )
}
