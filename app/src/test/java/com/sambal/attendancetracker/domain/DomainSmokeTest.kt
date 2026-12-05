package com.sambal.attendancetracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DomainSmokeTest {
    @Test
    fun formatFoundationGreeting_returnsExpectedMessage() {
        assertEquals("Hello Android!", formatFoundationGreeting("Android"))
    }
}
