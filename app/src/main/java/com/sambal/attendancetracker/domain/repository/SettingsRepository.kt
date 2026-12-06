package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.SetupState
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    /** Observes the single settings row so UI and workers react to target or period changes. */
    fun observeSettings(): Flow<AppSettings>

    /** Returns the settings row, creating default values on first use. */
    suspend fun getSettings(): AppSettings

    /** Updates period length and/or target percent after validating domain bounds. */
    suspend fun updatePreferences(
        periodMinutes: Int,
        targetPercent: Int,
    ): AppSettings

    /** Updates onboarding progress so setup can resume after process death. */
    suspend fun updateSetupProgress(
        setupState: SetupState,
        setupNextWeekday: Int,
    ): AppSettings

    /** Clears every local database table inside a transaction for local data deletion. */
    suspend fun clearAllData()
}
