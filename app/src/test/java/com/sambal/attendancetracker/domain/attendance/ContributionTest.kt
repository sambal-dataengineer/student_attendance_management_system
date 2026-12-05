package com.sambal.attendancetracker.domain.attendance

import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ContributionTest {
    @Test
    fun allValidAnswerAndWeightCombinations_returnExpectedContributions() {
        val cases =
            listOf(
                Triple(Answer.ATTENDED, 1, AttendanceCount(attended = 1, total = 1)),
                Triple(Answer.ATTENDED, 2, AttendanceCount(attended = 2, total = 2)),
                Triple(Answer.PARTIAL, 2, AttendanceCount(attended = 1, total = 2)),
                Triple(Answer.ABSENT, 1, AttendanceCount(attended = 0, total = 1)),
                Triple(Answer.ABSENT, 2, AttendanceCount(attended = 0, total = 2)),
                Triple(Answer.BUNKED, 1, AttendanceCount(attended = 0, total = 1)),
                Triple(Answer.BUNKED, 2, AttendanceCount(attended = 0, total = 2)),
                Triple(Answer.CANCELLED, 1, AttendanceCount.ZERO),
                Triple(Answer.CANCELLED, 2, AttendanceCount.ZERO),
                Triple(Answer.HOLIDAY, 1, AttendanceCount.ZERO),
                Triple(Answer.HOLIDAY, 2, AttendanceCount.ZERO),
            )

        for ((answer, weight, expected) in cases) {
            assertEquals("Failed for $answer with weight=$weight", expected, Contribution.of(answer, weight))
        }
    }

    @Test
    fun partialWithWeightOne_throwsIllegalArgumentException() {
        assertThrows(IllegalArgumentException::class.java) {
            Contribution.of(Answer.PARTIAL, weight = 1)
        }
    }

    @Test
    fun invalidWeights_throwIllegalArgumentExceptionForEveryAnswer() {
        val invalidWeights = listOf(-1, 0, 3, 4)
        for (answer in Answer.entries) {
            for (weight in invalidWeights) {
                assertThrows(
                    "Expected failure for $answer with weight=$weight",
                    IllegalArgumentException::class.java,
                ) {
                    Contribution.of(answer, weight)
                }
            }
        }
    }
}
