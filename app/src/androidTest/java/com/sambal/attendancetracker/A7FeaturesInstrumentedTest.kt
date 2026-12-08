package com.sambal.attendancetracker

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sambal.attendancetracker.background.BackgroundEntryPoint
import com.sambal.attendancetracker.background.CheckInNotificationCoordinator
import com.sambal.attendancetracker.background.NotificationHelper
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.NotificationPreferencesStore
import com.sambal.attendancetracker.data.local.OnboardingPreferencesStore
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.NotificationLogRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.schedule.appWeekday
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.BuildAttendanceRecordsCsv
import com.sambal.attendancetracker.domain.usecase.BuildSubjectSummaryCsv
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.ObservePortalSubjects
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.StartNewSemester
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.domain.usecase.UpdateSubjectFromPortal
import com.sambal.attendancetracker.presentation.checkin.HistoryCalendarRoute
import com.sambal.attendancetracker.presentation.checkin.HistoryCalendarViewModel
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_DAY_SHEET
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_HOLIDAY_LOCKED_MESSAGE
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_NEXT_MONTH
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_PREV_MONTH
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_REMOVE_HOLIDAY_BUTTON
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_SCREEN
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_SHEET_LOCKED_NOTE
import com.sambal.attendancetracker.presentation.checkin.calendarDayCellTag
import com.sambal.attendancetracker.presentation.components.answerButtonTag
import com.sambal.attendancetracker.presentation.components.formatFullDisplay
import com.sambal.attendancetracker.presentation.components.formatShortDisplay
import com.sambal.attendancetracker.presentation.navigation.AppRootViewModel
import com.sambal.attendancetracker.presentation.navigation.AppRoutes
import com.sambal.attendancetracker.presentation.navigation.AttendanceAppRoot
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableViewModel
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.onboarding.TEST_TAG_WELCOME_CONTINUE
import com.sambal.attendancetracker.presentation.settings.DeleteDataRoute
import com.sambal.attendancetracker.presentation.settings.DeleteDataViewModel
import com.sambal.attendancetracker.presentation.settings.ExportDataViewModel
import com.sambal.attendancetracker.presentation.settings.ExportKind
import com.sambal.attendancetracker.presentation.settings.HolidaysRoute
import com.sambal.attendancetracker.presentation.settings.HolidaysViewModel
import com.sambal.attendancetracker.presentation.settings.SemesterRoute
import com.sambal.attendancetracker.presentation.settings.SemesterViewModel
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.settings.SettingsViewModel
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_DELETE_DATA_CONFIRM_BUTTON
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_DELETE_DATA_INPUT
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_HOLIDAYS_LIST
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SEMESTER_CONFIRM_BUTTON
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SEMESTER_LIST
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SEMESTER_NAME_INPUT
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SEMESTER_NEXT_BUTTON
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SEMESTER_START_NEW_BUTTON
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_DELETE_DATA
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_HOLIDAYS
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_SEMESTER
import com.sambal.attendancetracker.presentation.settings.holidayRemoveTag
import com.sambal.attendancetracker.presentation.settings.holidayRowTag
import com.sambal.attendancetracker.presentation.settings.writeCsvToOutputStream
import com.sambal.attendancetracker.presentation.stats.StatsRoute
import com.sambal.attendancetracker.presentation.stats.StatsViewModel
import com.sambal.attendancetracker.presentation.stats.TEST_TAG_STATS_UPDATE_BUTTON
import com.sambal.attendancetracker.presentation.stats.TEST_TAG_UPDATE_ATTENDED_FIELD
import com.sambal.attendancetracker.presentation.stats.TEST_TAG_UPDATE_SAVE_BUTTON
import com.sambal.attendancetracker.presentation.stats.TEST_TAG_UPDATE_TOTAL_FIELD
import com.sambal.attendancetracker.presentation.stats.UpdateAttendanceRoute
import com.sambal.attendancetracker.presentation.stats.UpdateAttendanceViewModel
import com.sambal.attendancetracker.presentation.stats.updateSubjectRowTag
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import com.sambal.attendancetracker.presentation.timetable.AddEditClassRoute
import com.sambal.attendancetracker.presentation.timetable.AddEditClassViewModel
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_TIMETABLE_PAGER
import com.sambal.attendancetracker.presentation.timetable.TimetableRoute
import com.sambal.attendancetracker.presentation.timetable.TimetableScreen
import com.sambal.attendancetracker.presentation.timetable.TimetableUiState
import com.sambal.attendancetracker.presentation.timetable.TimetableViewModel
import com.sambal.attendancetracker.presentation.timetable.timetableDayTabTag
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_CALENDAR_BUTTON
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_CALENDAR_DOT
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_HOLIDAY_BANNER
import com.sambal.attendancetracker.presentation.today.TodayRoute
import com.sambal.attendancetracker.presentation.today.TodayViewModel
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class A7FeaturesInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var database: AttendanceDatabase
    private lateinit var settingsRepository: SettingsRepositoryImpl
    private lateinit var semesterRepository: SemesterRepositoryImpl
    private lateinit var subjectRepository: SubjectRepositoryImpl
    private lateinit var slotRepository: SlotRepositoryImpl
    private lateinit var checkInRepository: CheckInRepositoryImpl
    private lateinit var holidayRepository: HolidayRepositoryImpl
    private lateinit var notificationLogRepository: NotificationLogRepositoryImpl
    private lateinit var dataStoreFile: File
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var onboardingStore: OnboardingPreferencesStore
    private lateinit var notificationPreferencesStore: NotificationPreferencesStore

    private val mondayClock: Clock =
        Clock.fixed(
            LocalDate
                .of(2026, 12, 7)
                .atTime(11, 30)
                .atZone(AppTime.ZONE_ID)
                .toInstant(),
            ZoneOffset.UTC,
        )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        notificationManager = context.getSystemService(NotificationManager::class.java)
        val entryPoint =
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                BackgroundEntryPoint::class.java,
            )
        notificationHelper = entryPoint.notificationHelper()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        notificationManager.cancelAll()
        notificationHelper.ensureChannels()

        database =
            Room
                .inMemoryDatabaseBuilder(context, AttendanceDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        settingsRepository = SettingsRepositoryImpl(database, database.settingsDao(), mondayClock)
        semesterRepository =
            SemesterRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                clock = mondayClock,
            )
        subjectRepository =
            SubjectRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                subjectDao = database.subjectDao(),
                slotDao = database.slotDao(),
                clock = mondayClock,
            )
        slotRepository =
            SlotRepositoryImpl(
                database = database,
                slotDao = database.slotDao(),
                subjectDao = database.subjectDao(),
                clock = Clock.fixed(Instant.parse("2026-12-07T01:00:00Z"), ZoneOffset.UTC),
            )
        checkInRepository =
            CheckInRepositoryImpl(
                database = database,
                checkInDao = database.checkInDao(),
                attendanceEventDao = database.attendanceEventDao(),
                clock = mondayClock,
            )
        holidayRepository = HolidayRepositoryImpl(database, database.holidayDao(), mondayClock)
        notificationLogRepository = NotificationLogRepositoryImpl(database.notificationLogDao())

        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreFile = File(context.cacheDir, "a7_test_${UUID.randomUUID()}.preferences_pb")
        dataStore =
            PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { dataStoreFile },
            )
        onboardingStore = OnboardingPreferencesStore(dataStore)
        notificationPreferencesStore = NotificationPreferencesStore(dataStore)
    }

    @After
    fun tearDown() {
        notificationManager.cancelAll()
        database.close()
        dataStoreScope.cancel()
        dataStoreFile.delete()
    }

    @Test
    fun markHoliday_e3_and_e14_cancelsLiveNotification_keepsStats_andRejectsAnswer() =
        runBlocking {
            val today = mondayClock.currentAppDate()
            val sem = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(sem.id, "Maths", 4, 5).subject
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = maths.id,
                    slotId = null,
                    localDate = today,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = mondayClock.instant().minusSeconds(3_600),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = mondayClock.instant().minusSeconds(3_600),
                )
            assertTrue(
                "Precondition failed: check-in row should insert idempotently",
                checkInRepository.insertIdempotently(checkIn),
            )
            assertTrue(
                "Precondition failed: postCheckInPrompt should post prompt notification",
                notificationHelper.postCheckInPrompt(checkIn, "Maths", isLate = false),
            )
            val notificationId = NotificationHelper.notificationIdForCheckIn(checkIn.id)
            assertTrue(
                "Live prompt notification $notificationId should become active in NotificationManager",
                awaitCondition { notificationManager.activeNotifications.any { it.id == notificationId } },
            )

            MarkHoliday(
                clock = mondayClock,
                holidayRepository = holidayRepository,
                notificationCanceller = notificationHelper,
                alarmScheduler = {},
            )(today)

            assertTrue(
                "E3 failed: MarkHoliday must cancel live notification $notificationId",
                awaitCondition { notificationManager.activeNotifications.none { it.id == notificationId } },
            )
            val updated = checkInRepository.getById(checkIn.id)!!
            assertEquals(
                "E3 failed: unanswered check-in on holiday must resolve to HOLIDAY",
                Answer.HOLIDAY,
                updated.answer,
            )
            assertEquals(
                "E3 failed: resolving check-in on holiday must append HOLIDAY_APPLIED audit event",
                EventType.HOLIDAY_APPLIED.name,
                database
                    .attendanceEventDao()
                    .getForCheckIn(checkIn.id)
                    .single()
                    .eventType,
            )

            val statsCount = checkInRepository.observeSubjectCounts(sem.id).first()[maths.id]
            assertEquals(
                "E3 failed: marking holiday must leave attendance counts (4/5) unchanged",
                AttendanceCount(4, 5),
                statsCount,
            )

            val rejected =
                AnswerCheckIn(mondayClock, checkInRepository, holidayRepository)(
                    checkInId = checkIn.id,
                    answer = Answer.ATTENDED,
                    now = mondayClock.instant(),
                )
            assertTrue(
                "E14 failed: answering a check-in on a holiday must return RejectedHoliday, got $rejected",
                rejected is AnswerCheckInResult.RejectedHoliday,
            )
        }

    @Test
    fun removeHoliday_e22_movesEndedClassToPendingWithoutNotifying() =
        runBlocking {
            val today = LocalDate.of(2026, 12, 7) // Monday
            val createdEarlier = today.atTime(7, 0).atZone(AppTime.ZONE_ID).toInstant()
            val sem = semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val physics = subjectRepository.createSubject(sem.id, "Physics").subject
            val endedSlot =
                slotRepository.createSlot(
                    subjectId = physics.id,
                    weekday = today.appWeekday(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            // Backdate slot createdAt so EnsureCheckIns treats 9:50 AM on today as eligible.
            database.openHelper.writableDatabase.execSQL(
                "UPDATE class_slots SET createdAt = ${createdEarlier.toEpochMilli()} WHERE id = '${endedSlot.id}'",
            )
            holidayRepository.addHoliday(today)

            val ensureCheckIns =
                EnsureCheckIns(
                    clock = mondayClock,
                    settingsRepository = settingsRepository,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    holidayRepository = holidayRepository,
                    checkInRepository = checkInRepository,
                )
            RemoveHoliday(
                clock = mondayClock,
                holidayRepository = holidayRepository,
                ensureCheckIns = ensureCheckIns,
                checkInRepository = checkInRepository,
                alarmScheduler = {},
            )(today)

            val coordinator =
                CheckInNotificationCoordinator(
                    clock = mondayClock,
                    ensureCheckIns = ensureCheckIns,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    checkInRepository = checkInRepository,
                    notificationLogRepository = notificationLogRepository,
                    notifier = notificationHelper,
                    alarmScheduler = {},
                )
            coordinator.processDueCheckIns(forceLateCopy = true)

            assertTrue(notificationManager.activeNotifications.isEmpty())
            val pending =
                ObservePendingCheckIns(checkInRepository)(mondayClock.instant()).first()
            assertEquals(1, pending.size)
            assertEquals(endedSlot.id, pending.single().slotId)
            assertTrue(pending.single().notificationSuppressed)
            assertTrue(notificationLogRepository.getForCheckIn(pending.single().id).isEmpty())
        }

    @Test
    fun csvExport_writesUtf8BomAndCurrentSemesterOnlyToFileUri() =
        runBlocking {
            val sem1 = semesterRepository.getOrCreateCurrentSemester()
            val oldSub = subjectRepository.createSubject(sem1.id, "Old Sub", 2, 2).subject
            assertTrue(
                checkInRepository.insertIdempotently(
                    CheckIn(
                        id = "ci-old",
                        subjectId = oldSub.id,
                        slotId = null,
                        localDate = LocalDate.of(2026, 9, 1),
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = Instant.parse("2026-09-01T04:20:00Z"),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ATTENDED,
                        attendedPeriods = 1,
                        answeredAt = Instant.parse("2026-09-01T04:25:00Z"),
                        updatedAt = Instant.parse("2026-09-01T04:25:00Z"),
                    ),
                ),
            )

            val sem2 =
                semesterRepository.startNewSemester(
                    name = "Semester 2",
                    startedOn = LocalDate.of(2026, 12, 1),
                    copyTimetable = false,
                    createdAt = mondayClock.instant(),
                )
            val maths = subjectRepository.createSubject(sem2.id, "=Maths", 18, 22).subject
            assertTrue(
                checkInRepository.insertIdempotently(
                    CheckIn(
                        id = "ci-cur",
                        subjectId = maths.id,
                        slotId = null,
                        localDate = LocalDate.of(2026, 12, 7),
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = Instant.parse("2026-12-07T04:20:00Z"),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ATTENDED,
                        attendedPeriods = 1,
                        answeredAt = Instant.parse("2026-12-07T04:25:00Z"),
                        updatedAt = Instant.parse("2026-12-07T04:25:00Z"),
                    ),
                ),
            )

            val recordsViewModel =
                ExportDataViewModel(
                    clock = mondayClock,
                    buildAttendanceRecordsCsv =
                        BuildAttendanceRecordsCsv(
                            mondayClock,
                            semesterRepository,
                            subjectRepository,
                            checkInRepository,
                        ),
                    buildSubjectSummaryCsv =
                        BuildSubjectSummaryCsv(
                            mondayClock,
                            ObserveStats(
                                settingsRepository,
                                semesterRepository,
                                subjectRepository,
                                slotRepository,
                                checkInRepository,
                            ),
                        ),
                    ioDispatcher = Dispatchers.IO,
                )

            val outFile = File(context.cacheDir, "exported_records_${UUID.randomUUID()}.csv")
            try {
                val uri = Uri.fromFile(outFile)
                recordsViewModel.onRequestExport(ExportKind.RECORDS)
                recordsViewModel.onDocumentSelected { content ->
                    val stream =
                        context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Failed to open output stream")
                    writeCsvToOutputStream(stream, content)
                }

                assertTrue(
                    "Export output file should be written within 5s",
                    awaitCondition { outFile.exists() && outFile.length() > 0L },
                )

                val bytes = outFile.readBytes()
                assertTrue(bytes.size >= 3)
                assertArrayEquals(
                    byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()),
                    bytes.copyOfRange(0, 3),
                )
                val text = bytes.toString(Charsets.UTF_8)
                assertTrue(text.contains("'=Maths"))
                assertFalse(text.contains("Old Sub"))
            } finally {
                outFile.delete()
            }
        }

    @Test
    fun deleteMyDataUi_wipesRoomAndDataStore_andResetsToOnboardingWelcome() {
        runBlocking {
            settingsRepository.updatePreferences(periodMinutes = 60, targetPercent = 80)
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val sem = semesterRepository.getOrCreateCurrentSemester()
            subjectRepository.createSubject(sem.id, "Maths", 10, 12)
            holidayRepository.addHoliday(LocalDate.of(2026, 12, 25))
            onboardingStore.markSetupComplete()
            notificationPreferencesStore.markNotificationPermissionPrompted()
        }

        var workCancelled = false
        launchAppRoot(onWorkCancel = { workCancelled = true })

        waitForTab(context.getString(R.string.tab_settings)).performClick()
        waitForTag(TEST_TAG_SETTINGS_DELETE_DATA).performScrollTo().performClick()

        waitForTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON).performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_INPUT).performTextInput("delete")
        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON).performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_INPUT).performTextReplacement("DELETE1")
        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON).performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_INPUT).performTextReplacement("DELETE")
        composeRule
            .onNodeWithTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON)
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        waitForTag(TEST_TAG_WELCOME_CONTINUE).assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_continue)).assertIsDisplayed()

        runBlocking {
            assertTrue("Background catch-up work must be cancelled on data wipe", workCancelled)
            assertFalse(
                "Notification permission prompt flag must be cleared on data wipe",
                notificationPreferencesStore.hasPromptedNotificationPermission.first(),
            )
            val progress = onboardingStore.progress.first()
            assertFalse("Onboarding setupComplete must reset to false", progress.isSetupComplete)
            assertFalse("Onboarding basicsDone must reset to false", progress.isBasicsDone)

            val settings = settingsRepository.getSettings()
            assertEquals("Period minutes must reset to default 50", 50, settings.periodMinutes)
            assertEquals("Target percent must reset to default 75", 75, settings.targetPercent)
            assertEquals("SetupState must reset to IN_PROGRESS", SetupState.IN_PROGRESS, settings.setupState)

            val sem = semesterRepository.getOrCreateCurrentSemester()
            assertEquals("Default Semester 1 must be re-seeded", "Semester 1", sem.name)
            assertTrue(
                "All subjects must be wiped after delete my data",
                subjectRepository.observeActiveSubjects(sem.id).first().isEmpty(),
            )
            assertTrue(
                "All holidays must be wiped after delete my data",
                holidayRepository.observeAll().first().isEmpty(),
            )
        }
    }

    @Test
    fun todayTopBar_andSettingsSemesterAndHolidaysScreens_workEndToEnd() {
        val today = mondayClock.currentAppDate()
        val pastHoliday = today.minusDays(2)
        val checkInId =
            runBlocking {
                val sem = semesterRepository.getOrCreateCurrentSemester()
                val maths = subjectRepository.createSubject(sem.id, "Maths").subject
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = today.appWeekday(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
                holidayRepository.addHoliday(pastHoliday)
                settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
                EnsureCheckIns(
                    clock = mondayClock,
                    settingsRepository = settingsRepository,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    holidayRepository = holidayRepository,
                    checkInRepository = checkInRepository,
                )(mondayClock.instant())
                checkInRepository
                    .observeForDate(today)
                    .first()
                    .single()
                    .id
            }

        launchAppRoot()

        // Today top bar has ONLY the Calendar icon (with unanswered dot) and no obsolete icons.
        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).assertIsDisplayed()
        composeRule
            .onNodeWithTag(TEST_TAG_TODAY_CALENDAR_DOT, useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.today_action_calendar_unanswered_cd))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("today_holiday_button").assertDoesNotExist()
        composeRule.onNodeWithTag("today_pending_button").assertDoesNotExist()
        composeRule.onNodeWithTag("today_history_button").assertDoesNotExist()

        // Mark today as holiday from Calendar day sheet.
        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).performClick()
        waitForTag(TEST_TAG_CALENDAR_SCREEN).assertIsDisplayed()
        waitForTag(calendarDayCellTag(today)).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON).performClick()

        val expectedMarked =
            context.getString(
                R.string.holiday_marked_feedback,
                today.formatShortDisplay(),
            )
        waitForText(expectedMarked).assertIsDisplayed()
        dismissCalendarDaySheet()
        composeRule.onNodeWithContentDescription(context.getString(R.string.onboarding_back_cd)).performClick()

        // Today shows info-only holiday banner (no remove button) and hides answer buttons & dot.
        waitForTag(TEST_TAG_TODAY_HOLIDAY_BANNER).assertIsDisplayed()
        waitForText(context.getString(R.string.today_holiday_banner)).assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.ATTENDED)).assertDoesNotExist()
        composeRule.onNodeWithTag(TEST_TAG_TODAY_CALENDAR_DOT, useUnmergedTree = true).assertDoesNotExist()

        // Navigate to Settings -> Holidays: past holiday has no delete button, today can be removed.
        waitForTab(context.getString(R.string.tab_settings)).performClick()
        waitForTag(TEST_TAG_SETTINGS_HOLIDAYS).performScrollTo().performClick()

        waitForText(context.getString(R.string.holidays_section_past)).assertIsDisplayed()
        waitForTag(TEST_TAG_HOLIDAYS_LIST).performScrollToNode(hasTestTag(holidayRowTag(pastHoliday)))
        composeRule.onNodeWithTag(holidayRemoveTag(pastHoliday)).assertDoesNotExist()

        waitForText(context.getString(R.string.holidays_section_upcoming)).assertIsDisplayed()
        waitForTag(TEST_TAG_HOLIDAYS_LIST).performScrollToNode(hasTestTag(holidayRowTag(today)))
        waitForTag(holidayRowTag(today)).assertIsDisplayed()
        composeRule.onNodeWithTag(holidayRemoveTag(today)).performClick()
        waitForText(context.getString(R.string.holidays_remove_confirm)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(holidayRowTag(today)).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag(holidayRowTag(today)).assertDoesNotExist()

        // Back to Settings -> Semester -> start Semester 2 copying timetable.
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForTag(TEST_TAG_SETTINGS_SEMESTER).performScrollTo().performClick()

        waitForTag(TEST_TAG_SEMESTER_START_NEW_BUTTON).performClick()
        waitForTag(TEST_TAG_SEMESTER_NAME_INPUT).performTextReplacement("Spring 2027")
        composeRule.onNodeWithTag(TEST_TAG_SEMESTER_NEXT_BUTTON).performClick()
        waitForTag(TEST_TAG_SEMESTER_CONFIRM_BUTTON).performClick()

        waitForText("Spring 2027").assertIsDisplayed()
        val archivedRange =
            context.getString(
                R.string.semester_date_range,
                today.formatFullDisplay(),
                today.formatFullDisplay(),
            )
        waitForTag(TEST_TAG_SEMESTER_LIST).performScrollToNode(hasText(archivedRange))
        composeRule.onNodeWithText("Semester 1").assertIsDisplayed()
        composeRule.onNodeWithText(archivedRange).assertIsDisplayed()
    }

    @Test
    fun calendarTodayHolidayMarkAndRemove_e22_preserveStatsAndCancelNotification() {
        val today = mondayClock.currentAppDate()
        val tomorrow = today.plusDays(1)
        val createdEarlier = today.atTime(7, 0).atZone(AppTime.ZONE_ID).toInstant()
        lateinit var awaitingCheckInId: String

        runBlocking {
            val sem = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(sem.id, "Maths", 4, 5).subject
            val awaitingSlot =
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = today.appWeekday(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            slotRepository.createSlot(
                subjectId = maths.id,
                weekday = today.appWeekday(),
                timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(14, 50)),
                weight = 1,
            )
            database.openHelper.writableDatabase.execSQL(
                "UPDATE class_slots SET createdAt = ${createdEarlier.toEpochMilli()}",
            )
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)

            EnsureCheckIns(
                clock = mondayClock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )(mondayClock.instant())

            val checkInsToday = checkInRepository.observeForDate(today).first()
            val awaitingCheckIn = checkInsToday.first { it.slotId == awaitingSlot.id }
            awaitingCheckInId = awaitingCheckIn.id

            val notified =
                checkInRepository.updateStatus(
                    checkInId = awaitingCheckInId,
                    status = CheckInStatus.NOTIFIED,
                    isLate = false,
                )
            assertTrue(notificationHelper.postCheckInPrompt(notified, "Maths", isLate = false))
            val notifId = NotificationHelper.notificationIdForCheckIn(awaitingCheckInId)
            assertTrue(
                "Live notification should appear before marking holiday",
                awaitCondition { notificationManager.activeNotifications.any { it.id == notifId } },
            )
        }

        launchAppRoot()

        // Confirm Stats before marking holiday: 4/5 periods opening balance.
        val expectedRatio = context.getString(R.string.stats_periods_ratio, 4, 5)
        waitForTab(context.getString(R.string.tab_stats)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(expectedRatio).fetchSemanticsNodes().size == 2
        }
        waitForTab(context.getString(R.string.tab_today)).performClick()
        composeRule.onNodeWithTag(TEST_TAG_TODAY_CALENDAR_DOT, useUnmergedTree = true).assertIsDisplayed()

        // Open Calendar: mark & remove tomorrow (future holiday).
        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).performClick()
        waitForTag(TEST_TAG_CALENDAR_SCREEN).assertIsDisplayed()
        waitForTag(calendarDayCellTag(tomorrow)).performClick()
        waitForTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON).performClick()
        waitForText(context.getString(R.string.holiday_marked_feedback, tomorrow.formatShortDisplay()))
            .assertIsDisplayed()
        waitForTag(TEST_TAG_CALENDAR_REMOVE_HOLIDAY_BUTTON).performClick()
        waitForText(context.getString(R.string.holiday_removed_feedback, tomorrow.formatShortDisplay()))
            .assertIsDisplayed()
        runBlocking {
            assertFalse(holidayRepository.isHoliday(tomorrow))
        }
        dismissCalendarDaySheet()

        // Mark today as holiday from Calendar: live notification disappears, sheet shows Remove holiday.
        waitForTag(calendarDayCellTag(today)).performClick()
        waitForTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON).performClick()
        waitForText(context.getString(R.string.holiday_marked_feedback, today.formatShortDisplay()))
            .assertIsDisplayed()
        waitForTag(TEST_TAG_CALENDAR_REMOVE_HOLIDAY_BUTTON).assertIsDisplayed()
        dismissCalendarDaySheet()

        runBlocking {
            val notifId = NotificationHelper.notificationIdForCheckIn(awaitingCheckInId)
            assertTrue(
                "Marking today as holiday must cancel awaiting class notification",
                awaitCondition { notificationManager.activeNotifications.none { it.id == notifId } },
            )
        }

        // Back to Today: info-only holiday banner shows, dot hidden.
        composeRule.onNodeWithContentDescription(context.getString(R.string.onboarding_back_cd)).performClick()
        waitForTag(TEST_TAG_TODAY_HOLIDAY_BANNER).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_TODAY_CALENDAR_DOT, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag(answerButtonTag(awaitingCheckInId, Answer.ATTENDED)).assertDoesNotExist()

        // Remove today's holiday from Calendar: E22 suppresses notification, reopens class inside window.
        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).performClick()
        waitForTag(calendarDayCellTag(today)).performClick()
        waitForTag(TEST_TAG_CALENDAR_REMOVE_HOLIDAY_BUTTON).performClick()
        waitForText(context.getString(R.string.holiday_removed_feedback, today.formatShortDisplay()))
            .assertIsDisplayed()
        waitForTag(answerButtonTag(awaitingCheckInId, Answer.ATTENDED)).assertIsDisplayed()
        dismissCalendarDaySheet()
        composeRule.onNodeWithContentDescription(context.getString(R.string.onboarding_back_cd)).performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(TEST_TAG_TODAY_HOLIDAY_BANNER).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag(TEST_TAG_TODAY_CALENDAR_DOT, useUnmergedTree = true).assertIsDisplayed()

        runBlocking {
            assertTrue(
                "E22: removing holiday must NOT post any notification",
                notificationManager.activeNotifications.isEmpty(),
            )
            assertTrue(
                "No notification log entry may exist for reopened ended class",
                notificationLogRepository.getForCheckIn(awaitingCheckInId).isEmpty(),
            )
            val reopened = checkInRepository.getById(awaitingCheckInId)!!
            assertEquals(null, reopened.answer)
            assertTrue(reopened.notificationSuppressed)
        }

        // Stats remain identical to before marking (4/5 periods).
        waitForTab(context.getString(R.string.tab_stats)).performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(expectedRatio).fetchSemanticsNodes().size == 2
        }
    }

    @Test
    fun statsUpdateFromPortal_validatesInline_updatesListAndStats_andWorksForZeroSubjects() {
        val cnId: String
        val osId: String
        runBlocking {
            val semester = semesterRepository.getOrCreateCurrentSemester()
            val cn = subjectRepository.createSubject(semester.id, "CN", openingAttended = 40, openingTotal = 48).subject
            val os = subjectRepository.createSubject(semester.id, "OS").subject
            cnId = cn.id
            osId = os.id
            val slot =
                slotRepository.createSlot(
                    subjectId = cn.id,
                    weekday = AppTime.MONDAY,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 2,
                )
            for (day in 0L until 5L) {
                val answer = if (day == 4L) Answer.ABSENT else Answer.ATTENDED
                val attended = if (answer == Answer.ATTENDED) 2 else 0
                val id = UUID.randomUUID().toString()
                checkInRepository.insertIdempotently(
                    CheckIn(
                        id = id,
                        subjectId = cn.id,
                        slotId = slot.id,
                        localDate = LocalDate.of(2026, 12, 1).plusDays(day),
                        timeRange = slot.timeRange,
                        weight = 2,
                        dueAt = Instant.parse("2026-12-06T04:20:00Z"),
                        status = CheckInStatus.NOTIFIED,
                        answer = answer,
                        attendedPeriods = attended,
                        answeredAt = Instant.parse("2026-12-06T04:25:00Z"),
                        updatedAt = Instant.parse("2026-12-06T04:25:00Z"),
                    ),
                )
            }
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            onboardingStore.markBasicsDone()
        }

        launchAppRoot()

        waitForTab(context.getString(R.string.tab_stats)).performClick()
        waitForTag(TEST_TAG_STATS_UPDATE_BUTTON).performClick()

        waitForText("CN").assertIsDisplayed()
        waitForText("48/58").assertIsDisplayed()
        waitForText("OS").assertIsDisplayed()
        waitForText("0/0").assertIsDisplayed()

        composeRule.onNodeWithTag(updateSubjectRowTag(cnId)).performClick()
        waitForTag(TEST_TAG_UPDATE_ATTENDED_FIELD).assertIsDisplayed()

        // Validation 1: Attended > Total disables Save.
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_ATTENDED_FIELD).performTextReplacement("60")
        waitForText(context.getString(R.string.update_attendance_error_attended_exceeds_total)).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_SAVE_BUTTON).assertIsNotEnabled()

        // Validation 2: Attended < tracked (8/10) disables Save.
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_ATTENDED_FIELD).performTextReplacement("6")
        waitForText(context.getString(R.string.update_attendance_error_attended_below_tracked, 8)).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_SAVE_BUTTON).assertIsNotEnabled()

        // Validation 3: Numbers don't add up (10/10 with 8/10 tracked -> opening 2/0) disables Save.
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_ATTENDED_FIELD).performTextReplacement("10")
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_TOTAL_FIELD).performTextReplacement("10")
        waitForText(context.getString(R.string.update_attendance_error_dont_add_up)).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_SAVE_BUTTON).assertIsNotEnabled()

        // Valid update: 50/60 saves, shows "Updated", keeps user on list with updated numbers.
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_ATTENDED_FIELD).performTextReplacement("50")
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_TOTAL_FIELD).performTextReplacement("60")
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_SAVE_BUTTON).assertIsEnabled().performClick()

        waitForText(context.getString(R.string.update_attendance_saved)).assertIsDisplayed()
        waitForText("50/60").assertIsDisplayed()

        // 0/0 subject OS updates cleanly to 10/12.
        composeRule.onNodeWithTag(updateSubjectRowTag(osId)).performClick()
        waitForTag(TEST_TAG_UPDATE_ATTENDED_FIELD).performTextReplacement("10")
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_TOTAL_FIELD).performTextReplacement("12")
        composeRule.onNodeWithTag(TEST_TAG_UPDATE_SAVE_BUTTON).assertIsEnabled().performClick()
        waitForText("10/12").assertIsDisplayed()

        // Navigate back to Stats and confirm updated cards & overall (60/72).
        composeRule.onNodeWithContentDescription(context.getString(R.string.onboarding_back_cd)).performClick()
        waitForText(context.getString(R.string.stats_periods_ratio, 60, 72)).assertIsDisplayed()
        waitForText(context.getString(R.string.stats_periods_ratio, 50, 60)).assertIsDisplayed()
        waitForText(context.getString(R.string.stats_periods_ratio, 10, 12)).assertIsDisplayed()
    }

    @Test
    fun timetableHorizontalPager_swipesBetweenDays_syncsTabs_andAddsToSelectedDay() {
        runBlocking {
            val semester = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(semester.id, "Maths").subject
            val physics = subjectRepository.createSubject(semester.id, "Physics").subject
            val lab = subjectRepository.createSubject(semester.id, "Lab").subject
            slotRepository.createSlot(
                subjectId = maths.id,
                weekday = AppTime.MONDAY,
                timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                weight = 1,
            )
            val tuesday = AppTime.MONDAY + 1
            slotRepository.createSlot(
                subjectId = physics.id,
                weekday = tuesday,
                timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(10, 50)),
                weight = 1,
            )
            slotRepository.createSlot(
                subjectId = lab.id,
                weekday = AppTime.SUNDAY,
                timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                weight = 2,
            )
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            onboardingStore.markBasicsDone()
        }

        launchAppRoot()

        waitForTab(context.getString(R.string.tab_timetable)).performClick()
        // Initial weekday is Monday (mondayClock).
        waitForText("Maths").assertIsDisplayed()
        composeRule.onNodeWithTag(timetableDayTabTag(AppTime.MONDAY)).assertIsSelected()

        // Swiping left reveals Tuesday and selects Tuesday tab.
        val tuesday = AppTime.MONDAY + 1
        composeRule.onNodeWithTag(TEST_TAG_TIMETABLE_PAGER).performTouchInput { swipeLeft() }
        waitForText("Physics").assertIsDisplayed()
        composeRule.onNodeWithTag(timetableDayTabTag(tuesday)).assertIsSelected()

        // Tapping + FAB while on Tuesday opens Add class for Tuesday.
        composeRule.onNodeWithContentDescription(context.getString(R.string.timetable_add_class_cd)).performClick()
        waitForText(
            context.getString(R.string.add_edit_day_label, context.getString(R.string.weekday_tue)),
        ).assertIsDisplayed()
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        // Tapping Sunday tab switches to Sunday; swiping past Sunday does not wrap to Monday.
        waitForTag(timetableDayTabTag(AppTime.SUNDAY)).performScrollTo().performClick()
        waitForText("Lab").assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_TIMETABLE_PAGER).performTouchInput { swipeLeft() }
        waitForText("Lab").assertIsDisplayed()
        composeRule.onNodeWithTag(timetableDayTabTag(AppTime.SUNDAY)).assertIsSelected()

        // Full week hides pager and shows all days; toggling off restores Sunday pager.
        composeRule.onNodeWithText(context.getString(R.string.timetable_full_week_toggle)).performClick()
        composeRule.onNodeWithTag(TEST_TAG_TIMETABLE_PAGER).assertDoesNotExist()
        waitForText("Maths").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.timetable_full_week_toggle)).performClick()
        waitForTag(TEST_TAG_TIMETABLE_PAGER).assertIsDisplayed()
        waitForText("Lab").assertIsDisplayed()

        // Swiping right from Monday does not wrap around to Sunday.
        waitForTag(timetableDayTabTag(AppTime.MONDAY)).performScrollTo().performClick()
        waitForText("Maths").assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_TIMETABLE_PAGER).performTouchInput { swipeRight() }
        waitForText("Maths").assertIsDisplayed()
        composeRule.onNodeWithTag(timetableDayTabTag(AppTime.MONDAY)).assertIsSelected()
    }

    @Test
    fun timetablePager_preservesSelectedWeekdayAcrossStateRestoration() {
        val restorationTester = StateRestorationTester(composeRule)
        var selectedWeekday = AppTime.MONDAY + 2
        restorationTester.setContent {
            AttendanceTrackerTheme {
                TimetableScreen(
                    state =
                        TimetableUiState(
                            isLoaded = true,
                            selectedWeekday = selectedWeekday,
                            hasAnyClasses = true,
                        ),
                    onSelectWeekday = { selectedWeekday = it },
                    onToggleFullWeek = {},
                    onAddClass = {},
                    onSlotTapped = {},
                    onDismissActionSheet = {},
                    onChangeTime = {},
                    onChangeWeight = {},
                    onRequestDelete = {},
                    onDismissDeleteDialog = {},
                    onConfirmDelete = {},
                )
            }
        }

        val wednesday = AppTime.MONDAY + 2
        composeRule.onNodeWithTag(timetableDayTabTag(wednesday)).assertIsSelected()
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithTag(timetableDayTabTag(wednesday)).assertIsSelected()
    }

    @Test
    fun historyCalendar_opensFromToday_showsDayStatesAndSheet_andPreservesEditedDeletedHistory() {
        val today = mondayClock.currentAppDate()
        runBlocking {
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val semester = semesterRepository.startNewSemester("Sem 1", LocalDate.of(2026, 11, 1))
            val maths = subjectRepository.createSubject(semester.id, "Maths", 0, 0)
            val physics = subjectRepository.createSubject(semester.id, "Physics", 0, 0)
            val chemistry = subjectRepository.createSubject(semester.id, "Chemistry", 0, 0)

            val friday = AppTime.MONDAY + 4
            val mathsFridaySlot =
                slotRepository.createSlot(
                    subjectId = maths.subject.id,
                    weekday = friday,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            val chemFridaySlot =
                slotRepository.createSlot(
                    subjectId = chemistry.subject.id,
                    weekday = friday,
                    timeRange = TimeRange(LocalTime.of(11, 0), LocalTime.of(11, 50)),
                    weight = 1,
                )
            slotRepository.createSlot(
                subjectId = physics.subject.id,
                weekday = today.appWeekday(),
                timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(14, 50)),
                weight = 1,
            )

            val nov28 = LocalDate.of(2026, 11, 28) // Before answer window starting Nov 30
            val dec4 = LocalDate.of(2026, 12, 4)
            val dec5 = LocalDate.of(2026, 12, 5)
            val dec3 = LocalDate.of(2026, 12, 3)
            val dec2 = LocalDate.of(2026, 12, 2)
            val dec1 = LocalDate.of(2026, 12, 1)

            val now = mondayClock.instant()
            val pastCheckIns =
                listOf(
                    CheckIn(
                        id = "cal-nov28-maths",
                        slotId = mathsFridaySlot.id,
                        subjectId = maths.subject.id,
                        localDate = nov28,
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = nov28.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ATTENDED,
                        attendedPeriods = 1,
                        answeredAt = now,
                        updatedAt = now,
                    ),
                    CheckIn(
                        id = "cal-dec4-maths",
                        slotId = mathsFridaySlot.id,
                        subjectId = maths.subject.id,
                        localDate = dec4,
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = dec4.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ATTENDED,
                        attendedPeriods = 1,
                        answeredAt = now,
                        updatedAt = now,
                    ),
                    CheckIn(
                        id = "cal-dec4-chem",
                        slotId = chemFridaySlot.id,
                        subjectId = chemistry.subject.id,
                        localDate = dec4,
                        timeRange = TimeRange(LocalTime.of(11, 0), LocalTime.of(11, 50)),
                        weight = 1,
                        dueAt = dec4.atTime(11, 50).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ATTENDED,
                        attendedPeriods = 1,
                        answeredAt = now,
                        updatedAt = now,
                    ),
                    CheckIn(
                        id = "cal-dec5-maths",
                        slotId = mathsFridaySlot.id,
                        subjectId = maths.subject.id,
                        localDate = dec5,
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                        dueAt = dec5.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.ABSENT,
                        attendedPeriods = 0,
                        answeredAt = now,
                        updatedAt = now,
                    ),
                    CheckIn(
                        id = "cal-dec3-maths",
                        slotId = mathsFridaySlot.id,
                        subjectId = maths.subject.id,
                        localDate = dec3,
                        timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                        weight = 2,
                        dueAt = dec3.atTime(15, 40).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.NOTIFIED,
                        answer = Answer.PARTIAL,
                        attendedPeriods = 1,
                        answeredAt = now,
                        updatedAt = now,
                    ),
                    CheckIn(
                        id = "cal-dec2-maths",
                        slotId = mathsFridaySlot.id,
                        subjectId = maths.subject.id,
                        localDate = dec2,
                        timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(10, 50)),
                        weight = 1,
                        dueAt = dec2.atTime(10, 50).atZone(AppTime.ZONE_ID).toInstant(),
                        status = CheckInStatus.MISSED,
                        answer = null,
                        attendedPeriods = 0,
                        answeredAt = null,
                        updatedAt = now,
                    ),
                )
            pastCheckIns.forEach { checkInRepository.insertIdempotently(it) }
            holidayRepository.addHoliday(dec1)

            // Edit Maths Friday slot time and delete Chemistry Friday slot AFTER Dec 4 occurred.
            slotRepository.updateSlot(
                slotId = mathsFridaySlot.id,
                weekday = friday,
                timeRange = TimeRange(LocalTime.of(8, 0), LocalTime.of(8, 50)),
                weight = 1,
            )
            slotRepository.archiveSlot(chemFridaySlot.id)
        }

        launchAppRoot()

        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).performClick()
        waitForTag(TEST_TAG_CALENDAR_SCREEN).assertIsDisplayed()
        waitForText("December 2026").assertIsDisplayed()

        // Accessibility descriptions confirm rule evaluation: green, red, blue, grey+dot, holiday.
        waitForTag(calendarDayCellTag(LocalDate.of(2026, 12, 4)))
            .assertContentDescriptionEquals("4 December, Attended all classes")
        composeRule
            .onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 5)))
            .assertContentDescriptionEquals("5 December, Absent all classes")
        composeRule
            .onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 3)))
            .assertContentDescriptionEquals("3 December, Mixed or partial attendance")
        composeRule
            .onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 2)))
            .assertContentDescriptionEquals("2 December, Not answered")
        composeRule
            .onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 1)))
            .assertContentDescriptionEquals("1 December, Holiday")

        // Tapping Dec 4 (inside window) preserves original 9:00 AM Maths & deleted Chemistry rows and shows answers.
        composeRule.onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 4))).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForText("Friday, 4 December 2026").assertIsDisplayed()
        waitForText("Maths").assertIsDisplayed()
        waitForText("9:00 AM \u2013 9:50 AM").assertIsDisplayed()
        waitForText("Chemistry").assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag("cal-dec4-maths", Answer.ATTENDED)).assertIsSelected()
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON).assertDoesNotExist()
        dismissCalendarDaySheet()

        // Tapping unanswered Dec 2 (inside window): answer -> Green, change -> Red, Undo -> Grey, re-answer -> Green.
        composeRule.onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 2))).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag("cal-dec2-maths", Answer.ATTENDED)).performClick()
        waitForText(context.getString(R.string.action_undo_label)).assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag("cal-dec2-maths", Answer.ABSENT)).performClick()
        waitForText(context.getString(R.string.action_undo_label)).performClick()
        composeRule.waitUntil(5_000) {
            runCatching {
                composeRule
                    .onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 2)))
                    .assertContentDescriptionEquals("2 December, Not answered")
            }.isSuccess
        }
        composeRule.onNodeWithTag(answerButtonTag("cal-dec2-maths", Answer.ATTENDED)).performClick()
        dismissCalendarDaySheet()
        waitForTag(calendarDayCellTag(LocalDate.of(2026, 12, 2)))
            .assertContentDescriptionEquals("2 December, Attended all classes")

        // Tapping holiday Dec 1 shows Holiday and no class rows.
        composeRule.onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 1))).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForText(context.getString(R.string.calendar_sheet_holiday)).assertIsDisplayed()
        dismissCalendarDaySheet()

        // Tapping Sunday Dec 6 shows No classes.
        composeRule.onNodeWithTag(calendarDayCellTag(LocalDate.of(2026, 12, 6))).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForText(context.getString(R.string.calendar_sheet_no_classes)).assertIsDisplayed()
        dismissCalendarDaySheet()

        // Today (Dec 7) has an upcoming un-ended 2:00 PM class showing "Not started" and allows Mark holiday.
        composeRule.onNodeWithTag(calendarDayCellTag(today)).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForText(context.getString(R.string.calendar_result_not_started)).assertIsDisplayed()
        waitForTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON).assertIsDisplayed()
        dismissCalendarDaySheet()

        // Month arrows stop at semester start (Nov 2026) and currentMonth + 6 (Jun 2027); Nov 28 is Locked.
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_PREV_MONTH).performClick()
        waitForText("November 2026").assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_PREV_MONTH).assertIsNotEnabled()
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_PREV_MONTH).performClick()
        waitForText("November 2026").assertIsDisplayed()

        waitForTag(calendarDayCellTag(LocalDate.of(2026, 11, 28))).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForTag(TEST_TAG_CALENDAR_SHEET_LOCKED_NOTE).assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag("cal-nov28-maths", Answer.ATTENDED)).assertDoesNotExist()
        dismissCalendarDaySheet()

        val forwardMonths =
            listOf(
                "December 2026",
                "January 2027",
                "February 2027",
                "March 2027",
                "April 2027",
                "May 2027",
                "June 2027",
            )
        for (monthTitle in forwardMonths) {
            composeRule.onNodeWithTag(TEST_TAG_CALENDAR_NEXT_MONTH).performClick()
            waitForText(monthTitle).assertIsDisplayed()
        }
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_NEXT_MONTH).assertIsNotEnabled()
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_NEXT_MONTH).performClick()
        waitForText("June 2027").assertIsDisplayed()

        // Back button returns to Today with no unanswered classes left in window -> dot is gone.
        composeRule.onNodeWithContentDescription(context.getString(R.string.onboarding_back_cd)).performClick()
        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_TODAY_CALENDAR_DOT, useUnmergedTree = true).assertDoesNotExist()
        composeRule
            .onNodeWithContentDescription(context.getString(R.string.today_action_calendar_cd))
            .assertIsDisplayed()
    }

    @Test
    fun calendarSheet_todayWithRealAnswer_locksHolidayControls() {
        val today = mondayClock.currentAppDate()
        runBlocking {
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val sem = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(sem.id, "Maths").subject
            val slot =
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = today.appWeekday(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            checkInRepository.insertIdempotently(
                CheckIn(
                    id = "ci-today-answered",
                    subjectId = maths.id,
                    slotId = slot.id,
                    localDate = today,
                    timeRange = slot.timeRange,
                    weight = 1,
                    dueAt = today.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                    status = CheckInStatus.NOTIFIED,
                    answer = Answer.ATTENDED,
                    attendedPeriods = 1,
                    answeredAt = mondayClock.instant(),
                    updatedAt = mondayClock.instant(),
                ),
            )
        }

        launchAppRoot()

        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).performClick()
        waitForTag(calendarDayCellTag(today)).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForTag(TEST_TAG_CALENDAR_HOLIDAY_LOCKED_MESSAGE).assertIsDisplayed()
        waitForText(context.getString(R.string.calendar_holiday_locked_answered)).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON).assertDoesNotExist()
        dismissCalendarDaySheet()
    }

    private fun dismissCalendarDaySheet() {
        Espresso.pressBack()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(TEST_TAG_CALENDAR_DAY_SHEET).fetchSemanticsNodes().isEmpty()
        }
    }

    private suspend fun awaitCondition(
        timeoutMs: Long = 5_000L,
        condition: suspend () -> Boolean,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            delay(50)
        }
        return condition()
    }

    private fun waitForTab(label: String) =
        composeRule
            .also { rule ->
                rule.waitUntil(5_000) {
                    rule.onAllNodes(hasText(label) and isSelectable()).fetchSemanticsNodes().isNotEmpty()
                }
            }.onNode(hasText(label) and isSelectable())

    private fun waitForTag(tag: String) =
        composeRule
            .also { rule ->
                rule.waitUntil(5_000) {
                    rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
                }
            }.onNodeWithTag(tag)

    private fun waitForText(text: String) =
        composeRule
            .also { rule ->
                rule.waitUntil(5_000) {
                    rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
                }
            }.onNodeWithText(text)

    private fun launchAppRoot(onWorkCancel: () -> Unit = {}) {
        val rootViewModel = AppRootViewModel(onboardingStore, settingsRepository)
        val ensureCheckIns =
            EnsureCheckIns(
                clock = mondayClock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )
        val markHoliday = MarkHoliday(mondayClock, holidayRepository, notificationHelper, {})
        val removeHoliday =
            RemoveHoliday(mondayClock, holidayRepository, ensureCheckIns, checkInRepository, {})
        val answerCheckIn = AnswerCheckIn(mondayClock, checkInRepository, holidayRepository)
        val changeAnswer = ChangeAnswer(mondayClock, checkInRepository, holidayRepository)
        val undoLastAnswer = UndoLastAnswer(mondayClock, checkInRepository)
        val todayViewModel =
            TodayViewModel(
                clock = mondayClock,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                checkInRepository = checkInRepository,
                holidayRepository = holidayRepository,
                settingsRepository = settingsRepository,
                ensureCheckIns = ensureCheckIns,
                answerCheckIn = answerCheckIn,
                undoLastAnswer = undoLastAnswer,
                observePendingCheckIns = ObservePendingCheckIns(checkInRepository),
                notificationCanceller = notificationHelper,
                alarmScheduler = {},
            )
        val timetableViewModel =
            TimetableViewModel(
                savedStateHandle = SavedStateHandle(),
                clock = mondayClock,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                alarmScheduler = {},
            )
        val statsViewModel =
            StatsViewModel(
                observeStats =
                    ObserveStats(
                        settingsRepository = settingsRepository,
                        semesterRepository = semesterRepository,
                        subjectRepository = subjectRepository,
                        slotRepository = slotRepository,
                        checkInRepository = checkInRepository,
                    ),
                calculateWhatIf = CalculateWhatIf(),
            )
        val updateAttendanceViewModel =
            UpdateAttendanceViewModel(
                savedStateHandle = SavedStateHandle(),
                observePortalSubjects =
                    ObservePortalSubjects(
                        semesterRepository = semesterRepository,
                        subjectRepository = subjectRepository,
                        checkInRepository = checkInRepository,
                    ),
                updateSubjectFromPortal = UpdateSubjectFromPortal(subjectRepository = subjectRepository),
            )
        val settingsViewModel = SettingsViewModel(settingsRepository)
        val holidaysViewModel =
            HolidaysViewModel(
                clock = mondayClock,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
                markHoliday = markHoliday,
                removeHoliday = removeHoliday,
            )
        val semesterViewModel =
            SemesterViewModel(
                semesterRepository = semesterRepository,
                startNewSemester = StartNewSemester(mondayClock, semesterRepository, notificationHelper, {}),
            )
        val deleteDataViewModel =
            DeleteDataViewModel(
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                onboardingProgressStore = onboardingStore,
                notificationPreferencesStore = notificationPreferencesStore,
                backgroundWorkCanceller = onWorkCancel,
                notificationCanceller = notificationHelper,
                alarmScheduler = {},
            )
        val historyCalendarViewModel =
            HistoryCalendarViewModel(
                savedStateHandle = SavedStateHandle(),
                clock = mondayClock,
                observeCalendarBounds = ObserveCalendarBounds(mondayClock, semesterRepository),
                observeCalendarMonth =
                    ObserveCalendarMonth(
                        clock = mondayClock,
                        semesterRepository = semesterRepository,
                        subjectRepository = subjectRepository,
                        slotRepository = slotRepository,
                        checkInRepository = checkInRepository,
                        holidayRepository = holidayRepository,
                    ),
                ensureCheckIns = ensureCheckIns,
                answerCheckIn = answerCheckIn,
                changeAnswer = changeAnswer,
                undoLastAnswer = undoLastAnswer,
                markHoliday = markHoliday,
                removeHoliday = removeHoliday,
                notificationCanceller = notificationHelper,
            )

        // Scope onboarding ViewModels per ONBOARDING_GRAPH backstack entry ID so recompositions never recreate them,
        // while a Delete-data session reset (new ONBOARDING_GRAPH ID) creates a fresh ViewModel reading reset state.
        val onboardingViewModels = mutableMapOf<String, OnboardingViewModel>()
        val onboardingTimetableViewModels = mutableMapOf<String, OnboardingTimetableViewModel>()

        composeRule.setContent {
            AttendanceTrackerTheme {
                AttendanceAppRoot(
                    areNotificationsEnabled = { true },
                    rootViewModel = rootViewModel,
                    onboardingViewModelProvider = { controller, entry ->
                        val graphEntry =
                            remember(entry) {
                                controller.getBackStackEntry(AppRoutes.ONBOARDING_GRAPH)
                            }
                        remember(graphEntry.id) {
                            onboardingViewModels.getOrPut(graphEntry.id) {
                                OnboardingViewModel(settingsRepository, semesterRepository, onboardingStore)
                            }
                        }
                    },
                    onboardingTimetableViewModelProvider = { controller, entry ->
                        val graphEntry =
                            remember(entry) {
                                controller.getBackStackEntry(AppRoutes.ONBOARDING_GRAPH)
                            }
                        remember(graphEntry.id) {
                            onboardingTimetableViewModels.getOrPut(graphEntry.id) {
                                OnboardingTimetableViewModel(
                                    settingsRepository = settingsRepository,
                                    semesterRepository = semesterRepository,
                                    onboardingProgressStore = onboardingStore,
                                    subjectRepository = subjectRepository,
                                    slotRepository = slotRepository,
                                    alarmScheduler = {},
                                )
                            }
                        }
                    },
                    todayTabContent = { openCalendar ->
                        TodayRoute(
                            onOpenCalendar = openCalendar,
                            areNotificationsEnabled = { true },
                            viewModel = todayViewModel,
                        )
                    },
                    timetableTabContent = { add, edit ->
                        TimetableRoute(onAddClass = add, onEditClass = edit, viewModel = timetableViewModel)
                    },
                    statsTabContent = { onOpenUpdate ->
                        StatsRoute(onOpenUpdate = onOpenUpdate, viewModel = statsViewModel)
                    },
                    settingsTabContent = { actions ->
                        SettingsRoute(
                            onOpenReliableReminders = actions.onOpenReliableReminders,
                            onOpenNotificationPermission = actions.onOpenNotificationPermission,
                            onOpenSemester = actions.onOpenSemester,
                            onOpenHolidays = actions.onOpenHolidays,
                            onOpenExportData = actions.onOpenExportData,
                            onOpenDeleteData = actions.onOpenDeleteData,
                            areNotificationsEnabled = { true },
                            viewModel = settingsViewModel,
                        )
                    },
                    calendarScreenContent = { onBack ->
                        HistoryCalendarRoute(onNavigateBack = onBack, viewModel = historyCalendarViewModel)
                    },
                    updateAttendanceContent = { onBack ->
                        UpdateAttendanceRoute(onNavigateBack = onBack, viewModel = updateAttendanceViewModel)
                    },
                    addEditClassContent = { entry, onBack ->
                        val weekday =
                            entry.arguments?.getInt(AddEditClassViewModel.ARG_WEEKDAY) ?: AppTime.MONDAY
                        val slotId = entry.arguments?.getString(AddEditClassViewModel.ARG_SLOT_ID)
                        val focus = entry.arguments?.getString(AddEditClassViewModel.ARG_FOCUS)
                        val handle =
                            SavedStateHandle(
                                buildMap {
                                    put(AddEditClassViewModel.ARG_WEEKDAY, weekday)
                                    if (slotId != null) put(AddEditClassViewModel.ARG_SLOT_ID, slotId)
                                    if (focus != null) put(AddEditClassViewModel.ARG_FOCUS, focus)
                                },
                            )
                        val vm =
                            AddEditClassViewModel(
                                savedStateHandle = handle,
                                semesterRepository = semesterRepository,
                                subjectRepository = subjectRepository,
                                slotRepository = slotRepository,
                                settingsRepository = settingsRepository,
                                alarmScheduler = {},
                            )
                        AddEditClassRoute(onNavigateBack = onBack, viewModel = vm)
                    },
                    holidaysContent = { onBack ->
                        HolidaysRoute(onNavigateBack = onBack, viewModel = holidaysViewModel)
                    },
                    semesterContent = { onBack ->
                        SemesterRoute(onNavigateBack = onBack, viewModel = semesterViewModel)
                    },
                    deleteDataContent = { onBack, onReset ->
                        DeleteDataRoute(
                            onNavigateBack = onBack,
                            onDeletedResetToOnboarding = onReset,
                            viewModel = deleteDataViewModel,
                        )
                    },
                )
            }
        }
    }
}
