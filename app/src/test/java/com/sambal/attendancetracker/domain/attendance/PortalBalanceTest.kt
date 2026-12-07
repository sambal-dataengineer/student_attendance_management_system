package com.sambal.attendancetracker.domain.attendance

import com.sambal.attendancetracker.domain.model.AttendanceCount
import org.junit.Assert.assertEquals
import org.junit.Test

class PortalBalanceTest {
    @Test
    fun openingFromPortal_validWithTracked_returnsExactDifference() {
        val result =
            openingFromPortal(
                portal = AttendanceCount(attended = 30, total = 36),
                tracked = AttendanceCount(attended = 8, total = 10),
            )

        assertEquals(
            OpeningFromPortalResult.Valid(AttendanceCount(attended = 22, total = 26)),
            result,
        )
    }

    @Test
    fun openingFromPortal_portalEqualsTracked_returnsZeroOpening() {
        val result =
            openingFromPortal(
                portal = AttendanceCount(attended = 8, total = 10),
                tracked = AttendanceCount(attended = 8, total = 10),
            )

        assertEquals(
            OpeningFromPortalResult.Valid(AttendanceCount.ZERO),
            result,
        )
    }

    @Test
    fun openingFromPortal_zeroTracked_returnsPortalAsOpening() {
        val result =
            openingFromPortal(
                portal = AttendanceCount(attended = 10, total = 12),
                tracked = AttendanceCount.ZERO,
            )

        assertEquals(
            OpeningFromPortalResult.Valid(AttendanceCount(attended = 10, total = 12)),
            result,
        )
    }

    @Test
    fun openingFromPortal_zeroPortalAndZeroTracked_returnsZeroOpening() {
        val result =
            openingFromPortal(
                portal = AttendanceCount.ZERO,
                tracked = AttendanceCount.ZERO,
            )

        assertEquals(
            OpeningFromPortalResult.Valid(AttendanceCount.ZERO),
            result,
        )
    }

    @Test
    fun openingFromPortal_portalAttendedAbovePortalTotal_returnsPortalAttendedExceedsTotal() {
        val result =
            openingFromPortal(
                portalAttended = 35,
                portalTotal = 30,
                tracked = AttendanceCount(attended = 8, total = 10),
            )

        assertEquals(OpeningFromPortalResult.PortalAttendedExceedsTotal, result)
    }

    @Test
    fun openingFromPortal_portalTotalBelowTracked_returnsPortalTotalBelowTracked() {
        val result =
            openingFromPortal(
                portalAttended = 5,
                portalTotal = 8,
                tracked = AttendanceCount(attended = 8, total = 10),
            )

        assertEquals(OpeningFromPortalResult.PortalTotalBelowTracked, result)
    }

    @Test
    fun openingFromPortal_portalAttendedBelowTracked_returnsPortalAttendedBelowTracked() {
        val result =
            openingFromPortal(
                portalAttended = 5,
                portalTotal = 12,
                tracked = AttendanceCount(attended = 8, total = 10),
            )

        assertEquals(OpeningFromPortalResult.PortalAttendedBelowTracked, result)
    }

    @Test
    fun openingFromPortal_openingAttendedExceedsOpeningTotal_returnsOpeningAttendedExceedsTotal() {
        // Tracked has 8 absences (2/10), so portal 9/10 implies opening 7/0 which is impossible.
        val result =
            openingFromPortal(
                portal = AttendanceCount(attended = 9, total = 10),
                tracked = AttendanceCount(attended = 2, total = 10),
            )

        assertEquals(OpeningFromPortalResult.OpeningAttendedExceedsTotal, result)
    }

    @Test
    fun openingFromPortal_largeCounts_computesExactOpeningWithoutOverflow() {
        val result =
            openingFromPortal(
                portal = AttendanceCount(attended = 950_000, total = 1_000_000),
                tracked = AttendanceCount(attended = 50_000, total = 100_000),
            )

        assertEquals(
            OpeningFromPortalResult.Valid(AttendanceCount(attended = 900_000, total = 900_000)),
            result,
        )
    }

    @Test
    fun openingFromPortal_negativeInputs_doNotThrow() {
        val negativeAttended =
            openingFromPortal(
                portalAttended = -1,
                portalTotal = 5,
                tracked = AttendanceCount.ZERO,
            )
        val negativeBoth =
            openingFromPortal(
                portalAttended = -2,
                portalTotal = -5,
                tracked = AttendanceCount.ZERO,
            )

        assertEquals(OpeningFromPortalResult.PortalAttendedBelowTracked, negativeAttended)
        assertEquals(OpeningFromPortalResult.PortalAttendedExceedsTotal, negativeBoth)
    }
}
