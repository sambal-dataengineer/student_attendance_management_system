package com.sambal.attendancetracker

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.AnswerCheckInResult
import com.sambal.attendancetracker.domain.usecase.BuildAttendanceRecordsCsv
import com.sambal.attendancetracker.domain.usecase.BuildSubjectSummaryCsv
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.StartNewSemester
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.presentation.components.answerButtonTag
import com.sambal.attendancetracker.presentation.components.formatFullDisplay
import com.sambal.attendancetracker.presentation.components.formatShortDisplay
import com.sambal.attendancetracker.presentation.navigation.AppRootViewModel
import com.sambal.attendancetracker.presentation.navigation.AttendanceAppRoot
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableViewModel
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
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
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SEMESTER_CONFIRM_BUTTON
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
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import com.sambal.attendancetracker.presentation.timetable.TimetableRoute
import com.sambal.attendancetracker.presentation.timetable.TimetableViewModel
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_HOLIDAY_BUTTON
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_HOLIDAY_TODAY
import com.sambal.attendancetracker.presentation.today.TodayRoute
import com.sambal.attendancetracker.presentation.today.TodayViewModel
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
        settingsRepository = SettingsRepositoryImpl(database, database.settingsDao())
        semesterRepository = SemesterRepositoryImpl(database, database.semesterDao())
        subjectRepository =
            SubjectRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                subjectDao = database.subjectDao(),
                slotDao = database.slotDao(),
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
            )
        holidayRepository = HolidayRepositoryImpl(database, database.holidayDao())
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
            val today = LocalDate.of(2026, 12, 7)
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
            assertTrue(checkInRepository.insertIdempotently(checkIn))
            assertTrue(notificationHelper.postCheckInPrompt(checkIn, "Maths", isLate = false))
            val notificationId = NotificationHelper.notificationIdForCheckIn(checkIn.id)
            assertTrue(notificationManager.activeNotifications.any { it.id == notificationId })

            MarkHoliday(
                clock = mondayClock,
                holidayRepository = holidayRepository,
                notificationCanceller = notificationHelper,
                alarmScheduler = {},
            )(today)

            assertFalse(notificationManager.activeNotifications.any { it.id == notificationId })
            val updated = checkInRepository.getById(checkIn.id)!!
            assertEquals(Answer.HOLIDAY, updated.answer)
            assertEquals(
                EventType.HOLIDAY_APPLIED.name,
                database
                    .attendanceEventDao()
                    .getForCheckIn(checkIn.id)
                    .single()
                    .eventType,
            )

            val statsCount = checkInRepository.observeSubjectCounts(sem.id).first()[maths.id]
            assertEquals(AttendanceCount(4, 5), statsCount)

            val rejected =
                AnswerCheckIn(mondayClock, checkInRepository, holidayRepository)(
                    checkInId = checkIn.id,
                    answer = Answer.ATTENDED,
                    now = mondayClock.instant(),
                )
            assertTrue(rejected is AnswerCheckInResult.RejectedHoliday)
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

                val deadline = System.currentTimeMillis() + 5_000L
                while ((!outFile.exists() || outFile.length() == 0L) && System.currentTimeMillis() < deadline) {
                    Thread.sleep(50)
                }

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

        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).performClick()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_DELETE_DATA).performClick()

        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON).assertIsNotEnabled()
        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_INPUT).performTextInput("delete")
        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON).assertIsNotEnabled()

        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_INPUT).performTextReplacement("DELETE")
        composeRule.onNodeWithTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON).assertIsEnabled().performClick()

        waitForText(context.getString(R.string.onboarding_continue)).assertIsDisplayed()

        runBlocking {
            assertTrue(workCancelled)
            assertFalse(notificationPreferencesStore.hasPromptedNotificationPermission.first())
            val progress = onboardingStore.progress.first()
            assertFalse(progress.isSetupComplete)
            assertFalse(progress.isBasicsDone)

            val settings = settingsRepository.getSettings()
            assertEquals(50, settings.periodMinutes)
            assertEquals(75, settings.targetPercent)
            assertEquals(SetupState.IN_PROGRESS, settings.setupState)

            val sem = semesterRepository.getOrCreateCurrentSemester()
            assertEquals("Semester 1", sem.name)
            assertTrue(subjectRepository.observeActiveSubjects(sem.id).first().isEmpty())
            assertTrue(holidayRepository.observeAll().first().isEmpty())
        }
    }

    @Test
    fun todayHolidayMenu_andSettingsSemesterAndHolidaysScreens_workEndToEnd() {
        val checkInId =
            runBlocking {
                val today = LocalDate.of(2026, 12, 7)
                val sem = semesterRepository.getOrCreateCurrentSemester()
                val maths = subjectRepository.createSubject(sem.id, "Maths").subject
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = today.appWeekday(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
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
                checkInRepository
                    .observeForDate(today)
                    .first()
                    .single()
                    .id
            }

        launchAppRoot()

        // Mark today as holiday from Today top bar menu.
        composeRule.onNodeWithTag(TEST_TAG_TODAY_HOLIDAY_BUTTON).performClick()
        composeRule.onNodeWithTag(TEST_TAG_TODAY_HOLIDAY_TODAY).performClick()

        waitForText(context.getString(R.string.today_holiday_banner)).assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.ATTENDED)).assertDoesNotExist()
        val expectedMarked =
            context.getString(
                R.string.holiday_marked_feedback,
                LocalDate.of(2026, 12, 7).formatShortDisplay(),
            )
        composeRule.onNodeWithText(expectedMarked).assertIsDisplayed()

        // Navigate to Settings -> Holidays and remove today's holiday.
        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).performClick()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_HOLIDAYS).performClick()

        val today = LocalDate.of(2026, 12, 7)
        composeRule.onNodeWithTag(holidayRowTag(today)).assertIsDisplayed()
        composeRule.onNodeWithTag(holidayRemoveTag(today)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.holidays_remove_confirm)).performClick()
        composeRule.onNodeWithTag(holidayRowTag(today)).assertDoesNotExist()

        // Back to Settings -> Semester -> start Semester 2 copying timetable.
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_SEMESTER).performClick()

        composeRule.onNodeWithTag(TEST_TAG_SEMESTER_START_NEW_BUTTON).performClick()
        composeRule.onNodeWithTag(TEST_TAG_SEMESTER_NAME_INPUT).performTextReplacement("Spring 2027")
        composeRule.onNodeWithTag(TEST_TAG_SEMESTER_NEXT_BUTTON).performClick()
        composeRule.onNodeWithTag(TEST_TAG_SEMESTER_CONFIRM_BUTTON).performClick()

        waitForText("Spring 2027").assertIsDisplayed()
        composeRule.onNodeWithText("Semester 1").assertIsDisplayed()
        val archivedRange =
            context.getString(
                R.string.semester_date_range,
                LocalDate.of(2026, 12, 7).formatFullDisplay(),
                LocalDate.of(2026, 12, 7).formatFullDisplay(),
            )
        composeRule.onNodeWithText(archivedRange).assertIsDisplayed()
    }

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
                answerCheckIn = AnswerCheckIn(mondayClock, checkInRepository, holidayRepository),
                undoLastAnswer = UndoLastAnswer(mondayClock, checkInRepository),
                markHoliday = markHoliday,
                observePendingCheckIns = ObservePendingCheckIns(checkInRepository),
                notificationCanceller = notificationHelper,
                alarmScheduler = {},
            )
        val timetableViewModel =
            TimetableViewModel(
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
        val settingsViewModel = SettingsViewModel(settingsRepository)
        val holidaysViewModel = HolidaysViewModel(mondayClock, holidayRepository, markHoliday, removeHoliday)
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

        composeRule.setContent {
            AttendanceTrackerTheme {
                AttendanceAppRoot(
                    areNotificationsEnabled = { true },
                    rootViewModel = rootViewModel,
                    onboardingViewModelProvider = { _, _ ->
                        OnboardingViewModel(settingsRepository, semesterRepository, onboardingStore)
                    },
                    onboardingTimetableViewModelProvider = { _, _ ->
                        OnboardingTimetableViewModel(
                            settingsRepository = settingsRepository,
                            semesterRepository = semesterRepository,
                            onboardingProgressStore = onboardingStore,
                            subjectRepository = subjectRepository,
                            slotRepository = slotRepository,
                            alarmScheduler = {},
                        )
                    },
                    todayTabContent = { openPending, openHistory ->
                        TodayRoute(
                            onOpenPending = openPending,
                            onOpenHistory = openHistory,
                            areNotificationsEnabled = { true },
                            viewModel = todayViewModel,
                        )
                    },
                    timetableTabContent = { add, edit ->
                        TimetableRoute(onAddClass = add, onEditClass = edit, viewModel = timetableViewModel)
                    },
                    statsTabContent = { StatsRoute(viewModel = statsViewModel) },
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
