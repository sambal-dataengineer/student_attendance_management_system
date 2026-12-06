package com.sambal.attendancetracker.presentation.components

import androidx.annotation.StringRes
import com.sambal.attendancetracker.R

private const val MON = 0
private const val TUE = 1
private const val WED = 2
private const val THU = 3
private const val FRI = 4
private const val SAT = 5
private const val SUN = 6

@StringRes
fun weekdayFullNameRes(weekday: Int): Int =
    when (weekday) {
        MON -> R.string.weekday_mon
        TUE -> R.string.weekday_tue
        WED -> R.string.weekday_wed
        THU -> R.string.weekday_thu
        FRI -> R.string.weekday_fri
        SAT -> R.string.weekday_sat
        SUN -> R.string.weekday_sun
        else -> R.string.weekday_mon
    }

@StringRes
fun weekdayShortNameRes(weekday: Int): Int =
    when (weekday) {
        MON -> R.string.weekday_short_mon
        TUE -> R.string.weekday_short_tue
        WED -> R.string.weekday_short_wed
        THU -> R.string.weekday_short_thu
        FRI -> R.string.weekday_short_fri
        SAT -> R.string.weekday_short_sat
        SUN -> R.string.weekday_short_sun
        else -> R.string.weekday_short_mon
    }
