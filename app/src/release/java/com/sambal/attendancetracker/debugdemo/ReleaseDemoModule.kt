package com.sambal.attendancetracker.debugdemo

import com.sambal.attendancetracker.presentation.settings.NoOpSettingsDemoAction
import com.sambal.attendancetracker.presentation.settings.SettingsDemoAction
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object ReleaseDemoModule {
    @Provides
    fun provideSettingsDemoAction(): SettingsDemoAction = NoOpSettingsDemoAction
}
