package com.sambal.attendancetracker.domain.schedule

/**
 * Pure domain port to dismiss a posted class check-in notification once answered in-app.
 */
fun interface CheckInNotificationCanceller {
    fun cancelForCheckIn(checkInId: String)
}
