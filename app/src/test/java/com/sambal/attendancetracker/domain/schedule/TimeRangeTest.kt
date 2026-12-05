package com.sambal.attendancetracker.domain.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class TimeRangeTest {
    @Test
    fun timeRange_computesDurationAndRejectsInvalidBounds() {
        val range = TimeRange(LocalTime.of(9, 0), LocalTime.of(10, 40))
        assertEquals(100, range.durationMinutes)

        assertThrows(IllegalArgumentException::class.java) {
            TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TimeRange(LocalTime.of(10, 0), LocalTime.of(9, 50))
        }
    }

    @Test
    fun overlaps_handlesOverlappingTouchingIdenticalAndContainedRanges() {
        val morning = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50))
        val touchingAfter = TimeRange(LocalTime.of(9, 50), LocalTime.of(10, 40))
        val overlapping = TimeRange(LocalTime.of(9, 30), LocalTime.of(10, 20))
        val containing = TimeRange(LocalTime.of(8, 30), LocalTime.of(11, 0))

        assertFalse(overlaps(morning, touchingAfter))
        assertFalse(overlaps(touchingAfter, morning))
        assertTrue(overlaps(morning, overlapping))
        assertTrue(overlaps(overlapping, morning))
        assertTrue(overlaps(morning, morning))
        assertTrue(overlaps(morning, containing))
        assertTrue(overlaps(containing, morning))
    }

    @Test
    fun findOverlap_respectsIgnoreIdOnEdit() {
        val slots =
            listOf(
                SlotRange(
                    id = "slot-1",
                    subjectLabel = "Maths",
                    range = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                ),
                SlotRange(
                    id = "slot-2",
                    subjectLabel = "Chemistry",
                    range = TimeRange(LocalTime.of(10, 0), LocalTime.of(10, 50)),
                ),
            )

        val touchingCandidate = TimeRange(LocalTime.of(9, 50), LocalTime.of(10, 0))
        assertNull(findOverlap(touchingCandidate, slots))

        val editedSelf = TimeRange(LocalTime.of(9, 10), LocalTime.of(9, 55))
        assertEquals("slot-1", findOverlap(editedSelf, slots)?.id)
        assertNull(findOverlap(editedSelf, slots, ignoreId = "slot-1"))

        val editedIntoSecond = TimeRange(LocalTime.of(9, 10), LocalTime.of(10, 15))
        assertEquals("slot-2", findOverlap(editedIntoSecond, slots, ignoreId = "slot-1")?.id)
    }
}
