package com.sambal.attendancetracker.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sambal.attendancetracker.domain.model.OnboardingProgress
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class OnboardingPreferencesStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : OnboardingProgressStore {
        override val progress: Flow<OnboardingProgress> =
            dataStore.data.map { preferences ->
                val rawStep = preferences[KEY_CURRENT_STEP]
                val step =
                    OnboardingStep.entries.firstOrNull { it.name == rawStep }
                        ?: OnboardingStep.WELCOME
                val isBasicsDone = preferences[KEY_BASICS_DONE] ?: false
                OnboardingProgress(
                    currentStep = step,
                    isBasicsDone = isBasicsDone,
                )
            }

        override suspend fun setCurrentStep(step: OnboardingStep) {
            dataStore.edit { preferences ->
                preferences[KEY_CURRENT_STEP] = step.name
            }
        }

        override suspend fun markBasicsDone() {
            dataStore.edit { preferences ->
                preferences[KEY_CURRENT_STEP] = OnboardingStep.BASICS_DONE.name
                preferences[KEY_BASICS_DONE] = true
            }
        }

        override suspend fun reset() {
            dataStore.edit { preferences ->
                preferences.remove(KEY_CURRENT_STEP)
                preferences.remove(KEY_BASICS_DONE)
            }
        }

        private companion object {
            val KEY_CURRENT_STEP = stringPreferencesKey("onboarding_current_step")
            val KEY_BASICS_DONE = booleanPreferencesKey("onboarding_basics_done")
        }
    }
