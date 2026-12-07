package com.sambal.attendancetracker.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sambal.attendancetracker.data.repository.AttendanceEventRepositoryImpl
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.NotificationLogRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.DuplicateSubjectException
import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.SlotLimitExceededException
import com.sambal.attendancetracker.domain.model.SlotOverlapException
import com.sambal.attendancetracker.domain.model.SubjectLimitExceededException
import com.sambal.attendancetracker.domain.schedule.TimeRange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AttendanceDatabaseTest {
    private lateinit var database: AttendanceDatabase
    private lateinit var settingsRepo: SettingsRepositoryImpl
    private lateinit var semesterRepo: SemesterRepositoryImpl
    private lateinit var subjectRepo: SubjectRepositoryImpl
    private lateinit var slotRepo: SlotRepositoryImpl
    private lateinit var checkInRepo: CheckInRepositoryImpl
    private lateinit var eventRepo: AttendanceEventRepositoryImpl
    private lateinit var holidayRepo: HolidayRepositoryImpl
    private lateinit var notificationLogRepo: NotificationLogRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AttendanceDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        settingsRepo = SettingsRepositoryImpl(database, database.settingsDao())
        semesterRepo = SemesterRepositoryImpl(database, database.semesterDao())
        subjectRepo =
            SubjectRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                subjectDao = database.subjectDao(),
                slotDao = database.slotDao(),
            )
        slotRepo = SlotRepositoryImpl(database, database.slotDao(), database.subjectDao())
        checkInRepo = CheckInRepositoryImpl(database, database.checkInDao(), database.attendanceEventDao())
        eventRepo = AttendanceEventRepositoryImpl(database.attendanceEventDao())
        holidayRepo = HolidayRepositoryImpl(database, database.holidayDao())
        notificationLogRepo = NotificationLogRepositoryImpl(database.notificationLogDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun settings_defaultsAndBounds_areEnforced() =
        runTest {
            val defaults = settingsRepo.getSettings()
            assertEquals(50, defaults.periodMinutes)
            assertEquals(75, defaults.targetPercent)
            assertEquals(SetupState.IN_PROGRESS, defaults.setupState)
            assertEquals(0, defaults.setupNextWeekday)

            val updated = settingsRepo.updatePreferences(periodMinutes = 20, targetPercent = 1)
            assertEquals(20, updated.periodMinutes)
            assertEquals(1, updated.targetPercent)

            val maxBounds = settingsRepo.updatePreferences(periodMinutes = 180, targetPercent = 99)
            assertEquals(180, maxBounds.periodMinutes)
            assertEquals(99, maxBounds.targetPercent)

            assertThrowsIllegalArgument { settingsRepo.updatePreferences(periodMinutes = 19, targetPercent = 75) }
            assertThrowsIllegalArgument { settingsRepo.updatePreferences(periodMinutes = 181, targetPercent = 75) }
            assertThrowsIllegalArgument { settingsRepo.updatePreferences(periodMinutes = 50, targetPercent = 0) }
            assertThrowsIllegalArgument { settingsRepo.updatePreferences(periodMinutes = 50, targetPercent = 100) }
            assertThrowsIllegalArgument { settingsRepo.updateSetupProgress(SetupState.ACTIVE, -1) }
            assertThrowsIllegalArgument { settingsRepo.updateSetupProgress(SetupState.ACTIVE, 7) }

            // Failed validations must not overwrite persisted values.
            val persisted = settingsRepo.getSettings()
            assertEquals(180, persisted.periodMinutes)
            assertEquals(99, persisted.targetPercent)
        }

    @Test
    fun semesters_autoCreatesSemesterOne_andKeepsSingleCurrent() =
        runTest {
            val first = semesterRepo.getOrCreateCurrentSemester()
            assertEquals("Semester 1", first.name)
            assertTrue(first.isCurrent)

            val again = semesterRepo.getOrCreateCurrentSemester()
            assertEquals(first.id, again.id)

            val second = semesterRepo.startNewSemester(name = "Semester 2", startedOn = LocalDate.of(2026, 8, 1))
            assertTrue(second.isCurrent)
            assertEquals(second.id, semesterRepo.observeCurrentSemester().first()?.id)

            val allActive = semesterRepo.observeActiveSemesters().first()
            assertEquals(1, allActive.count { it.isCurrent })
            val oldPersisted = allActive.first { it.id == first.id }
            assertFalse(oldPersisted.isCurrent)
            assertEquals(LocalDate.of(2026, 8, 1), oldPersisted.endedOn)
        }

    @Test
    fun subjects_uniquenessRespectsArchiving_andEnforcesThirtySubjectCap() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val created = subjectRepo.createSubject(semester.id, "  Data\nStructures  ", 4, 5)
            assertEquals("Data Structures", created.subject.name)
            assertEquals("data structures", created.subject.nameKey)
            assertEquals(4, created.openingBalance?.attendedPeriods)
            assertEquals(5, created.openingBalance?.totalPeriods)

            // Case, whitespace, and NFKC duplicates are rejected among active subjects.
            assertThrows<DuplicateSubjectException> {
                subjectRepo.createSubject(semester.id, "data   structures")
            }
            assertThrows<DuplicateSubjectException> {
                subjectRepo.createSubject(semester.id, "\uFF24ata Structures")
            }

            // Archiving frees the name for reuse.
            subjectRepo.archiveSubject(created.subject.id)
            val recreated = subjectRepo.createSubject(semester.id, "Data Structures")
            assertEquals("Data Structures", recreated.subject.name)

            // Active subject cap is 30 (recreated is #1; add 29 more).
            for (index in 2..30) {
                subjectRepo.createSubject(semester.id, "Subject $index")
            }
            assertEquals(30, subjectRepo.observeActiveSubjects(semester.id).first().size)

            val limitException =
                assertThrows<SubjectLimitExceededException> {
                    subjectRepo.createSubject(semester.id, "Subject 31")
                }
            assertEquals(30, limitException.maxSubjects)
        }

    @Test
    fun openingBalance_validatesBounds_andUpdatesExistingSubject() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "Maths").subject

            assertThrowsIllegalArgument {
                subjectRepo.createSubject(semester.id, "Physics", openingAttended = -1, openingTotal = 5)
            }
            assertThrowsIllegalArgument {
                subjectRepo.createSubject(semester.id, "Physics", openingAttended = 6, openingTotal = 5)
            }
            assertThrowsIllegalArgument {
                subjectRepo.upsertOpeningBalance(subject.id, attendedPeriods = 5, totalPeriods = 4)
            }

            val balance = subjectRepo.upsertOpeningBalance(subject.id, attendedPeriods = 18, totalPeriods = 22)
            assertEquals(18, balance.attendedPeriods)
            assertEquals(22, balance.totalPeriods)
        }

    @Test
    fun slots_overlapTouchingSelfEditAndCaps_areEnforced() =
        runTest {
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val maths = subjectRepo.createSubject(semester.id, "Maths").subject
            val chem = subjectRepo.createSubject(semester.id, "Chemistry").subject

            val first =
                slotRepo.createSlot(
                    subjectId = maths.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )

            // Overlapping slot is rejected.
            val overlap =
                assertThrows<SlotOverlapException> {
                    slotRepo.createSlot(
                        subjectId = chem.id,
                        weekday = 0,
                        timeRange = TimeRange(LocalTime.of(9, 30), LocalTime.of(10, 20)),
                        weight = 1,
                    )
                }
            assertEquals(first.id, overlap.conflictingSlot.id)

            // Touching slot (9:50-10:40) is allowed.
            val touching =
                slotRepo.createSlot(
                    subjectId = chem.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 50), LocalTime.of(10, 40)),
                    weight = 1,
                )
            assertEquals(LocalTime.of(9, 50), touching.timeRange.start)

            // Self-edit overlaps only with its old self, which is ignored.
            val edited =
                slotRepo.updateSlot(
                    slotId = first.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 10), LocalTime.of(9, 50)),
                    weight = 2,
                )
            assertEquals(2, edited.weight)

            // Invalid weekday and weight are rejected.
            assertThrowsIllegalArgument {
                slotRepo.createSlot(
                    subjectId = maths.id,
                    weekday = 7,
                    timeRange = TimeRange(LocalTime.of(11, 0), LocalTime.of(11, 50)),
                    weight = 1,
                )
            }
            assertThrowsIllegalArgument {
                slotRepo.createSlot(
                    subjectId = maths.id,
                    weekday = 1,
                    timeRange = TimeRange(LocalTime.of(11, 0), LocalTime.of(11, 50)),
                    weight = 3,
                )
            }

            // Weekday cap = 12 (2 already on weekday 0, add 10 more).
            for (slotIndex in 2 until 12) {
                val startMinute = 11 * 60 + slotIndex * 30
                slotRepo.createSlot(
                    subjectId = maths.id,
                    weekday = 0,
                    timeRange =
                        TimeRange(
                            LocalTime.of(startMinute / 60, startMinute % 60),
                            LocalTime.of((startMinute + 25) / 60, (startMinute + 25) % 60),
                        ),
                    weight = 1,
                )
            }
            assertThrows<SlotLimitExceededException> {
                slotRepo.createSlot(
                    subjectId = maths.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(20, 0), LocalTime.of(20, 30)),
                    weight = 1,
                )
            }

            // Total cap = 60 across the week (12 on weekday 0, fill weekdays 1..4 with 12 each = 60).
            for (weekday in 1..4) {
                for (slotIndex in 0 until 12) {
                    val startMinute = 8 * 60 + slotIndex * 30
                    slotRepo.createSlot(
                        subjectId = maths.id,
                        weekday = weekday,
                        timeRange =
                            TimeRange(
                                LocalTime.of(startMinute / 60, startMinute % 60),
                                LocalTime.of((startMinute + 25) / 60, (startMinute + 25) % 60),
                            ),
                        weight = 1,
                    )
                }
            }
            assertThrows<SlotLimitExceededException> {
                slotRepo.createSlot(
                    subjectId = maths.id,
                    weekday = 5,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            }
        }

    @Test
    fun holidaysAndNotificationLog_andClearAllData_workEndToEnd() =
        runTest {
            settingsRepo.getSettings()
            val semester = semesterRepo.getOrCreateCurrentSemester()
            val subject = subjectRepo.createSubject(semester.id, "OS", 2, 3).subject
            val slot =
                slotRepo.createSlot(
                    subjectId = subject.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            val date = LocalDate.of(2026, 12, 7)
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = slot.id,
                    localDate = date,
                    timeRange = slot.timeRange,
                    weight = 1,
                    dueAt = Instant.parse("2026-12-07T04:20:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.now(),
                )
            assertTrue(checkInRepo.insertIdempotently(checkIn))
            checkInRepo.answerCheckIn(
                checkInId = checkIn.id,
                answer = Answer.ATTENDED,
                answeredAt = Instant.parse("2026-12-07T04:25:00Z"),
            )

            val h1 = holidayRepo.addHoliday(date)
            val h2 = holidayRepo.addHoliday(date)
            assertEquals(h1.id, h2.id)
            assertTrue(holidayRepo.isHoliday(date))

            holidayRepo.removeHoliday(date)
            assertFalse(holidayRepo.isHoliday(date))
            val reAdded = holidayRepo.addHoliday(date)
            assertTrue(holidayRepo.isHoliday(reAdded.holidayDate))

            notificationLogRepo.insert(
                NotificationLogEntry(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkIn.id,
                    scheduledFor = Instant.parse("2026-12-07T04:20:00Z"),
                    deliveredAt = Instant.parse("2026-12-07T04:21:15Z"),
                ),
            )
            assertEquals(1, notificationLogRepo.getForCheckIn(checkIn.id).size)
            assertEquals(1, notificationLogRepo.observeRecent(10).first().size)

            settingsRepo.clearAllData()

            val activeSubjects = database.subjectDao().observeActiveWithBalance(semester.id).first()
            val activeSlots = database.slotDao().observeActive().first()
            assertNull(database.settingsDao().get())
            assertNull(database.semesterDao().getCurrent())
            assertTrue(activeSubjects.isEmpty())
            assertNull(database.subjectDao().getOpeningBalance(subject.id))
            assertTrue(activeSlots.isEmpty())
            assertNull(checkInRepo.getById(checkIn.id))
            assertTrue(eventRepo.observeAll().first().isEmpty())
            assertTrue(holidayRepo.observeAll().first().isEmpty())
            assertTrue(notificationLogRepo.observeRecent(10).first().isEmpty())
            assertNotNull(settingsRepo.getSettings())
        }

    @Test
    fun clearAllData_emptiesAllTables_andRestoresDefaultsOnNextUse() =
        runTest {
            settingsRepo.updatePreferences(periodMinutes = 60, targetPercent = 80)
            settingsRepo.updateSetupProgress(setupState = SetupState.ACTIVE, setupNextWeekday = 3)
            val semester = semesterRepo.startNewSemester(name = "Fall 2026", startedOn = LocalDate.of(2026, 8, 1))
            val subject = subjectRepo.createSubject(semester.id, "Compilers", 6, 8).subject
            val slot =
                slotRepo.createSlot(
                    subjectId = subject.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            val date = LocalDate.of(2026, 12, 8)
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = subject.id,
                    slotId = slot.id,
                    localDate = date,
                    timeRange = slot.timeRange,
                    weight = 1,
                    dueAt = Instant.parse("2026-12-08T04:20:00Z"),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = Instant.now(),
                )
            assertTrue(checkInRepo.insertIdempotently(checkIn))
            checkInRepo.answerCheckIn(
                checkInId = checkIn.id,
                answer = Answer.ATTENDED,
                answeredAt = Instant.parse("2026-12-08T04:25:00Z"),
            )
            holidayRepo.addHoliday(date)
            notificationLogRepo.insert(
                NotificationLogEntry(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkIn.id,
                    scheduledFor = Instant.parse("2026-12-08T04:20:00Z"),
                    deliveredAt = Instant.parse("2026-12-08T04:21:00Z"),
                ),
            )

            settingsRepo.clearAllData()

            val activeSemesters = database.semesterDao().observeActive().first()
            val activeSubjects = database.subjectDao().observeActiveWithBalance(semester.id).first()
            val activeSlots = database.slotDao().observeActive().first()
            assertNull(database.settingsDao().get())
            assertNull(database.semesterDao().getCurrent())
            assertTrue(activeSemesters.isEmpty())
            assertTrue(activeSubjects.isEmpty())
            assertNull(database.subjectDao().getOpeningBalance(subject.id))
            assertTrue(activeSlots.isEmpty())
            assertNull(checkInRepo.getById(checkIn.id))
            assertTrue(eventRepo.observeAll().first().isEmpty())
            assertTrue(holidayRepo.observeAll().first().isEmpty())
            assertTrue(notificationLogRepo.observeRecent(10).first().isEmpty())

            val restoredSemester = semesterRepo.getOrCreateCurrentSemester()
            assertEquals("Semester 1", restoredSemester.name)
            assertTrue(restoredSemester.isCurrent)

            val restoredSettings = settingsRepo.getSettings()
            assertEquals(50, restoredSettings.periodMinutes)
            assertEquals(75, restoredSettings.targetPercent)
            assertEquals(SetupState.IN_PROGRESS, restoredSettings.setupState)
            assertEquals(0, restoredSettings.setupNextWeekday)
        }

    @Test
    fun migration1To2_preservesClassSlotsAndBackfillsCreatedAt_andUpdateLeavesCreatedAtUnchanged() =
        runTest {
            val dbName = "migration_test_${UUID.randomUUID()}.db"
            val context = ApplicationProvider.getApplicationContext<Context>()
            try {
                val originalUpdatedAt = 1_765_000_000_000L
                val v1Helper = createOpenHelperFromExportedSchema(context, dbName, schemaVersion = 1)
                v1Helper.writableDatabase.use { v1Db ->
                    v1Db.execSQL(
                        """
                        INSERT INTO semesters (id, name, startedOn, endedOn, isCurrent, updatedAt, version, archivedAt)
                        VALUES ('sem-1', 'Semester 1', '2026-08-01', NULL, 1, $originalUpdatedAt, 1, NULL)
                        """.trimIndent(),
                    )
                    v1Db.execSQL(
                        """
                        INSERT INTO subjects (id, semesterId, name, nameKey, archivedAt, updatedAt, version)
                        VALUES ('sub-1', 'sem-1', 'Maths', 'maths', NULL, $originalUpdatedAt, 1)
                        """.trimIndent(),
                    )
                    v1Db.execSQL(
                        """
                        INSERT INTO class_slots (id, subjectId, weekday, startTime, endTime, weight, archivedAt, updatedAt, version)
                        VALUES ('slot-1', 'sub-1', 0, 540, 590, 2, NULL, $originalUpdatedAt, 1)
                        """.trimIndent(),
                    )
                }
                v1Helper.close()

                // Opening Room at v3 runs MIGRATION_1_2 and MIGRATION_2_3 and validates schema.
                val roomDb =
                    Room
                        .databaseBuilder(context, AttendanceDatabase::class.java, dbName)
                        .addMigrations(AttendanceDatabase.MIGRATION_1_2, AttendanceDatabase.MIGRATION_2_3)
                        .allowMainThreadQueries()
                        .build()
                try {
                    roomDb.openHelper.writableDatabase
                        .query(
                            "SELECT weekday, startTime, endTime, weight, createdAt, updatedAt " +
                                "FROM class_slots WHERE id = 'slot-1'",
                        ).use { cursor ->
                            assertTrue(cursor.moveToFirst())
                            assertEquals(0, cursor.getInt(0))
                            assertEquals(540, cursor.getInt(1))
                            assertEquals(590, cursor.getInt(2))
                            assertEquals(2, cursor.getInt(3))
                            assertEquals(originalUpdatedAt, cursor.getLong(4))
                            assertEquals(originalUpdatedAt, cursor.getLong(5))
                        }

                    val laterClock = Clock.fixed(Instant.ofEpochMilli(originalUpdatedAt + 60_000L), ZoneOffset.UTC)
                    val migratedSlotRepo =
                        SlotRepositoryImpl(
                            database = roomDb,
                            slotDao = roomDb.slotDao(),
                            subjectDao = roomDb.subjectDao(),
                            clock = laterClock,
                        )
                    val edited =
                        migratedSlotRepo.updateSlot(
                            slotId = "slot-1",
                            weekday = 0,
                            timeRange = TimeRange(LocalTime.of(9, 10), LocalTime.of(10, 0)),
                            weight = 1,
                        )
                    assertEquals(Instant.ofEpochMilli(originalUpdatedAt), edited.createdAt)
                    assertEquals(Instant.ofEpochMilli(originalUpdatedAt + 60_000L), edited.updatedAt)
                } finally {
                    roomDb.close()
                }
            } finally {
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun migration2To3_preservesCheckInsAndBackfillsNotificationSuppressedFalse() =
        runTest {
            val dbName = "migration_v2_v3_${UUID.randomUUID()}.db"
            val context = ApplicationProvider.getApplicationContext<Context>()
            try {
                val nowMs = 1_765_100_000_000L
                val v2Helper = createOpenHelperFromExportedSchema(context, dbName, schemaVersion = 2)
                v2Helper.writableDatabase.use { v2Db ->
                    v2Db.execSQL(
                        """
                        INSERT INTO semesters (id, name, startedOn, endedOn, isCurrent, updatedAt, version, archivedAt)
                        VALUES ('sem-1', 'Semester 1', '2026-08-01', NULL, 1, $nowMs, 1, NULL)
                        """.trimIndent(),
                    )
                    v2Db.execSQL(
                        """
                        INSERT INTO subjects (id, semesterId, name, nameKey, archivedAt, updatedAt, version)
                        VALUES ('sub-1', 'sem-1', 'Maths', 'maths', NULL, $nowMs, 1)
                        """.trimIndent(),
                    )
                    v2Db.execSQL(
                        """
                        INSERT INTO check_ins (id, subjectId, slotId, localDate, startTime, endTime, weight, dueAt, status, answer, attendedPeriods, isLate, answeredAt, updatedAt, version)
                        VALUES ('ci-1', 'sub-1', NULL, '2026-12-08', 540, 590, 1, $nowMs, 'NOTIFIED', NULL, 0, 0, NULL, $nowMs, 1)
                        """.trimIndent(),
                    )
                }
                v2Helper.close()

                val roomDb =
                    Room
                        .databaseBuilder(context, AttendanceDatabase::class.java, dbName)
                        .addMigrations(AttendanceDatabase.MIGRATION_1_2, AttendanceDatabase.MIGRATION_2_3)
                        .allowMainThreadQueries()
                        .build()
                try {
                    roomDb.openHelper.writableDatabase
                        .query("SELECT answer, notificationSuppressed FROM check_ins WHERE id = 'ci-1'")
                        .use { cursor ->
                            assertTrue(cursor.moveToFirst())
                            assertTrue(cursor.isNull(0))
                            assertEquals(0, cursor.getInt(1))
                        }

                    val checkInRepoMigrated =
                        CheckInRepositoryImpl(
                            database = roomDb,
                            checkInDao = roomDb.checkInDao(),
                            attendanceEventDao = roomDb.attendanceEventDao(),
                        )
                    val loaded = checkInRepoMigrated.getById("ci-1")
                    assertNotNull(loaded)
                    assertFalse(loaded!!.notificationSuppressed)
                } finally {
                    roomDb.close()
                }
            } finally {
                context.deleteDatabase(dbName)
            }
        }

    @Test
    fun startNewSemester_withCopy_copiesSubjectsAndSlotsWithoutOpeningBalances_andIsolatesCurrentSlots() =
        runTest {
            val sem1 = semesterRepo.getOrCreateCurrentSemester()
            val maths = subjectRepo.createSubject(sem1.id, "Maths", openingAttended = 18, openingTotal = 22).subject
            val archived = subjectRepo.createSubject(sem1.id, "Old Lab").subject
            subjectRepo.archiveSubject(archived.id)
            slotRepo.createSlot(maths.id, weekday = 0, TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)), weight = 1)

            val createdAt = Instant.parse("2026-12-10T05:00:00Z")
            val sem2 =
                semesterRepo.startNewSemester(
                    name = "Semester 2",
                    startedOn = LocalDate.of(2026, 12, 10),
                    copyTimetable = true,
                    createdAt = createdAt,
                )

            assertTrue(sem2.isCurrent)
            val sem2Subjects = subjectRepo.observeActiveSubjects(sem2.id).first()
            assertEquals(1, sem2Subjects.size)
            assertEquals("Maths", sem2Subjects.single().subject.name)
            assertNull(sem2Subjects.single().openingBalance)

            val currentSlots = slotRepo.observeActiveSlots().first()
            assertEquals(1, currentSlots.size)
            assertEquals(sem2Subjects.single().subject.id, currentSlots.single().subjectId)
            assertEquals(createdAt, currentSlots.single().createdAt)

            // Past semester subject remains queryable across semesters for History display.
            val allSubjects = subjectRepo.observeAllSubjectsAcrossSemesters().first()
            assertEquals(3, allSubjects.size)
        }

    @Test
    fun trackedCounts_ignoreOpeningBalanceCancelledAndHoliday_andPortalUpdateReplacesOpeningOnly() =
        runTest {
            val sem = semesterRepo.getOrCreateCurrentSemester()
            val cn = subjectRepo.createSubject(sem.id, "CN", openingAttended = 20, openingTotal = 25).subject
            val slot =
                slotRepo.createSlot(
                    subjectId = cn.id,
                    weekday = 0,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )

            suspend fun addAnswered(
                dayOffset: Long,
                answer: Answer,
                weight: Int = 1,
            ) {
                val date = LocalDate.of(2026, 12, 1).plusDays(dayOffset)
                val id = UUID.randomUUID().toString()
                checkInRepo.insertIdempotently(
                    CheckIn(
                        id = id,
                        subjectId = cn.id,
                        slotId = slot.id,
                        localDate = date,
                        timeRange = slot.timeRange,
                        weight = weight,
                        dueAt = Instant.parse("2026-12-07T04:20:00Z"),
                        status = CheckInStatus.NOTIFIED,
                        updatedAt = Instant.now(),
                    ),
                )
                checkInRepo.answerCheckIn(
                    checkInId = id,
                    answer = answer,
                    answeredAt = Instant.parse("2026-12-07T04:25:00Z"),
                )
            }

            addAnswered(0, Answer.ATTENDED)
            addAnswered(1, Answer.PARTIAL, weight = 2)
            addAnswered(2, Answer.ABSENT)
            addAnswered(3, Answer.BUNKED)
            addAnswered(4, Answer.CANCELLED)
            addAnswered(5, Answer.HOLIDAY)

            val trackedMap = checkInRepo.observeTrackedSubjectCounts(sem.id).first()
            // Attended = 1 + 1 = 2; Total = 1 + 2 + 1 + 1 = 5 (cancelled & holiday = 0; opening ignored).
            assertEquals(2, trackedMap[cn.id]?.attended)
            assertEquals(5, trackedMap[cn.id]?.total)

            val eventsBeforeUpdate = eventRepo.observeAll().first().size

            // First portal update to 30/36 -> opening becomes 28/31 (existing row bumps version 1 -> 2).
            subjectRepo.upsertOpeningBalance(cn.id, attendedPeriods = 28, totalPeriods = 31)
            val firstEntity = database.subjectDao().getOpeningBalance(cn.id)!!
            assertEquals(2, firstEntity.version)
            val afterFirst = checkInRepo.observeSubjectCounts(sem.id).first()[cn.id]!!
            assertEquals(30, afterFirst.attended)
            assertEquals(36, afterFirst.total)

            // Subsequent answered class adds on top of 30/36 -> 31/37.
            addAnswered(6, Answer.ATTENDED)
            val afterNewClass = checkInRepo.observeSubjectCounts(sem.id).first()[cn.id]!!
            assertEquals(31, afterNewClass.attended)
            assertEquals(37, afterNewClass.total)

            // Second portal update replaces previous opening balance cleanly and bumps version 2 -> 3.
            subjectRepo.upsertOpeningBalance(cn.id, attendedPeriods = 37, totalPeriods = 44)
            val secondEntity = database.subjectDao().getOpeningBalance(cn.id)!!
            assertEquals(3, secondEntity.version)
            assertTrue(secondEntity.updatedAt >= firstEntity.updatedAt)
            val afterSecond = checkInRepo.observeSubjectCounts(sem.id).first()[cn.id]!!
            // Tracked is now 3/6; opening 37/44 + 3/6 = 40/50.
            assertEquals(40, afterSecond.attended)
            assertEquals(50, afterSecond.total)
            // Only the 7 answered check-ins generated events; opening balance updates generated none.
            assertEquals(eventsBeforeUpdate + 1, eventRepo.observeAll().first().size)

            // Subject without an existing opening_balances row creates version 1 on first portal update.
            val os = subjectRepo.createSubject(sem.id, "OS").subject
            assertNull(database.subjectDao().getOpeningBalance(os.id))
            subjectRepo.upsertOpeningBalance(os.id, attendedPeriods = 10, totalPeriods = 12)
            assertEquals(1, database.subjectDao().getOpeningBalance(os.id)!!.version)
        }

    private fun createOpenHelperFromExportedSchema(
        context: Context,
        dbName: String,
        schemaVersion: Int,
    ): SupportSQLiteOpenHelper {
        val schemaPath = "${AttendanceDatabase::class.java.canonicalName}/$schemaVersion.json"
        val schemaJson =
            InstrumentationRegistry
                .getInstrumentation()
                .context
                .assets
                .open(schemaPath)
                .bufferedReader()
                .use { it.readText() }
        val databaseJson = JSONObject(schemaJson).getJSONObject("database")
        val callback =
            object : SupportSQLiteOpenHelper.Callback(databaseJson.getInt("version")) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    val entities = databaseJson.getJSONArray("entities")
                    for (i in 0 until entities.length()) {
                        val entity = entities.getJSONObject(i)
                        val tableName = entity.getString("tableName")
                        db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", tableName))
                        val indices = entity.optJSONArray("indices")
                        if (indices != null) {
                            for (j in 0 until indices.length()) {
                                val index = indices.getJSONObject(j)
                                db.execSQL(index.getString("createSql").replace("\${TABLE_NAME}", tableName))
                            }
                        }
                    }
                    val setupQueries = databaseJson.optJSONArray("setupQueries")
                    if (setupQueries != null) {
                        for (i in 0 until setupQueries.length()) {
                            db.execSQL(setupQueries.getString(i))
                        }
                    }
                }

                override fun onUpgrade(
                    db: SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) {
                    // Fresh v1 creation only.
                }
            }
        val config =
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        return FrameworkSQLiteOpenHelperFactory().create(config)
    }

    private suspend inline fun <reified T : Throwable> assertThrows(block: suspend () -> Unit): T {
        try {
            block()
        } catch (throwable: Throwable) {
            if (throwable is T) return throwable
            fail("Expected ${T::class.java.simpleName} but caught ${throwable::class.java.simpleName}")
        }
        fail("Expected ${T::class.java.simpleName} to be thrown")
        throw AssertionError("Unreachable")
    }

    private suspend fun assertThrowsIllegalArgument(block: suspend () -> Unit) {
        assertThrows<IllegalArgumentException>(block)
    }
}
