package com.sambal.attendancetracker.domain.attendance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WeightSuggestionTest {
    @Test
    fun boundariesForStandard50MinutePeriod_suggestCorrectWeightOrChoice() {
        val period = 50
        assertEquals(WeightSuggestion.Suggested(1), suggestWeight(durationMinutes = 74, periodMinutes = period))
        assertEquals(WeightSuggestion.Suggested(2), suggestWeight(durationMinutes = 75, periodMinutes = period))
        assertEquals(WeightSuggestion.Suggested(2), suggestWeight(durationMinutes = 100, periodMinutes = period))
        assertEquals(WeightSuggestion.NeedsChoice, suggestWeight(durationMinutes = 101, periodMinutes = period))
    }

    @Test
    fun boundariesForOdd45MinutePeriod_avoidFloatingPointErrors() {
        val period = 45
        // 1.5 * 45 = 67.5 -> 67 is under, 68 is >= 1.5x
        assertEquals(WeightSuggestion.Suggested(1), suggestWeight(durationMinutes = 67, periodMinutes = period))
        assertEquals(WeightSuggestion.Suggested(2), suggestWeight(durationMinutes = 68, periodMinutes = period))
        assertEquals(WeightSuggestion.Suggested(2), suggestWeight(durationMinutes = 90, periodMinutes = period))
        assertEquals(WeightSuggestion.NeedsChoice, suggestWeight(durationMinutes = 91, periodMinutes = period))
    }

    @Test
    fun validPeriodBounds_accept20And180() {
        assertEquals(WeightSuggestion.Suggested(1), suggestWeight(durationMinutes = 20, periodMinutes = 20))
        assertEquals(WeightSuggestion.Suggested(2), suggestWeight(durationMinutes = 30, periodMinutes = 20))
        assertEquals(WeightSuggestion.Suggested(2), suggestWeight(durationMinutes = 270, periodMinutes = 180))
        assertEquals(WeightSuggestion.NeedsChoice, suggestWeight(durationMinutes = 361, periodMinutes = 180))
    }

    @Test
    fun invalidPeriodOrDuration_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException::class.java) {
            suggestWeight(durationMinutes = 50, periodMinutes = 19)
        }
        assertThrows(IllegalArgumentException::class.java) {
            suggestWeight(durationMinutes = 50, periodMinutes = 181)
        }
        assertThrows(IllegalArgumentException::class.java) {
            suggestWeight(durationMinutes = 0, periodMinutes = 50)
        }
        assertThrows(IllegalArgumentException::class.java) {
            suggestWeight(durationMinutes = -30, periodMinutes = 50)
        }
    }
}
