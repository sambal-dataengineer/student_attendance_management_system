package com.sambal.attendancetracker.domain.schedule

/**
 * Pure domain port to cancel scheduled background catch-up work (for example on local data wipe).
 */
fun interface BackgroundWorkCanceller {
    fun cancelAll()
}
