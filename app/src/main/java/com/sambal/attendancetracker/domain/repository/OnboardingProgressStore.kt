package com.sambal.attendancetracker.domain.repository

import com.sambal.attendancetracker.domain.model.OnboardingProgress
import com.sambal.attendancetracker.domain.model.OnboardingStep
import kotlinx.coroutines.flow.Flow

interface OnboardingProgressStore {
    val progress: Flow<OnboardingProgress>

    suspend fun setCurrentStep(step: OnboardingStep)

    suspend fun markBasicsDone()

    suspend fun markSetupComplete()

    suspend fun reset()
}
