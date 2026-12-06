package com.sambal.attendancetracker.domain.text

import org.junit.Assert.assertEquals
import org.junit.Test

class TextHygieneTest {
    @Test
    fun emptyAndControlOnlyInputs_returnEmpty() {
        val emptyInputs = listOf("", "   ", "\t\n\r", "\u0000\u0007\u001B\u007F", "  \u0000  ")
        for (input in emptyInputs) {
            assertEquals("Expected Empty for '$input'", CleanNameResult.Empty, TextHygiene.cleanName(input))
        }
    }

    @Test
    fun lengthBoundary_allows40CharactersAndRejects41() {
        val exact40 = "a".repeat(40)
        assertEquals(
            CleanNameResult.Valid(clean = exact40, nameKey = exact40),
            TextHygiene.cleanName("  $exact40  "),
        )

        val over40 = "a".repeat(41)
        assertEquals(CleanNameResult.TooLong, TextHygiene.cleanName(over40))
    }

    @Test
    fun nfkcControlStrippingAndWhitespaceCollapsing_produceCanonicalNameAndKey() {
        assertEquals(
            CleanNameResult.Valid(clean = "Maths 101", nameKey = "maths 101"),
            TextHygiene.cleanName("  \u0000Ｍａｔｈｓ\u3000\u3000１０１\u0007  "),
        )
        assertEquals(
            CleanNameResult.Valid(clean = "finance II", nameKey = "finance ii"),
            TextHygiene.cleanName("ﬁnance   Ⅱ"),
        )
        assertEquals(
            CleanNameResult.Valid(clean = "Operating Systems", nameKey = "operating systems"),
            TextHygiene.cleanName("  Operating   Systems "),
        )
    }

    @Test
    fun tabsNewlinesAndCarriageReturns_collapseToSingleSpace() {
        assertEquals(
            CleanNameResult.Valid(clean = "Data Structures", nameKey = "data structures"),
            TextHygiene.cleanName("Data\nStructures"),
        )
        assertEquals(
            CleanNameResult.Valid(clean = "A B", nameKey = "a b"),
            TextHygiene.cleanName("A\tB"),
        )
        assertEquals(
            CleanNameResult.Valid(clean = "Linear Algebra", nameKey = "linear algebra"),
            TextHygiene.cleanName("Linear\r\n\tAlgebra"),
        )
        assertEquals(
            CleanNameResult.Valid(clean = "Data Structures", nameKey = "data structures"),
            TextHygiene.cleanName("\u0000Data\n\u0007Structures\u001B"),
        )
    }
}
