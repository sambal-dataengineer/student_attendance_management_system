package com.sambal.attendancetracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpeningBalanceValidatorTest {
    @Test
    fun validate_blankInputsRespectAllowBothBlankFlag() {
        val allowed = OpeningBalanceValidator.validate(" ", "", allowBothBlank = true)
        assertEquals(
            OpeningBalanceValidationResult.Valid(attended = 0, total = 0, isProvided = false),
            allowed,
        )
        val disallowed = OpeningBalanceValidator.validate(" ", "", allowBothBlank = false)
        assertEquals(OpeningBalanceValidationResult.Incomplete, disallowed)
    }

    @Test
    fun validate_singleBlankOrNonNumericOrNegative_returnsExpectedError() {
        assertEquals(
            OpeningBalanceValidationResult.Incomplete,
            OpeningBalanceValidator.validate("5", "", allowBothBlank = true),
        )
        assertEquals(
            OpeningBalanceValidationResult.Incomplete,
            OpeningBalanceValidator.validate("", "5", allowBothBlank = true),
        )
        assertEquals(
            OpeningBalanceValidationResult.InvalidNumbers,
            OpeningBalanceValidator.validate("abc", "10", allowBothBlank = false),
        )
        assertEquals(
            OpeningBalanceValidationResult.InvalidNumbers,
            OpeningBalanceValidator.validate("-1", "10", allowBothBlank = false),
        )
    }

    @Test
    fun validate_attendedExceedingTotalAndValidBounds() {
        assertEquals(
            OpeningBalanceValidationResult.AttendedExceedsTotal,
            OpeningBalanceValidator.validate("11", "10", allowBothBlank = false),
        )
        assertEquals(
            OpeningBalanceValidationResult.Valid(attended = 8, total = 10, isProvided = true),
            OpeningBalanceValidator.validate(" 8 ", " 10 ", allowBothBlank = false),
        )
        assertEquals(
            OpeningBalanceValidationResult.Valid(attended = 0, total = 0, isProvided = true),
            OpeningBalanceValidator.validate("0", "0", allowBothBlank = false),
        )
    }

    @Test
    fun onboardingStep_previousOrNullCoversAllSteps() {
        assertNull(OnboardingStep.WELCOME.previousOrNull())
        assertEquals(OnboardingStep.WELCOME, OnboardingStep.PERIOD_LENGTH.previousOrNull())
        assertEquals(OnboardingStep.PERIOD_LENGTH, OnboardingStep.TARGET_PERCENT.previousOrNull())
        assertEquals(OnboardingStep.TARGET_PERCENT, OnboardingStep.BASICS_DONE.previousOrNull())
        assertEquals(OnboardingStep.BASICS_DONE, OnboardingStep.TIMETABLE_DAY.previousOrNull())
        assertEquals(OnboardingStep.TIMETABLE_DAY, OnboardingStep.TIMETABLE_SUMMARY.previousOrNull())
        assertEquals(OnboardingStep.TIMETABLE_SUMMARY, OnboardingStep.OPENING_COUNTS.previousOrNull())
        assertEquals(OnboardingStep.OPENING_COUNTS, OnboardingStep.ALL_SET.previousOrNull())
    }
}
