package com.sambal.attendancetracker.di

import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
object CalendarUseCaseModule {
    @Provides
    fun provideObserveCalendarBounds(
        clock: Clock,
        semesterRepository: SemesterRepository,
    ): ObserveCalendarBounds =
        ObserveCalendarBounds(
            clock = clock,
            semesterRepository = semesterRepository,
        )

    @Provides
    fun provideObserveCalendarMonth(
        clock: Clock,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        slotRepository: SlotRepository,
        checkInRepository: CheckInRepository,
        holidayRepository: HolidayRepository,
    ): ObserveCalendarMonth =
        ObserveCalendarMonth(
            clock = clock,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            checkInRepository = checkInRepository,
            holidayRepository = holidayRepository,
        )
}
