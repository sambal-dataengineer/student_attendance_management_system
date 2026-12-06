package com.sambal.attendancetracker.presentation.settings

import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReliableRemindersDiagnosticsTest {
    @Test
    fun emptyLogs_returnsZeroSampleCount() {
        val result = computeReminderDiagnostics(emptyList())
        assertEquals(0, result.sampleCount)
        assertEquals(0L, result.averageDelayMs)
        assertEquals(0L, result.maxDelayMs)
        assertTrue(result.recentEntries.isEmpty())
    }

    @Test
    fun computesAverageMaxOverLastTwenty_andKeepsLastFiveRecentEntries() {
        val base = Instant.parse("2026-12-07T04:20:00Z")
        val entries =
            (1..25).map { index ->
                val scheduled = base.plusSeconds(index * 60L)
                val delayMs = index * 1_000L
                NotificationLogEntry(
                    id = "log-$index",
                    checkInId = "ci-$index",
                    scheduledFor = scheduled,
                    deliveredAt = scheduled.plusMillis(delayMs),
                )
            }

        val result = computeReminderDiagnostics(entries)
        assertEquals(20, result.sampleCount)
        assertEquals(10_500L, result.averageDelayMs)
        assertEquals(20_000L, result.maxDelayMs)
        assertEquals(5, result.recentEntries.size)
        assertEquals("log-1", result.recentEntries.first().id)
        assertEquals("log-5", result.recentEntries.last().id)
    }
}
