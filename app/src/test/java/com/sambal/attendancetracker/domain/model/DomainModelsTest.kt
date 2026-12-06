package com.sambal.attendancetracker.domain.model

import com.sambal.attendancetracker.domain.schedule.SlotRange
import com.sambal.attendancetracker.domain.schedule.TimeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class DomainModelsTest {
    @Test
    fun appSettings_defaultsAndBounds_areValid() {
        val defaults = AppSettings()
        assertEquals(50, defaults.periodMinutes)
        assertEquals(75, defaults.targetPercent)
        assertEquals(SetupState.IN_PROGRESS, defaults.setupState)
        assertEquals(0, defaults.setupNextWeekday)
        assertEquals(Instant.EPOCH, defaults.updatedAt)

        val custom =
            AppSettings(
                periodMinutes = 20,
                targetPercent = 1,
                setupState = SetupState.ACTIVE,
                setupNextWeekday = 6,
            )
        assertEquals(20, custom.periodMinutes)
        assertEquals(1, custom.targetPercent)
        assertEquals(SetupState.ACTIVE, custom.setupState)
        assertEquals(6, custom.setupNextWeekday)

        val maxBounds = AppSettings(periodMinutes = 180, targetPercent = 99, setupNextWeekday = 6)
        assertEquals(180, maxBounds.periodMinutes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun appSettings_periodTooLow_throws() {
        AppSettings(periodMinutes = 19)
    }

    @Test(expected = IllegalArgumentException::class)
    fun appSettings_periodTooHigh_throws() {
        AppSettings(periodMinutes = 181)
    }

    @Test(expected = IllegalArgumentException::class)
    fun appSettings_targetTooLow_throws() {
        AppSettings(targetPercent = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun appSettings_targetTooHigh_throws() {
        AppSettings(targetPercent = 100)
    }

    @Test(expected = IllegalArgumentException::class)
    fun appSettings_weekdayNegative_throws() {
        AppSettings(setupNextWeekday = -1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun appSettings_weekdayTooHigh_throws() {
        AppSettings(setupNextWeekday = 7)
    }

    @Test
    fun openingBalanceAndSubjectModels_exposeProperties() {
        val balance = OpeningBalance(subjectId = "s1", attendedPeriods = 0, totalPeriods = 5)
        assertEquals("s1", balance.subjectId)
        assertEquals(0, balance.attendedPeriods)
        assertEquals(5, balance.totalPeriods)

        val subject =
            Subject(
                id = "s1",
                semesterId = "sem1",
                name = "Maths",
                nameKey = "maths",
                archivedAt = null,
                updatedAt = Instant.EPOCH,
            )
        assertEquals("s1", subject.id)
        assertEquals("sem1", subject.semesterId)
        assertEquals("Maths", subject.name)
        assertEquals("maths", subject.nameKey)
        assertNull(subject.archivedAt)
        assertEquals(Instant.EPOCH, subject.updatedAt)
        assertEquals(1, subject.version)

        val paired = SubjectWithBalance(subject = subject, openingBalance = balance)
        assertEquals(subject, paired.subject)
        assertEquals(balance, paired.openingBalance)
    }

    @Test(expected = IllegalArgumentException::class)
    fun openingBalance_negativeAttended_throws() {
        OpeningBalance(subjectId = "s1", attendedPeriods = -1, totalPeriods = 5)
    }

    @Test(expected = IllegalArgumentException::class)
    fun openingBalance_attendedExceedsTotal_throws() {
        OpeningBalance(subjectId = "s1", attendedPeriods = 6, totalPeriods = 5)
    }

    @Test
    fun semesterModel_exposesProperties() {
        val semester =
            Semester(
                id = "sem1",
                name = "Semester 1",
                startedOn = LocalDate.of(2026, 8, 1),
                endedOn = LocalDate.of(2026, 12, 20),
                isCurrent = true,
                updatedAt = Instant.EPOCH,
                version = 2,
                archivedAt = null,
            )
        assertEquals("sem1", semester.id)
        assertEquals("Semester 1", semester.name)
        assertEquals(LocalDate.of(2026, 8, 1), semester.startedOn)
        assertEquals(LocalDate.of(2026, 12, 20), semester.endedOn)
        assertTrue(semester.isCurrent)
        assertEquals(Instant.EPOCH, semester.updatedAt)
        assertEquals(2, semester.version)
        assertNull(semester.archivedAt)
    }

    @Test
    fun eventHolidayAndNotificationModels_exposeProperties() {
        val event =
            AttendanceEvent(
                id = "e1",
                checkInId = "c1",
                eventType = EventType.CHANGED,
                oldAnswer = Answer.ABSENT,
                newAnswer = Answer.ATTENDED,
                oldAttended = 0,
                newAttended = 1,
                source = EventSource.USER,
                createdAt = Instant.EPOCH,
            )
        assertEquals("e1", event.id)
        assertEquals("c1", event.checkInId)
        assertEquals(EventType.CHANGED, event.eventType)
        assertEquals(Answer.ABSENT, event.oldAnswer)
        assertEquals(Answer.ATTENDED, event.newAnswer)
        assertEquals(0, event.oldAttended)
        assertEquals(1, event.newAttended)
        assertEquals(EventSource.USER, event.source)
        assertEquals(Instant.EPOCH, event.createdAt)
        assertEquals(2, EventSource.entries.size)
        assertEquals(5, EventType.entries.size)

        val holiday =
            Holiday(
                id = "h1",
                holidayDate = LocalDate.of(2026, 10, 2),
                createdAt = Instant.EPOCH,
            )
        assertEquals("h1", holiday.id)
        assertEquals(LocalDate.of(2026, 10, 2), holiday.holidayDate)
        assertEquals(Instant.EPOCH, holiday.createdAt)

        val log =
            NotificationLogEntry(
                id = "n1",
                checkInId = "c1",
                scheduledFor = Instant.EPOCH,
                deliveredAt = Instant.ofEpochSecond(10),
            )
        assertEquals("n1", log.id)
        assertEquals("c1", log.checkInId)
        assertEquals(Instant.EPOCH, log.scheduledFor)
        assertEquals(Instant.ofEpochSecond(10), log.deliveredAt)
    }

    @Test
    fun classSlot_validWeightsAndWeekdays_succeed() {
        val range = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50))
        val slot1 =
            ClassSlot(
                id = "slot-1",
                subjectId = "sub-1",
                weekday = 0,
                timeRange = range,
                weight = 1,
                updatedAt = Instant.EPOCH,
            )
        val slot2 =
            ClassSlot(
                id = "slot-2",
                subjectId = "sub-1",
                weekday = 6,
                timeRange = range,
                weight = 2,
                updatedAt = Instant.EPOCH,
            )
        assertEquals("slot-1", slot1.id)
        assertEquals("sub-1", slot1.subjectId)
        assertEquals(0, slot1.weekday)
        assertEquals(range, slot1.timeRange)
        assertEquals(1, slot1.weight)
        assertNull(slot1.archivedAt)
        assertEquals(Instant.EPOCH, slot1.updatedAt)
        assertEquals(1, slot1.version)
        assertEquals(2, slot2.weight)
    }

    @Test(expected = IllegalArgumentException::class)
    fun classSlot_weekdayNegative_throws() {
        ClassSlot(
            id = "slot-1",
            subjectId = "sub-1",
            weekday = -1,
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 1,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun classSlot_weekdayTooHigh_throws() {
        ClassSlot(
            id = "slot-1",
            subjectId = "sub-1",
            weekday = 7,
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 1,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun classSlot_invalidWeight_throws() {
        ClassSlot(
            id = "slot-1",
            subjectId = "sub-1",
            weekday = 0,
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 3,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test
    fun checkIn_validWeightsAndAttendedBounds_succeed() {
        val range = TimeRange(LocalTime.of(9, 0), LocalTime.of(10, 40))
        val date = LocalDate.of(2026, 12, 7)
        val c1 =
            CheckIn(
                id = "c1",
                subjectId = "s1",
                slotId = "slot1",
                localDate = date,
                timeRange = range,
                weight = 1,
                dueAt = Instant.EPOCH,
                status = CheckInStatus.SCHEDULED,
                answer = Answer.ATTENDED,
                attendedPeriods = 1,
                isLate = false,
                answeredAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
            )
        val c2 =
            CheckIn(
                id = "c2",
                subjectId = "s1",
                slotId = "slot2",
                localDate = date,
                timeRange = range,
                weight = 2,
                dueAt = Instant.EPOCH,
                status = CheckInStatus.NOTIFIED,
                attendedPeriods = 2,
                updatedAt = Instant.EPOCH,
            )
        assertEquals("c1", c1.id)
        assertEquals("s1", c1.subjectId)
        assertEquals("slot1", c1.slotId)
        assertEquals(date, c1.localDate)
        assertEquals(range, c1.timeRange)
        assertEquals(1, c1.weight)
        assertEquals(Instant.EPOCH, c1.dueAt)
        assertEquals(CheckInStatus.SCHEDULED, c1.status)
        assertEquals(Answer.ATTENDED, c1.answer)
        assertEquals(1, c1.attendedPeriods)
        assertFalse(c1.isLate)
        assertEquals(Instant.EPOCH, c1.answeredAt)
        assertEquals(Instant.EPOCH, c1.updatedAt)
        assertEquals(1, c1.version)
        assertEquals(2, c2.attendedPeriods)
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkIn_invalidWeight_throws() {
        CheckIn(
            id = "c1",
            subjectId = "s1",
            slotId = null,
            localDate = LocalDate.of(2026, 12, 7),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 0,
            dueAt = Instant.EPOCH,
            status = CheckInStatus.SCHEDULED,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkIn_attendedExceedsWeight_throws() {
        CheckIn(
            id = "c1",
            subjectId = "s1",
            slotId = null,
            localDate = LocalDate.of(2026, 12, 7),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 1,
            dueAt = Instant.EPOCH,
            status = CheckInStatus.SCHEDULED,
            attendedPeriods = 2,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkIn_negativeAttended_throws() {
        CheckIn(
            id = "c1",
            subjectId = "s1",
            slotId = null,
            localDate = LocalDate.of(2026, 12, 7),
            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
            weight = 1,
            dueAt = Instant.EPOCH,
            status = CheckInStatus.SCHEDULED,
            attendedPeriods = -1,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test
    fun domainExceptions_exposeDescriptiveMessages() {
        val dup = DuplicateSubjectException("Maths")
        val subLimit = SubjectLimitExceededException(30)
        val overlap =
            SlotOverlapException(
                SlotRange(
                    id = "s1",
                    subjectLabel = "Chemistry",
                    range = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                ),
            )
        val slotLimit = SlotLimitExceededException("Too many slots")

        assertEquals("Maths", dup.cleanedName)
        assertTrue(dup.message!!.contains("Maths"))
        assertEquals(30, subLimit.maxSubjects)
        assertEquals("s1", overlap.conflictingSlot.id)
        assertTrue(overlap.message!!.contains("Chemistry"))
        assertEquals("Too many slots", slotLimit.message)
    }
}
