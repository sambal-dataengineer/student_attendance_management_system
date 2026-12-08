package com.sambal.attendancetracker

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.NotificationPreferencesStore
import com.sambal.attendancetracker.data.local.OnboardingPreferencesStore
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.debugdemo.DebugSettingsDemoAction
import com.sambal.attendancetracker.debugdemo.DemoDataSeeder
import com.sambal.attendancetracker.debugdemo.DemoPortalFixture
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarBounds
import com.sambal.attendancetracker.domain.usecase.ObserveCalendarMonth
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.presentation.checkin.HistoryCalendarRoute
import com.sambal.attendancetracker.presentation.checkin.HistoryCalendarViewModel
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_DAY_SHEET
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_PREV_MONTH
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_CALENDAR_SCREEN
import com.sambal.attendancetracker.presentation.checkin.calendarDayCellTag
import com.sambal.attendancetracker.presentation.navigation.AppRootViewModel
import com.sambal.attendancetracker.presentation.navigation.AppRoutes
import com.sambal.attendancetracker.presentation.navigation.AttendanceAppRoot
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableViewModel
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.settings.SettingsDemoAction
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.settings.SettingsViewModel
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_LOAD_DEMO_CONFIRM
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_LOAD_DEMO_DATA
import com.sambal.attendancetracker.presentation.stats.StatsRoute
import com.sambal.attendancetracker.presentation.stats.StatsViewModel
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_CALENDAR_BUTTON
import com.sambal.attendancetracker.presentation.today.TodayRoute
import com.sambal.attendancetracker.presentation.today.TodayViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock

@RunWith(AndroidJUnit4::class)
class DemoPortalInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var database: AttendanceDatabase
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var dataStoreFile: File
    private lateinit var onboardingStore: OnboardingPreferencesStore
    private lateinit var notificationPreferencesStore: NotificationPreferencesStore

    private lateinit var settingsRepository: SettingsRepositoryImpl
    private lateinit var semesterRepository: SemesterRepositoryImpl
    private lateinit var subjectRepository: SubjectRepositoryImpl
    private lateinit var slotRepository: SlotRepositoryImpl
    private lateinit var holidayRepository: HolidayRepositoryImpl
    private lateinit var checkInRepository: CheckInRepositoryImpl

    private val fixtureClock: Clock = Clock.fixed(DemoPortalFixture.FIXTURE_TEST_NOW, AppTime.ZONE_ID)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AttendanceDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreFile = File(context.filesDir, "demo_portal_test_${System.nanoTime()}.preferences_pb")
        dataStore =
            PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { dataStoreFile },
            )
        onboardingStore = OnboardingPreferencesStore(dataStore)
        notificationPreferencesStore = NotificationPreferencesStore(dataStore)

        settingsRepository = SettingsRepositoryImpl(database, database.settingsDao(), fixtureClock)
        semesterRepository =
            SemesterRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                subjectDao = database.subjectDao(),
                slotDao = database.slotDao(),
                clock = fixtureClock,
            )
        subjectRepository =
            SubjectRepositoryImpl(
                database = database,
                semesterDao = database.semesterDao(),
                subjectDao = database.subjectDao(),
                slotDao = database.slotDao(),
                clock = fixtureClock,
            )
        slotRepository =
            SlotRepositoryImpl(
                database = database,
                slotDao = database.slotDao(),
                subjectDao = database.subjectDao(),
                clock = fixtureClock,
            )
        holidayRepository =
            HolidayRepositoryImpl(
                database = database,
                holidayDao = database.holidayDao(),
                checkInDao = database.checkInDao(),
                attendanceEventDao = database.attendanceEventDao(),
                clock = fixtureClock,
            )
        checkInRepository =
            CheckInRepositoryImpl(
                database = database,
                checkInDao = database.checkInDao(),
                attendanceEventDao = database.attendanceEventDao(),
                clock = fixtureClock,
            )
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        dataStoreFile.delete()
    }

    @Test
    fun demoData_statsAndCalendarMatchCollegePortal() {
        val dataset =
            runBlocking {
                DemoDataSeeder.seedDemoData(
                    database = database,
                    settingsRepository = settingsRepository,
                    onboardingProgressStore = onboardingStore,
                    notificationPreferencesStore = notificationPreferencesStore,
                    realClock = fixtureClock,
                    markPostEndHolidays = false,
                )
            }

        runBlocking {
            val slots = slotRepository.observeActiveSlots().first()
            assertEquals(15, slots.size)
            assertTrue(slots.all { !it.createdAt.isAfter(DemoPortalFixture.SLOT_CREATED_AT) })

            val answeredCount = dataset.occurrences.count { it.answer != null }
            val events = database.attendanceEventDao().observeAll().first()
            assertEquals(answeredCount, events.size)
            assertTrue(events.all { it.eventType == EventType.ANSWERED.name })

            val pendingCheckIns = ObservePendingCheckIns(checkInRepository)(fixtureClock.instant()).first()
            assertEquals(1, pendingCheckIns.size)
            assertEquals(DemoPortalFixture.DAY_DEC_08_UNANSWERED, pendingCheckIns.single().localDate)
            assertNull(pendingCheckIns.single().answer)
        }

        launchAppRoot()

        // Verify Stats tab shows 159/201 (79% rounded display for 79.10%) and every subject's numbers.
        waitForTab(context.getString(R.string.tab_stats)).performClick()
        waitForText("159/201 periods").assertIsDisplayed()
        composeRule.onNodeWithText("79%").assertIsDisplayed()
        composeRule.onNodeWithText("🟢 On track · You can skip 11 more").assertIsDisplayed()

        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_ML2,
            ratio = "45/46 periods",
            statusLine = expectedOnTrackStatus(skip = 14, twoPeriodSkip = 7),
        )
        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_OS,
            ratio = "29/33 periods",
            statusLine = expectedOnTrackStatus(skip = 5, twoPeriodSkip = null),
        )
        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_COMPUTER_VISION,
            ratio = "18/20 periods",
            statusLine = expectedOnTrackStatus(skip = 4, twoPeriodSkip = null),
        )
        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_GRAPH_THEORY,
            ratio = "18/22 periods",
            statusLine = expectedOnTrackStatus(skip = 2, twoPeriodSkip = null),
        )
        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_CN,
            ratio = "49/59 periods",
            statusLine = expectedOnTrackStatus(skip = 6, twoPeriodSkip = 3),
        )
        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_APTITUDE,
            ratio = "0/0 periods",
            statusLine = context.getString(R.string.stats_no_data_yet),
        )
        assertSubjectCard(
            name = DemoPortalFixture.SUBJECT_SPORTS,
            ratio = "0/21 periods",
            statusLine = expectedBehindStatus(need = 63, twoPeriodNeed = 32),
        )

        // Open History Calendar from Today: should open on December 2026 (fixture clock 2026-12-08).
        waitForTab(context.getString(R.string.tab_today)).performClick()
        waitForTag(TEST_TAG_TODAY_CALENDAR_BUTTON).performClick()
        waitForTag(TEST_TAG_CALENDAR_SCREEN).assertIsDisplayed()
        waitForText("December 2026").assertIsDisplayed()

        waitForTag(calendarDayCellTag(DemoPortalFixture.DAY_DEC_08_UNANSWERED))
            .assertContentDescriptionEquals("8 December, Not answered, Today")

        // Navigate back to October 2026 (Dec -> Nov -> Oct) and verify Thu 2026-10-01 RED.
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_PREV_MONTH).performClick()
        waitForText("November 2026").assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_PREV_MONTH).performClick()
        waitForText("October 2026").assertIsDisplayed()

        waitForTag(calendarDayCellTag(DemoPortalFixture.DAY_OCT_01_RED))
            .assertContentDescriptionEquals("1 October, Absent all classes")
        composeRule.onNodeWithTag(calendarDayCellTag(DemoPortalFixture.DAY_OCT_01_RED)).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForText("Thursday, 1 October 2026").assertIsDisplayed()
        waitForText(DemoPortalFixture.SUBJECT_GRAPH_THEORY).assertIsDisplayed()
        waitForText(DemoPortalFixture.SUBJECT_COMPUTER_VISION).assertIsDisplayed()
        waitForText(DemoPortalFixture.SUBJECT_SPORTS).assertIsDisplayed()
        val absentNodesInSheet =
            composeRule
                .onAllNodes(
                    hasText(context.getString(R.string.calendar_result_absent)) and
                        hasAnyAncestor(hasTestTag(TEST_TAG_CALENDAR_DAY_SHEET)),
                ).fetchSemanticsNodes()
        assertEquals(2, absentNodesInSheet.size)
        waitForText(context.getString(R.string.calendar_result_cancelled)).assertIsDisplayed()
        dismissCalendarDaySheet()

        // Navigate back to September 2026 -> verify Sep 8 GREEN, Sep 14 YELLOW, Sep 29 BLUE & CN Partial.
        composeRule.onNodeWithTag(TEST_TAG_CALENDAR_PREV_MONTH).performClick()
        waitForText("September 2026").assertIsDisplayed()

        waitForTag(calendarDayCellTag(DemoPortalFixture.DAY_SEP_08_GREEN))
            .assertContentDescriptionEquals("8 September, Attended all classes")
        composeRule
            .onNodeWithTag(calendarDayCellTag(DemoPortalFixture.HOLIDAY_SEP_14))
            .assertContentDescriptionEquals("14 September, Holiday")
        composeRule
            .onNodeWithTag(calendarDayCellTag(DemoPortalFixture.DAY_SEP_29_BLUE_CN_PARTIAL))
            .assertContentDescriptionEquals("29 September, Mixed or partial attendance")

        composeRule.onNodeWithTag(calendarDayCellTag(DemoPortalFixture.DAY_SEP_29_BLUE_CN_PARTIAL)).performClick()
        waitForTag(TEST_TAG_CALENDAR_DAY_SHEET).assertIsDisplayed()
        waitForText("Tuesday, 29 September 2026").assertIsDisplayed()
        waitForText(DemoPortalFixture.SUBJECT_CN).assertIsDisplayed()
        waitForText(context.getString(R.string.calendar_result_partial)).assertIsDisplayed()
        dismissCalendarDaySheet()
    }

    @Test
    fun settingsLoadDemoData_warnsAndReplacesExistingData() {
        runBlocking {
            onboardingStore.markSetupComplete()
            settingsRepository.updatePreferences(periodMinutes = 50, targetPercent = 75)
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, setupNextWeekday = 0)
            val semester = semesterRepository.getOrCreateCurrentSemester()
            subjectRepository.createSubject(
                semesterId = semester.id,
                rawName = "Old Subject",
                openingAttended = 1,
                openingTotal = 2,
            )
        }

        val demoSeeder =
            DemoDataSeeder(
                database = database,
                settingsRepository = settingsRepository,
                onboardingProgressStore = onboardingStore,
                notificationPreferencesStore = notificationPreferencesStore,
                backgroundWorkCanceller = {},
                notificationCanceller = {},
                alarmScheduler = {},
                realClock = fixtureClock,
            )
        val demoAction = DebugSettingsDemoAction(context = context, demoDataSeeder = demoSeeder)
        launchAppRoot(demoAction = demoAction)

        waitForTab(context.getString(R.string.tab_settings)).performClick()
        waitForTag(TEST_TAG_SETTINGS_LOAD_DEMO_DATA).performScrollTo().performClick()
        waitForText("This REPLACES all current", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_LOAD_DEMO_CONFIRM).performClick()

        waitForTab(context.getString(R.string.tab_stats)).performClick()
        waitForText("159/201 periods").assertIsDisplayed()
        composeRule.onNodeWithText("Old Subject").assertDoesNotExist()
    }

    private fun expectedOnTrackStatus(
        skip: Int,
        twoPeriodSkip: Int?,
    ): String {
        val prefix = context.getString(R.string.stats_status_on_track_prefix)
        val skipText = context.getString(R.string.stats_can_skip, skip)
        val twoPeriodText =
            if (twoPeriodSkip != null) {
                context.getString(R.string.stats_two_period_classes, twoPeriodSkip)
            } else {
                ""
            }
        return "$prefix \u00B7 $skipText$twoPeriodText"
    }

    private fun expectedBehindStatus(
        need: Int,
        twoPeriodNeed: Int?,
    ): String {
        val prefix = context.getString(R.string.stats_status_behind_prefix)
        val needText = context.getString(R.string.stats_attend_more, need)
        val twoPeriodText =
            if (twoPeriodNeed != null) {
                context.getString(R.string.stats_two_period_classes, twoPeriodNeed)
            } else {
                ""
            }
        return "$prefix \u00B7 $needText$twoPeriodText"
    }

    private fun assertSubjectCard(
        name: String,
        ratio: String,
        statusLine: String,
    ) {
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
        composeRule.onNodeWithText(name).assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(ratio))
        composeRule.onNodeWithText(ratio).assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(statusLine))
        composeRule.onNodeWithText(statusLine).assertIsDisplayed()
    }

    private fun dismissCalendarDaySheet() {
        Espresso.pressBack()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag(TEST_TAG_CALENDAR_DAY_SHEET).fetchSemanticsNodes().isEmpty()
        }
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

    private fun waitForText(
        text: String,
        substring: Boolean = false,
    ) = composeRule
        .also { rule ->
            rule.waitUntil(5_000) {
                rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
            }
        }.onNodeWithText(text, substring = substring)

    private fun launchAppRoot(demoAction: SettingsDemoAction? = null) {
        val rootViewModel = AppRootViewModel(onboardingStore, settingsRepository)
        val ensureCheckIns =
            EnsureCheckIns(
                clock = fixtureClock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )
        val answerCheckIn = AnswerCheckIn(fixtureClock, checkInRepository, holidayRepository)
        val changeAnswer = ChangeAnswer(fixtureClock, checkInRepository, holidayRepository)
        val undoLastAnswer = UndoLastAnswer(fixtureClock, checkInRepository)
        val markHoliday = MarkHoliday(fixtureClock, holidayRepository, {}, {})
        val removeHoliday = RemoveHoliday(fixtureClock, holidayRepository, ensureCheckIns, checkInRepository, {})
        val todayViewModel =
            TodayViewModel(
                clock = fixtureClock,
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
                notificationCanceller = {},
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
        val settingsViewModel =
            if (demoAction == null) {
                SettingsViewModel(settingsRepository)
            } else {
                SettingsViewModel(settingsRepository, demoAction)
            }
        val historyCalendarViewModel =
            HistoryCalendarViewModel(
                savedStateHandle = SavedStateHandle(),
                clock = fixtureClock,
                observeCalendarBounds = ObserveCalendarBounds(fixtureClock, semesterRepository),
                observeCalendarMonth =
                    ObserveCalendarMonth(
                        clock = fixtureClock,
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
                notificationCanceller = {},
            )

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
                )
            }
        }
    }
}
