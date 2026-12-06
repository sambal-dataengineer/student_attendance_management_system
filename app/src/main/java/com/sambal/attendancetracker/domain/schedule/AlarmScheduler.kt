package com.sambal.attendancetracker.domain.schedule

/**
 * Pure domain port for recomputing and scheduling the single alarm for the next class end.
 */
fun interface AlarmScheduler {
    suspend fun rescheduleNextAlarm()
}
