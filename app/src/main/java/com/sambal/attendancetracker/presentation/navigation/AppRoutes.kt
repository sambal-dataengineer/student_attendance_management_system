package com.sambal.attendancetracker.presentation.navigation

import com.sambal.attendancetracker.domain.model.OnboardingStep

object AppRoutes {
    const val ONBOARDING_GRAPH = "onboarding"
    const val ONBOARDING_WELCOME = "onboarding/welcome"
    const val ONBOARDING_PERIOD = "onboarding/period"
    const val ONBOARDING_TARGET = "onboarding/target"
    const val ONBOARDING_DONE = "onboarding/done"
    const val MAIN_SHELL = "main"

    const val TAB_TODAY = "tab/today"
    const val TAB_TIMETABLE = "tab/timetable"
    const val TAB_STATS = "tab/stats"
    const val TAB_SETTINGS = "tab/settings"
}

fun OnboardingStep.toRoute(): String =
    when (this) {
        OnboardingStep.WELCOME -> AppRoutes.ONBOARDING_WELCOME
        OnboardingStep.PERIOD_LENGTH -> AppRoutes.ONBOARDING_PERIOD
        OnboardingStep.TARGET_PERCENT -> AppRoutes.ONBOARDING_TARGET
        OnboardingStep.BASICS_DONE -> AppRoutes.ONBOARDING_DONE
    }
