package com.sambal.attendancetracker.domain.model

private const val PRESET_45 = 45
private const val PRESET_55 = 55
private const val PRESET_60 = 60

sealed interface PeriodValidationResult {
    data class Valid(
        val minutes: Int,
    ) : PeriodValidationResult

    data object Empty : PeriodValidationResult

    data object NotANumber : PeriodValidationResult

    data class OutOfRange(
        val min: Int,
        val max: Int,
    ) : PeriodValidationResult
}

sealed interface TargetValidationResult {
    data class Valid(
        val percent: Int,
    ) : TargetValidationResult

    data class OutOfRange(
        val min: Int,
        val max: Int,
    ) : TargetValidationResult
}

object SettingsValidator {
    val PERIOD_PRESETS: List<Int> =
        listOf(
            PRESET_45,
            AppSettings.DEFAULT_PERIOD_MINUTES,
            PRESET_55,
            PRESET_60,
        )

    fun validatePeriodMinutes(raw: String): PeriodValidationResult {
        val trimmed = raw.trim()
        val parsed = trimmed.toIntOrNull()
        return when {
            trimmed.isEmpty() -> PeriodValidationResult.Empty
            parsed == null -> PeriodValidationResult.NotANumber
            else -> validatePeriodMinutes(parsed)
        }
    }

    fun validatePeriodMinutes(minutes: Int): PeriodValidationResult =
        if (minutes in AppSettings.MIN_PERIOD_MINUTES..AppSettings.MAX_PERIOD_MINUTES) {
            PeriodValidationResult.Valid(minutes)
        } else {
            PeriodValidationResult.OutOfRange(
                min = AppSettings.MIN_PERIOD_MINUTES,
                max = AppSettings.MAX_PERIOD_MINUTES,
            )
        }

    fun validateTargetPercent(percent: Int): TargetValidationResult =
        if (percent in AppSettings.MIN_TARGET_PERCENT..AppSettings.MAX_TARGET_PERCENT) {
            TargetValidationResult.Valid(percent)
        } else {
            TargetValidationResult.OutOfRange(
                min = AppSettings.MIN_TARGET_PERCENT,
                max = AppSettings.MAX_TARGET_PERCENT,
            )
        }
}
