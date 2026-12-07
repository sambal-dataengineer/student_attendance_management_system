package com.sambal.attendancetracker.domain.attendance

import com.sambal.attendancetracker.domain.model.AttendanceCount

sealed interface OpeningFromPortalResult {
    data class Valid(
        val opening: AttendanceCount,
    ) : OpeningFromPortalResult

    data object PortalAttendedExceedsTotal : OpeningFromPortalResult

    data object PortalTotalBelowTracked : OpeningFromPortalResult

    data object PortalAttendedBelowTracked : OpeningFromPortalResult

    data object OpeningAttendedExceedsTotal : OpeningFromPortalResult
}

/**
 * Computes the opening balance needed so `(opening + tracked) == portal`, validating every
 * invariant without throwing so invalid user input maps directly to inline form errors.
 */
fun openingFromPortal(
    portal: AttendanceCount,
    tracked: AttendanceCount,
): OpeningFromPortalResult =
    openingFromPortal(
        portalAttended = portal.attended,
        portalTotal = portal.total,
        tracked = tracked,
    )

/**
 * Overload accepting raw integer inputs so callers can validate `portalAttended > portalTotal`
 * or negative numbers before [AttendanceCount] construction would throw.
 */
fun openingFromPortal(
    portalAttended: Int,
    portalTotal: Int,
    tracked: AttendanceCount,
): OpeningFromPortalResult =
    when {
        portalAttended > portalTotal -> OpeningFromPortalResult.PortalAttendedExceedsTotal
        portalTotal < tracked.total -> OpeningFromPortalResult.PortalTotalBelowTracked
        portalAttended < tracked.attended -> OpeningFromPortalResult.PortalAttendedBelowTracked
        else -> {
            val openingAttended = portalAttended - tracked.attended
            val openingTotal = portalTotal - tracked.total
            if (openingAttended > openingTotal) {
                OpeningFromPortalResult.OpeningAttendedExceedsTotal
            } else {
                OpeningFromPortalResult.Valid(
                    opening = AttendanceCount(attended = openingAttended, total = openingTotal),
                )
            }
        }
    }
