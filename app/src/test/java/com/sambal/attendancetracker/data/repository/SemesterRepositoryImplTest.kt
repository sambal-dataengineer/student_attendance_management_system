package com.sambal.attendancetracker.data.repository

import androidx.room.withTransaction
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.dao.SemesterDao
import com.sambal.attendancetracker.data.local.dao.SlotDao
import com.sambal.attendancetracker.data.local.dao.SubjectDao
import com.sambal.attendancetracker.data.local.entity.SemesterEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SemesterRepositoryImplTest {
    private lateinit var database: AttendanceDatabase
    private lateinit var semesterDao: SemesterDao
    private lateinit var subjectDao: SubjectDao
    private lateinit var slotDao: SlotDao

    @Before
    fun setUp() {
        database = mockk()
        semesterDao = mockk(relaxed = true)
        subjectDao = mockk(relaxed = true)
        slotDao = mockk(relaxed = true)
        mockkStatic("androidx.room.RoomDatabaseKt")
        coEvery { database.withTransaction(any<suspend () -> Any?>()) } coAnswers {
            val block = secondArg<suspend () -> Any?>()
            block()
        }
    }

    @After
    fun tearDown() {
        unmockkStatic("androidx.room.RoomDatabaseKt")
    }

    @Test
    fun getOrCreateCurrentSemester_usesInjectedClockInAsiaKolkata_evenAcrossUtcMidnight() =
        runTest {
            // 2026-12-06T20:00:00Z is 2026-12-07T01:30:00+05:30 in Asia/Kolkata, while UTC is Dec 6.
            val instant = Instant.parse("2026-12-06T20:00:00Z")
            val fixedClock = Clock.fixed(instant, ZoneOffset.UTC)
            coEvery { semesterDao.getCurrent() } returns null

            val repository =
                SemesterRepositoryImpl(
                    database = database,
                    semesterDao = semesterDao,
                    subjectDao = subjectDao,
                    slotDao = slotDao,
                    clock = fixedClock,
                )

            val created = repository.getOrCreateCurrentSemester()

            val insertedSlot = slot<SemesterEntity>()
            coVerify(exactly = 1) { semesterDao.insert(capture(insertedSlot)) }
            assertEquals("Semester 1", created.name)
            assertEquals(LocalDate.of(2026, 12, 7), created.startedOn)
            assertEquals("2026-12-07", insertedSlot.captured.startedOn)
            assertEquals(instant, created.updatedAt)
        }

    @Test
    fun startNewSemester_twoArg_usesInjectedClockForCreatedAt() =
        runTest {
            val instant = Instant.parse("2026-12-07T06:00:00Z")
            val fixedClock = Clock.fixed(instant, ZoneOffset.UTC)
            coEvery { semesterDao.getCurrent() } returns null

            val repository =
                SemesterRepositoryImpl(
                    database = database,
                    semesterDao = semesterDao,
                    subjectDao = subjectDao,
                    slotDao = slotDao,
                    clock = fixedClock,
                )

            val created =
                repository.startNewSemester(
                    name = "Spring 2027",
                    startedOn = LocalDate.of(2026, 12, 7),
                )

            assertEquals(LocalDate.of(2026, 12, 7), created.startedOn)
            assertEquals(instant, created.updatedAt)
        }
}
