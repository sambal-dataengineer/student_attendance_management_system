package com.sambal.attendancetracker.domain.model

enum class OnboardingStep {
    WELCOME,
    PERIOD_LENGTH,
    TARGET_PERCENT,
    BASICS_DONE,
    TIMETABLE_DAY,
    TIMETABLE_SUMMARY,
    OPENING_COUNTS,
    ALL_SET,
    ;

    fun previousOrNull(): OnboardingStep? =
        when (this) {
            WELCOME -> null
            PERIOD_LENGTH -> WELCOME
            TARGET_PERCENT -> PERIOD_LENGTH
            BASICS_DONE -> TARGET_PERCENT
            TIMETABLE_DAY -> BASICS_DONE
            TIMETABLE_SUMMARY -> TIMETABLE_DAY
            OPENING_COUNTS -> TIMETABLE_SUMMARY
            ALL_SET -> OPENING_COUNTS
        }
}

data class OnboardingProgress(
    val currentStep: OnboardingStep = OnboardingStep.WELCOME,
    val isBasicsDone: Boolean = false,
    val isSetupComplete: Boolean = false,
)
