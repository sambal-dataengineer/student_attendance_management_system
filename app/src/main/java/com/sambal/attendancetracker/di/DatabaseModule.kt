package com.sambal.attendancetracker.di

import android.content.Context
import androidx.room.Room
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.AttendanceEventDao
import com.sambal.attendancetracker.data.local.dao.CheckInDao
import com.sambal.attendancetracker.data.local.dao.HolidayDao
import com.sambal.attendancetracker.data.local.dao.NotificationLogDao
import com.sambal.attendancetracker.data.local.dao.SemesterDao
import com.sambal.attendancetracker.data.local.dao.SettingsDao
import com.sambal.attendancetracker.data.local.dao.SlotDao
import com.sambal.attendancetracker.data.local.dao.SubjectDao
import com.sambal.attendancetracker.data.repository.AttendanceEventRepositoryImpl
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.NotificationLogRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.repository.AttendanceEventRepository
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideAttendanceDatabase(
        @ApplicationContext context: Context,
    ): AttendanceDatabase =
        Room
            .databaseBuilder(
                context = context,
                klass = AttendanceDatabase::class.java,
                name = AttendanceDatabase.DATABASE_NAME,
            ).addMigrations(
                AttendanceDatabase.MIGRATION_1_2,
                AttendanceDatabase.MIGRATION_2_3,
            ).build()

    @Provides
    fun provideSettingsDao(database: AttendanceDatabase): SettingsDao = database.settingsDao()

    @Provides
    fun provideSemesterDao(database: AttendanceDatabase): SemesterDao = database.semesterDao()

    @Provides
    fun provideSubjectDao(database: AttendanceDatabase): SubjectDao = database.subjectDao()

    @Provides
    fun provideSlotDao(database: AttendanceDatabase): SlotDao = database.slotDao()

    @Provides
    fun provideCheckInDao(database: AttendanceDatabase): CheckInDao = database.checkInDao()

    @Provides
    fun provideAttendanceEventDao(database: AttendanceDatabase): AttendanceEventDao = database.attendanceEventDao()

    @Provides
    fun provideHolidayDao(database: AttendanceDatabase): HolidayDao = database.holidayDao()

    @Provides
    fun provideNotificationLogDao(database: AttendanceDatabase): NotificationLogDao = database.notificationLogDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindSemesterRepository(impl: SemesterRepositoryImpl): SemesterRepository

    @Binds
    @Singleton
    abstract fun bindSubjectRepository(impl: SubjectRepositoryImpl): SubjectRepository

    @Binds
    @Singleton
    abstract fun bindSlotRepository(impl: SlotRepositoryImpl): SlotRepository

    @Binds
    @Singleton
    abstract fun bindCheckInRepository(impl: CheckInRepositoryImpl): CheckInRepository

    @Binds
    @Singleton
    abstract fun bindAttendanceEventRepository(impl: AttendanceEventRepositoryImpl): AttendanceEventRepository

    @Binds
    @Singleton
    abstract fun bindHolidayRepository(impl: HolidayRepositoryImpl): HolidayRepository

    @Binds
    @Singleton
    abstract fun bindNotificationLogRepository(impl: NotificationLogRepositoryImpl): NotificationLogRepository
}
