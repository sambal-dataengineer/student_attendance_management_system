package com.sambal.attendancetracker.domain.model

import com.sambal.attendancetracker.domain.attendance.AttendanceMath

sealed interface OpeningBalanceValidationResult {
    data class Valid(
        val attended: Int,
        val total: Int,
        val isProvided: Boolean,
    ) : OpeningBalanceValidationResult

    data object Incomplete : OpeningBalanceValidationResult

    data object InvalidNumbers : OpeningBalanceValidationResult

    data object AttendedExceedsTotal : OpeningBalanceValidationResult
}

object OpeningBalanceValidator {
    fun validate(
        rawAttended: String,
        rawTotal: String,
        allowBothBlank: Boolean,
    ): OpeningBalanceValidationResult {
        val attendedText = rawAttended.trim()
        val totalText = rawTotal.trim()
        return when {
            attendedText.isEmpty() && totalText.isEmpty() ->
                if (allowBothBlank) {
                    OpeningBalanceValidationResult.Valid(
                        attended = 0,
                        total = 0,
                        isProvided = false,
                    )
                } else {
                    OpeningBalanceValidationResult.Incomplete
                }
            attendedText.isEmpty() || totalText.isEmpty() ->
                OpeningBalanceValidationResult.Incomplete
            else -> validateNonBlankNumbers(attendedText, totalText)
        }
    }

    private fun validateNonBlankNumbers(
        attendedText: String,
        totalText: String,
    ): OpeningBalanceValidationResult {
        val attended = attendedText.toIntOrNull()?.takeIf { it >= 0 }
        val total = totalText.toIntOrNull()?.takeIf { it >= 0 }
        return if (attended == null || total == null) {
            OpeningBalanceValidationResult.InvalidNumbers
        } else if (runCatching { AttendanceMath.openingBalance(attended, total) }.isFailure) {
            OpeningBalanceValidationResult.AttendedExceedsTotal
        } else {
            OpeningBalanceValidationResult.Valid(
                attended = attended,
                total = total,
                isProvided = true,
            )
        }
    }
}
