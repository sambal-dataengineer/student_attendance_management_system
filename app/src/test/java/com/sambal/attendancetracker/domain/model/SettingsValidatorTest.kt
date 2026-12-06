package com.sambal.attendancetracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsValidatorTest {
    @Test
    fun periodPresets_matchExpectedValues() {
        assertEquals(listOf(45, 50, 55, 60), SettingsValidator.PERIOD_PRESETS)
    }

    @Test
    fun validatePeriodMinutes_stringBoundaries_returnExpectedResults() {
        assertEquals(PeriodValidationResult.Valid(20), SettingsValidator.validatePeriodMinutes("20"))
        assertEquals(PeriodValidationResult.Valid(50), SettingsValidator.validatePeriodMinutes(" 50 "))
        assertEquals(PeriodValidationResult.Valid(180), SettingsValidator.validatePeriodMinutes("180"))

        assertEquals(PeriodValidationResult.Empty, SettingsValidator.validatePeriodMinutes(""))
        assertEquals(PeriodValidationResult.Empty, SettingsValidator.validatePeriodMinutes("   "))
        assertEquals(PeriodValidationResult.NotANumber, SettingsValidator.validatePeriodMinutes("abc"))
        assertEquals(PeriodValidationResult.NotANumber, SettingsValidator.validatePeriodMinutes("50.5"))

        val expectedRangeError = PeriodValidationResult.OutOfRange(min = 20, max = 180)
        assertEquals(expectedRangeError, SettingsValidator.validatePeriodMinutes("19"))
        assertEquals(expectedRangeError, SettingsValidator.validatePeriodMinutes("181"))
        assertEquals(expectedRangeError, SettingsValidator.validatePeriodMinutes("-5"))
    }

    @Test
    fun validatePeriodMinutes_intBoundaries_returnExpectedResults() {
        assertEquals(PeriodValidationResult.Valid(20), SettingsValidator.validatePeriodMinutes(20))
        assertEquals(PeriodValidationResult.Valid(180), SettingsValidator.validatePeriodMinutes(180))

        val expectedRangeError = PeriodValidationResult.OutOfRange(min = 20, max = 180)
        assertEquals(expectedRangeError, SettingsValidator.validatePeriodMinutes(19))
        assertEquals(expectedRangeError, SettingsValidator.validatePeriodMinutes(181))
    }

    @Test
    fun validateTargetPercent_boundaries_returnExpectedResults() {
        assertEquals(TargetValidationResult.Valid(1), SettingsValidator.validateTargetPercent(1))
        assertEquals(TargetValidationResult.Valid(75), SettingsValidator.validateTargetPercent(75))
        assertEquals(TargetValidationResult.Valid(99), SettingsValidator.validateTargetPercent(99))

        val expectedRangeError = TargetValidationResult.OutOfRange(min = 1, max = 99)
        assertEquals(expectedRangeError, SettingsValidator.validateTargetPercent(0))
        assertEquals(expectedRangeError, SettingsValidator.validateTargetPercent(100))
        assertEquals(expectedRangeError, SettingsValidator.validateTargetPercent(-1))
    }

    @Test
    fun onboardingStepAndProgress_exposeExpectedDefaultsAndPreviousSteps() {
        val defaultProgress = OnboardingProgress()
        assertEquals(OnboardingStep.WELCOME, defaultProgress.currentStep)
        assertFalse(defaultProgress.isBasicsDone)

        assertNull(OnboardingStep.WELCOME.previousOrNull())
        assertEquals(OnboardingStep.WELCOME, OnboardingStep.PERIOD_LENGTH.previousOrNull())
        assertEquals(OnboardingStep.PERIOD_LENGTH, OnboardingStep.TARGET_PERCENT.previousOrNull())
        assertEquals(OnboardingStep.TARGET_PERCENT, OnboardingStep.BASICS_DONE.previousOrNull())
    }
}
