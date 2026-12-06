package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.model.CheckIn

/**
 * Abstraction over Android NotificationManager for JVM-testable notification coordination.
 */
interface CheckInNotifier {
    fun currentCopyTemplates(): NotificationCopyTemplates = NotificationCopyTemplates()

    /**
     * Posts the prompt notification for [checkIn]. Returns true if posted, false if notifications
     * are disabled/denied so no delivery log entry is recorded.
     */
    fun postCheckInPrompt(
        checkIn: CheckIn,
        subjectName: String,
        isLate: Boolean,
    ): Boolean

    fun postQuietConfirmation(
        checkInId: String,
        confirmationText: String,
        includeUndoAction: Boolean,
    )

    fun restoreAwaitingPrompt(
        checkIn: CheckIn,
        subjectName: String,
        isLate: Boolean,
    )

    fun cancelForCheckIn(checkInId: String)
}
