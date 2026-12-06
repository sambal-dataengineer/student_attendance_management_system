package com.sambal.attendancetracker.domain.schedule

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class TimeInputParserTest {
    @Test
    fun parse_emptyAndWhitespaceOnly_returnsEmpty() {
        assertEquals(TimeInputResult.Empty, TimeInputParser.parse(""))
        assertEquals(TimeInputResult.Empty, TimeInputParser.parse("   \t\n "))
    }

    @Test
    fun parse_inferredSchoolDayWindow_infersMorningAndAfternoon() {
        assertEquals(TimeInputResult.Parsed(LocalTime.of(7, 0), wasInferred = true), TimeInputParser.parse("7"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(9, 0), wasInferred = true), TimeInputParser.parse("9"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(11, 30), wasInferred = true), TimeInputParser.parse("11:30"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(12, 0), wasInferred = true), TimeInputParser.parse("12"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(12, 30), wasInferred = true), TimeInputParser.parse("12:30"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(13, 0), wasInferred = true), TimeInputParser.parse("1"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(18, 0), wasInferred = true), TimeInputParser.parse("6"))
    }

    @Test
    fun parse_compactAndDotSeparatedFormats_parseCorrectly() {
        assertEquals(TimeInputResult.Parsed(LocalTime.of(9, 30), wasInferred = true), TimeInputParser.parse("930"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(9, 30), wasInferred = true), TimeInputParser.parse("0930"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(9, 30), wasInferred = true), TimeInputParser.parse("9.30"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(14, 30), wasInferred = false), TimeInputParser.parse("1430"))
    }

    @Test
    fun parse_explicitSuffixesAnd24HourValues_areNotInferred() {
        assertEquals(TimeInputResult.Parsed(LocalTime.of(0, 0), wasInferred = false), TimeInputParser.parse("12 am"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(12, 0), wasInferred = false), TimeInputParser.parse("12 pm"))
        assertEquals(
            TimeInputResult.Parsed(LocalTime.of(21, 30), wasInferred = false),
            TimeInputParser.parse("  9:30 PM "),
        )
        assertEquals(TimeInputResult.Parsed(LocalTime.of(21, 30), wasInferred = false), TimeInputParser.parse("9.30pm"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(19, 0), wasInferred = false), TimeInputParser.parse("7p"))
        assertEquals(
            TimeInputResult.Parsed(LocalTime.of(8, 15), wasInferred = false),
            TimeInputParser.parse("8:15 a.m."),
        )
        assertEquals(TimeInputResult.Parsed(LocalTime.of(0, 15), wasInferred = false), TimeInputParser.parse("0:15"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(0, 0), wasInferred = false), TimeInputParser.parse("00"))
        assertEquals(TimeInputResult.Parsed(LocalTime.of(13, 0), wasInferred = false), TimeInputParser.parse("13"))
    }

    @Test
    fun parse_invalidInputs_returnInvalid() {
        val invalidInputs =
            listOf(
                "abc",
                "9:75",
                "975",
                "25:00",
                "24:00",
                "13 pm",
                "0 am",
                "00 pm",
                "9.",
                "9:5",
                "12345",
                "9:30 px",
                "-9:00",
            )
        invalidInputs.forEach { raw ->
            assertEquals("Expected Invalid for '$raw'", TimeInputResult.Invalid, TimeInputParser.parse(raw))
        }
    }
}
