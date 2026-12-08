package com.sambal.attendancetracker.debugdemo

import com.sambal.attendancetracker.presentation.settings.SettingsDemoAction
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DebugDemoModule {
    @Binds
    @Singleton
    abstract fun bindSettingsDemoAction(impl: DebugSettingsDemoAction): SettingsDemoAction
}
