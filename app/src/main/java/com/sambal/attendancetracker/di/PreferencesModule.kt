package com.sambal.attendancetracker.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.sambal.attendancetracker.data.local.OnboardingPreferencesStore
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private const val ONBOARDING_PREFS_FILE = "attendance_preferences"

@Module
@InstallIn(SingletonComponent::class)
object PreferencesModule {
    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(ONBOARDING_PREFS_FILE) },
        )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PreferencesBindingsModule {
    @Binds
    @Singleton
    abstract fun bindOnboardingProgressStore(impl: OnboardingPreferencesStore): OnboardingProgressStore
}
