package com.sambal.attendancetracker.domain.schedule

import java.time.LocalTime
import java.util.Locale

private const val HOURS_IN_HALF_DAY = 12
private const val EN_DASH = "\u2013"

object TimeFormatter {
    fun formatTime12Hour(time: LocalTime): String {
        val hourMod = time.hour % HOURS_IN_HALF_DAY
        val displayHour = if (hourMod == 0) HOURS_IN_HALF_DAY else hourMod
        val amPm = if (time.hour < HOURS_IN_HALF_DAY) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", displayHour, time.minute, amPm)
    }

    fun formatRange12Hour(range: TimeRange): String =
        "${formatTime12Hour(range.start)} $EN_DASH ${formatTime12Hour(range.end)}"
}
