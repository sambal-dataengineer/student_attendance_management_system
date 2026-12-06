package com.sambal.attendancetracker.domain.model

import java.time.Instant

enum class SetupState {
    IN_PROGRESS,
    ACTIVE,
}

data class AppSettings(
    val periodMinutes: Int = DEFAULT_PERIOD_MINUTES,
    val targetPercent: Int = DEFAULT_TARGET_PERCENT,
    val setupState: SetupState = SetupState.IN_PROGRESS,
    val setupNextWeekday: Int = MIN_WEEKDAY,
    val updatedAt: Instant = Instant.EPOCH,
) {
    init {
        require(periodMinutes in MIN_PERIOD_MINUTES..MAX_PERIOD_MINUTES) {
            "Period minutes must be within $MIN_PERIOD_MINUTES..$MAX_PERIOD_MINUTES, got $periodMinutes."
        }
        require(targetPercent in MIN_TARGET_PERCENT..MAX_TARGET_PERCENT) {
            "Target percent must be within $MIN_TARGET_PERCENT..$MAX_TARGET_PERCENT, got $targetPercent."
        }
        require(setupNextWeekday in MIN_WEEKDAY..MAX_WEEKDAY) {
            "Setup weekday must be within $MIN_WEEKDAY..$MAX_WEEKDAY, got $setupNextWeekday."
        }
    }

    companion object {
        const val DEFAULT_PERIOD_MINUTES = 50
        const val MIN_PERIOD_MINUTES = 20
        const val MAX_PERIOD_MINUTES = 180
        const val DEFAULT_TARGET_PERCENT = 75
        const val MIN_TARGET_PERCENT = 1
        const val MAX_TARGET_PERCENT = 99
        const val MIN_WEEKDAY = 0
        const val MAX_WEEKDAY = 6
    }
}
