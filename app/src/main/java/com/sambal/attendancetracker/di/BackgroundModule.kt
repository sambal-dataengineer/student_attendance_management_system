package com.sambal.attendancetracker.di

import com.sambal.attendancetracker.background.CheckInNotifier
import com.sambal.attendancetracker.background.NextAlarmScheduler
import com.sambal.attendancetracker.background.NotificationHelper
import com.sambal.attendancetracker.background.WorkManagerBackgroundCanceller
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.BackgroundWorkCanceller
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BackgroundModule {
    @Binds
    @Singleton
    abstract fun bindAlarmScheduler(impl: NextAlarmScheduler): AlarmScheduler

    @Binds
    @Singleton
    abstract fun bindCheckInNotifier(impl: NotificationHelper): CheckInNotifier

    @Binds
    @Singleton
    abstract fun bindCheckInNotificationCanceller(impl: NotificationHelper): CheckInNotificationCanceller

    @Binds
    @Singleton
    abstract fun bindBackgroundWorkCanceller(impl: WorkManagerBackgroundCanceller): BackgroundWorkCanceller
}
