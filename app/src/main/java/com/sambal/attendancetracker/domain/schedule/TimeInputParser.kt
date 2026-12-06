package com.sambal.attendancetracker.domain.schedule

import java.time.LocalTime
import java.util.Locale

private const val HOURS_IN_HALF_DAY = 12
private const val MAX_HOUR_24 = 23
private const val MAX_MINUTE = 59
private const val DIGITS_ONE_OR_TWO_MAX_LEN = 2
private const val DIGITS_THREE_LEN = 3
private const val DIGITS_FOUR_LEN = 4

/**
 * Parses flexible user-typed class times into a [LocalTime].
 *
 * When a user omits AM/PM and types an hour in `1..12` (such as `"9:30"` or `"2"`),
 * this parser infers the half of the day using the college-timetable window
 * ([SCHOOL_DAY_AM_HOURS] = `7..11` -> AM, `12` -> PM noon, `1..6` -> PM) so routine
 * entries require fewer keystrokes. The user can always override that guess by typing an
 * explicit `am`/`pm`/`a`/`p` suffix or 24-hour input (`0` or `13..23`), and
 * [TimeInputResult.Parsed.wasInferred] tells the UI when to display the AM/PM guess note.
 */
object TimeInputParser {
    // College classes normally run from morning (7-11 AM) through afternoon/evening (12-6 PM).
    private val SCHOOL_DAY_AM_HOURS = 7..11
    private val SEPARATED_TIME_REGEX = Regex("""^(\d{1,2})[:.](\d{2})$""")
    private val COMPACT_TIME_REGEX = Regex("""^\d{1,4}$""")
    private val CORE_AND_SUFFIX_REGEX = Regex("""^([0-9:.]+)\s*(.*)$""")
    private val AM_SUFFIXES = setOf("a", "a.", "am", "a.m", "a.m.")
    private val PM_SUFFIXES = setOf("p", "p.", "pm", "p.m", "p.m.")

    fun parse(raw: String): TimeInputResult {
        val trimmed = raw.trim().lowercase(Locale.US)
        if (trimmed.isEmpty()) return TimeInputResult.Empty

        val match = CORE_AND_SUFFIX_REGEX.matchEntire(trimmed)
        val parsedParts =
            match?.let {
                val period = parsePeriod(it.groupValues[2])
                val hourMinute = parseHourAndMinute(it.groupValues[1])
                if (period != null && hourMinute != null) period to hourMinute else null
            }

        return if (parsedParts == null || parsedParts.second.second !in 0..MAX_MINUTE) {
            TimeInputResult.Invalid
        } else {
            val (period, hourMinute) = parsedParts
            resolveTime(hourMinute.first, hourMinute.second, period)
        }
    }

    private fun parsePeriod(rawSuffix: String): ParsedPeriod? =
        when {
            rawSuffix.isEmpty() -> ParsedPeriod.NONE
            rawSuffix in AM_SUFFIXES -> ParsedPeriod.AM
            rawSuffix in PM_SUFFIXES -> ParsedPeriod.PM
            else -> null
        }

    private fun parseHourAndMinute(timePart: String): Pair<Int, Int>? {
        val separated = SEPARATED_TIME_REGEX.matchEntire(timePart)
        return when {
            separated != null -> {
                val hour = separated.groupValues[1].toIntOrNull()
                val minute = separated.groupValues[2].toIntOrNull()
                if (hour != null && minute != null) hour to minute else null
            }
            COMPACT_TIME_REGEX.matches(timePart) ->
                when (timePart.length) {
                    in 1..DIGITS_ONE_OR_TWO_MAX_LEN -> timePart.toInt() to 0
                    DIGITS_THREE_LEN -> timePart.substring(0, 1).toInt() to timePart.substring(1).toInt()
                    DIGITS_FOUR_LEN -> timePart.substring(0, 2).toInt() to timePart.substring(2).toInt()
                    else -> null
                }
            else -> null
        }
    }

    private fun resolveTime(
        rawHour: Int,
        minute: Int,
        period: ParsedPeriod,
    ): TimeInputResult =
        if (period != ParsedPeriod.NONE) {
            resolveExplicitHour(rawHour, minute, period)
        } else {
            when {
                rawHour == 0 || rawHour in (HOURS_IN_HALF_DAY + 1)..MAX_HOUR_24 ->
                    TimeInputResult.Parsed(LocalTime.of(rawHour, minute), wasInferred = false)
                rawHour in 1..HOURS_IN_HALF_DAY -> {
                    val resolvedHour =
                        when (rawHour) {
                            in SCHOOL_DAY_AM_HOURS -> rawHour
                            HOURS_IN_HALF_DAY -> HOURS_IN_HALF_DAY
                            else -> rawHour + HOURS_IN_HALF_DAY
                        }
                    TimeInputResult.Parsed(LocalTime.of(resolvedHour, minute), wasInferred = true)
                }
                else -> TimeInputResult.Invalid
            }
        }

    private fun resolveExplicitHour(
        rawHour: Int,
        minute: Int,
        period: ParsedPeriod,
    ): TimeInputResult =
        if (rawHour !in 1..HOURS_IN_HALF_DAY) {
            TimeInputResult.Invalid
        } else {
            val resolvedHour =
                if (period == ParsedPeriod.AM) {
                    if (rawHour == HOURS_IN_HALF_DAY) 0 else rawHour
                } else {
                    if (rawHour == HOURS_IN_HALF_DAY) HOURS_IN_HALF_DAY else rawHour + HOURS_IN_HALF_DAY
                }
            TimeInputResult.Parsed(LocalTime.of(resolvedHour, minute), wasInferred = false)
        }

    private enum class ParsedPeriod {
        NONE,
        AM,
        PM,
    }
}

sealed interface TimeInputResult {
    data class Parsed(
        val time: LocalTime,
        val wasInferred: Boolean,
    ) : TimeInputResult

    data object Empty : TimeInputResult

    data object Invalid : TimeInputResult
}
