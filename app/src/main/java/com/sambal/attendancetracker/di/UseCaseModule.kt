package com.sambal.attendancetracker.di

import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.NextClassEnd
import com.sambal.attendancetracker.domain.usecase.ObserveCheckInHistory
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.ObservePortalSubjects
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.domain.usecase.UpdateSubjectFromPortal
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {
    @Provides
    fun provideNextClassEnd(
        clock: Clock,
        settingsRepository: SettingsRepository,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        slotRepository: SlotRepository,
        holidayRepository: HolidayRepository,
    ): NextClassEnd =
        NextClassEnd(
            clock = clock,
            settingsRepository = settingsRepository,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            holidayRepository = holidayRepository,
        )

    @Provides
    fun provideEnsureCheckIns(
        clock: Clock,
        settingsRepository: SettingsRepository,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        slotRepository: SlotRepository,
        holidayRepository: HolidayRepository,
        checkInRepository: CheckInRepository,
    ): EnsureCheckIns =
        EnsureCheckIns(
            clock = clock,
            settingsRepository = settingsRepository,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            holidayRepository = holidayRepository,
            checkInRepository = checkInRepository,
        )

    @Provides
    fun provideAnswerCheckIn(
        clock: Clock,
        checkInRepository: CheckInRepository,
        holidayRepository: HolidayRepository,
    ): AnswerCheckIn =
        AnswerCheckIn(
            clock = clock,
            checkInRepository = checkInRepository,
            holidayRepository = holidayRepository,
        )

    @Provides
    fun provideUndoLastAnswer(
        clock: Clock,
        checkInRepository: CheckInRepository,
    ): UndoLastAnswer =
        UndoLastAnswer(
            clock = clock,
            checkInRepository = checkInRepository,
        )

    @Provides
    fun provideChangeAnswer(
        clock: Clock,
        checkInRepository: CheckInRepository,
        holidayRepository: HolidayRepository,
    ): ChangeAnswer =
        ChangeAnswer(
            clock = clock,
            checkInRepository = checkInRepository,
            holidayRepository = holidayRepository,
        )

    @Provides
    fun provideObservePendingCheckIns(checkInRepository: CheckInRepository): ObservePendingCheckIns =
        ObservePendingCheckIns(checkInRepository = checkInRepository)

    @Provides
    fun provideObserveCheckInHistory(checkInRepository: CheckInRepository): ObserveCheckInHistory =
        ObserveCheckInHistory(checkInRepository = checkInRepository)

    @Provides
    fun provideObserveStats(
        settingsRepository: SettingsRepository,
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        slotRepository: SlotRepository,
        checkInRepository: CheckInRepository,
    ): ObserveStats =
        ObserveStats(
            settingsRepository = settingsRepository,
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            slotRepository = slotRepository,
            checkInRepository = checkInRepository,
        )

    @Provides
    fun provideCalculateWhatIf(): CalculateWhatIf = CalculateWhatIf()

    @Provides
    fun provideObservePortalSubjects(
        semesterRepository: SemesterRepository,
        subjectRepository: SubjectRepository,
        checkInRepository: CheckInRepository,
    ): ObservePortalSubjects =
        ObservePortalSubjects(
            semesterRepository = semesterRepository,
            subjectRepository = subjectRepository,
            checkInRepository = checkInRepository,
        )

    @Provides
    fun provideUpdateSubjectFromPortal(subjectRepository: SubjectRepository): UpdateSubjectFromPortal =
        UpdateSubjectFromPortal(subjectRepository = subjectRepository)
}
