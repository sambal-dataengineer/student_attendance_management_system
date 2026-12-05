package com.sambal.attendancetracker.domain.attendance

private const val MIN_PERIOD_MINUTES = 20
private const val MAX_PERIOD_MINUTES = 180
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2
private const val DOUBLE_SCALE = 2
private const val THREE_HALVES_NUMERATOR = 3

sealed interface WeightSuggestion {
    data class Suggested(
        val weight: Int,
    ) : WeightSuggestion

    data object NeedsChoice : WeightSuggestion
}

/**
 * Suggests weight 1 or 2 from class and period durations so slots over two periods prompt the user
 * instead of guessing.
 */
fun suggestWeight(
    durationMinutes: Int,
    periodMinutes: Int,
): WeightSuggestion {
    require(periodMinutes in MIN_PERIOD_MINUTES..MAX_PERIOD_MINUTES) {
        "Period length must be between $MIN_PERIOD_MINUTES and $MAX_PERIOD_MINUTES minutes, " +
            "got $periodMinutes."
    }
    require(durationMinutes > 0) {
        "Class duration must be positive, got $durationMinutes."
    }
    return when {
        durationMinutes > WEIGHT_TWO * periodMinutes -> WeightSuggestion.NeedsChoice
        // Cross-multiply integers so exact 1.5x thresholds never depend on floating-point precision.
        durationMinutes * DOUBLE_SCALE >= periodMinutes * THREE_HALVES_NUMERATOR ->
            WeightSuggestion.Suggested(WEIGHT_TWO)
        else -> WeightSuggestion.Suggested(WEIGHT_ONE)
    }
}
