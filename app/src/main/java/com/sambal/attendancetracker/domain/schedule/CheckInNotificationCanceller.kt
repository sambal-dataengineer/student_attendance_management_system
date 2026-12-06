package com.sambal.attendancetracker.domain.schedule

/**
 * Pure domain port to dismiss posted class check-in notifications.
 */
fun interface CheckInNotificationCanceller {
    fun cancelForCheckIn(checkInId: String)

    fun cancelAll() {}
}
