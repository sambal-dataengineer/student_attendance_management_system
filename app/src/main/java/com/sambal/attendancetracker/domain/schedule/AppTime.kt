package com.sambal.attendancetracker.domain.schedule

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

object AppTime {
    val ZONE_ID: ZoneId = ZoneId.of("Asia/Kolkata")
    const val MONDAY = 0
    const val SUNDAY = 6
    const val DAYS_IN_WEEK = 7
}

fun LocalDate.appWeekday(): Int = dayOfWeek.value - 1

fun Clock.currentAppDate(): LocalDate = instant().atZone(AppTime.ZONE_ID).toLocalDate()

fun Clock.currentAppWeekday(): Int = currentAppDate().appWeekday()
