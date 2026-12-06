package com.sambal.attendancetracker.di

import com.sambal.attendancetracker.domain.schedule.AppTime
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideAppClock(): Clock = Clock.system(AppTime.ZONE_ID)
}
