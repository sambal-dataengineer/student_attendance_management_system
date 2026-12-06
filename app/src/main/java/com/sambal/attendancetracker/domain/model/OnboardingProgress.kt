package com.sambal.attendancetracker.domain.model

enum class OnboardingStep {
    WELCOME,
    PERIOD_LENGTH,
    TARGET_PERCENT,
    BASICS_DONE,
    ;

    fun previousOrNull(): OnboardingStep? =
        when (this) {
            WELCOME -> null
            PERIOD_LENGTH -> WELCOME
            TARGET_PERCENT -> PERIOD_LENGTH
            BASICS_DONE -> TARGET_PERCENT
        }
}

data class OnboardingProgress(
    val currentStep: OnboardingStep = OnboardingStep.WELCOME,
    val isBasicsDone: Boolean = false,
)
