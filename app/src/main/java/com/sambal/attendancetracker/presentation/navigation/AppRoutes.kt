package com.sambal.attendancetracker.presentation.navigation

import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.presentation.timetable.AddEditClassViewModel

object AppRoutes {
    const val ONBOARDING_GRAPH = "onboarding"
    const val ONBOARDING_WELCOME = "onboarding/welcome"
    const val ONBOARDING_PERIOD = "onboarding/period"
    const val ONBOARDING_TARGET = "onboarding/target"
    const val ONBOARDING_DONE = "onboarding/done"
    const val ONBOARDING_TIMETABLE_DAY = "onboarding/timetable/day"
    const val ONBOARDING_TIMETABLE_SUMMARY = "onboarding/timetable/summary"
    const val ONBOARDING_OPENING_COUNTS = "onboarding/opening_counts"
    const val ONBOARDING_ALL_SET = "onboarding/all_set"
    const val MAIN_SHELL = "main"

    const val ADD_EDIT_CLASS =
        "class/edit?${AddEditClassViewModel.ARG_WEEKDAY}={${AddEditClassViewModel.ARG_WEEKDAY}}" +
            "&${AddEditClassViewModel.ARG_SLOT_ID}={${AddEditClassViewModel.ARG_SLOT_ID}}" +
            "&${AddEditClassViewModel.ARG_FOCUS}={${AddEditClassViewModel.ARG_FOCUS}}"

    const val TAB_TODAY = "tab/today"
    const val TAB_TIMETABLE = "tab/timetable"
    const val TAB_STATS = "tab/stats"
    const val TAB_SETTINGS = "tab/settings"

    const val CHECKIN_PENDING = "checkin/pending"
    const val CHECKIN_HISTORY = "checkin/history"
    const val CHECKIN_CALENDAR = "checkin/calendar"
    const val STATS_UPDATE = "stats/update"
    const val ARG_FROM_ONBOARDING = "fromOnboarding"
    const val NOTIFICATION_PERMISSION =
        "notifications/permission?$ARG_FROM_ONBOARDING={$ARG_FROM_ONBOARDING}"
    const val RELIABLE_REMINDERS = "settings/reliable_reminders"
    const val SETTINGS_HOLIDAYS = "settings/holidays"
    const val SETTINGS_EXPORT = "settings/export"
    const val SETTINGS_SEMESTER = "settings/semester"
    const val SETTINGS_DELETE_DATA = "settings/delete_data"

    fun notificationPermissionRoute(fromOnboarding: Boolean): String =
        "notifications/permission?$ARG_FROM_ONBOARDING=$fromOnboarding"

    fun addEditClassRoute(
        weekday: Int,
        slotId: String? = null,
        focus: String? = null,
    ): String =
        buildString {
            append("class/edit?${AddEditClassViewModel.ARG_WEEKDAY}=$weekday")
            if (slotId != null) {
                append("&${AddEditClassViewModel.ARG_SLOT_ID}=$slotId")
            }
            if (focus != null) {
                append("&${AddEditClassViewModel.ARG_FOCUS}=$focus")
            }
        }
}

fun OnboardingStep.toRoute(): String =
    when (this) {
        OnboardingStep.WELCOME -> AppRoutes.ONBOARDING_WELCOME
        OnboardingStep.PERIOD_LENGTH -> AppRoutes.ONBOARDING_PERIOD
        OnboardingStep.TARGET_PERCENT -> AppRoutes.ONBOARDING_TARGET
        OnboardingStep.BASICS_DONE -> AppRoutes.ONBOARDING_DONE
        OnboardingStep.TIMETABLE_DAY -> AppRoutes.ONBOARDING_TIMETABLE_DAY
        OnboardingStep.TIMETABLE_SUMMARY -> AppRoutes.ONBOARDING_TIMETABLE_SUMMARY
        OnboardingStep.OPENING_COUNTS -> AppRoutes.ONBOARDING_OPENING_COUNTS
        OnboardingStep.ALL_SET -> AppRoutes.ONBOARDING_ALL_SET
    }

data class SettingsNavActions(
    val onOpenReliableReminders: () -> Unit = {},
    val onOpenNotificationPermission: () -> Unit = {},
    val onOpenSemester: () -> Unit = {},
    val onOpenHolidays: () -> Unit = {},
    val onOpenExportData: () -> Unit = {},
    val onOpenDeleteData: () -> Unit = {},
)
