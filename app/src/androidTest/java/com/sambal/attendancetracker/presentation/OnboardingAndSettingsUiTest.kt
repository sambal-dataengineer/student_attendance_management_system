package com.sambal.attendancetracker.presentation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sambal.attendancetracker.BuildConfig
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.OnboardingPreferencesStore
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.presentation.components.TEST_TAG_CUSTOM_PERIOD_INPUT
import com.sambal.attendancetracker.presentation.navigation.AppRootViewModel
import com.sambal.attendancetracker.presentation.navigation.AttendanceAppRoot
import com.sambal.attendancetracker.presentation.notifications.NotificationPermissionScreen
import com.sambal.attendancetracker.presentation.notifications.TEST_TAG_NOTIFICATION_ALLOW_BUTTON
import com.sambal.attendancetracker.presentation.notifications.TEST_TAG_NOTIFICATION_NOT_NOW_BUTTON
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableViewModel
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.settings.ReliableRemindersScreen
import com.sambal.attendancetracker.presentation.settings.ReliableRemindersUiState
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.settings.SettingsViewModel
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_DELETE_DATA
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_EXPORT_DATA
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_HOLIDAYS
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_RELIABLE_REMINDERS
import com.sambal.attendancetracker.presentation.settings.TEST_TAG_SETTINGS_SEMESTER
import com.sambal.attendancetracker.presentation.stats.StatsRoute
import com.sambal.attendancetracker.presentation.stats.StatsViewModel
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import com.sambal.attendancetracker.presentation.timetable.TimetableRoute
import com.sambal.attendancetracker.presentation.timetable.TimetableViewModel
import com.sambal.attendancetracker.presentation.today.TEST_TAG_DISMISS_NOTIFICATIONS_BANNER
import com.sambal.attendancetracker.presentation.today.TEST_TAG_NOTIFICATIONS_OFF_BANNER
import com.sambal.attendancetracker.presentation.today.TodayRoute
import com.sambal.attendancetracker.presentation.today.TodayViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OnboardingAndSettingsUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var database: AttendanceDatabase
    private lateinit var settingsRepository: SettingsRepositoryImpl
    private lateinit var semesterRepository: SemesterRepositoryImpl
    private lateinit var subjectRepository: SubjectRepositoryImpl
    private lateinit var slotRepository: SlotRepositoryImpl
    private lateinit var dataStoreFile: File
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var progressStore: OnboardingPreferencesStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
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
            )
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreFile = File(context.cacheDir, "ui_test_${UUID.randomUUID()}.preferences_pb")
        dataStore =
            PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { dataStoreFile },
            )
        progressStore = OnboardingPreferencesStore(dataStore)
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        dataStoreFile.delete()
    }

    @Test
    fun periodScreen_outOfRangeCustomValue_showsErrorAndBlocksNext() {
        launchAppRoot()

        composeRule.onNodeWithText(context.getString(R.string.onboarding_continue)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.period_chip_other)).performClick()
        composeRule.onNodeWithTag(TEST_TAG_CUSTOM_PERIOD_INPUT).performTextInput("19")
        composeRule.onNodeWithText(context.getString(R.string.onboarding_next)).performClick()

        val expectedError =
            context.getString(
                R.string.period_error_range,
                AppSettings.MIN_PERIOD_MINUTES,
                AppSettings.MAX_PERIOD_MINUTES,
            )
        composeRule.onNodeWithText(expectedError).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_period_title)).assertIsDisplayed()
    }

    @Test
    fun onboardingFlow_completesAndShowsFourTabsAndSavedSettings() {
        launchAppRoot()

        waitForText(context.getString(R.string.onboarding_continue)).performClick()

        waitForText(context.getString(R.string.period_chip_other)).performClick()
        composeRule.onNodeWithTag(TEST_TAG_CUSTOM_PERIOD_INPUT).performTextInput("40")
        composeRule.onNodeWithText(context.getString(R.string.onboarding_next)).performClick()

        val increaseDesc = context.getString(R.string.target_increase_cd)
        waitForContentDescription(increaseDesc)
        repeat(5) {
            composeRule.onNodeWithContentDescription(increaseDesc).performClick()
        }
        composeRule.onNodeWithText(context.getString(R.string.target_percent_value, 80)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_next)).performClick()

        waitForText(context.getString(R.string.onboarding_done_body)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_done_button)).performClick()

        waitForText(context.getString(R.string.onboarding_rest_of_week_no_classes)).performClick()
        waitForText(context.getString(R.string.onboarding_looks_good)).performClick()
        waitForText(context.getString(R.string.onboarding_all_set_button)).performClick()

        waitForText(context.getString(R.string.today_empty_title)).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_today)) and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_timetable)) and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_stats)) and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).assertIsDisplayed()

        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).performClick()

        waitForText("40").assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.target_percent_value, 80))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_SEMESTER).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_HOLIDAYS).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_EXPORT_DATA).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_DELETE_DATA).performScrollTo().assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.settings_app_version, BuildConfig.VERSION_NAME))
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun waitForText(text: String) =
        composeRule
            .also { rule ->
                rule.waitUntil(5_000) {
                    rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
                }
            }.onNodeWithText(text)

    private fun waitForContentDescription(cd: String) {
        composeRule.waitUntil(5_000) {
            runCatching { composeRule.onNodeWithContentDescription(cd).fetchSemanticsNode() }.isSuccess
        }
    }

    @Test
    fun resumedOnboarding_startsAtStoredStepWithSavedSettings() {
        runBlocking {
            settingsRepository.updatePreferences(periodMinutes = 60, targetPercent = 82)
            progressStore.setCurrentStep(OnboardingStep.TARGET_PERCENT)
        }

        launchAppRoot()

        composeRule.onNodeWithText(context.getString(R.string.onboarding_target_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.target_percent_value, 82)).assertIsDisplayed()
    }

    @Test
    fun postOnboarding_whenNotificationsOff_showsPermissionScreen_todayBannerAndReliableReminders() {
        runBlocking {
            semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.IN_PROGRESS, AppTime.MONDAY)
            progressStore.markBasicsDone()
            progressStore.setCurrentStep(OnboardingStep.ALL_SET)
        }

        launchAppRoot(areNotificationsEnabled = { false })

        waitForText(context.getString(R.string.onboarding_all_set_button)).performClick()

        waitForText(context.getString(R.string.notification_permission_body)).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_NOTIFICATION_ALLOW_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_NOTIFICATION_NOT_NOW_BUTTON).performClick()

        waitForText(context.getString(R.string.today_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_NOTIFICATIONS_OFF_BANNER).assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_DISMISS_NOTIFICATIONS_BANNER).performClick()
        composeRule.onNodeWithTag(TEST_TAG_NOTIFICATIONS_OFF_BANNER).assertDoesNotExist()

        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).performClick()
        composeRule.onNodeWithTag(TEST_TAG_SETTINGS_RELIABLE_REMINDERS).performScrollTo().performClick()
        waitForText(context.getString(R.string.reliable_reminders_battery_title)).assertIsDisplayed()
    }

    private fun launchAppRoot(areNotificationsEnabled: () -> Boolean = { true }) {
        val fixedClock = Clock.fixed(Instant.parse("2026-12-07T06:00:00Z"), ZoneOffset.UTC)
        val rootViewModel = AppRootViewModel(progressStore, settingsRepository)
        val onboardingViewModel =
            OnboardingViewModel(
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                onboardingProgressStore = progressStore,
            )
        val timetableSetupViewModel =
            OnboardingTimetableViewModel(
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                onboardingProgressStore = progressStore,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                alarmScheduler = {},
            )
        val checkInRepository =
            CheckInRepositoryImpl(
                database = database,
                checkInDao = database.checkInDao(),
                attendanceEventDao = database.attendanceEventDao(),
            )
        val holidayRepository = HolidayRepositoryImpl(database, database.holidayDao())
        val ensureCheckIns =
            EnsureCheckIns(
                clock = fixedClock,
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                holidayRepository = holidayRepository,
                checkInRepository = checkInRepository,
            )
        val todayViewModel =
            TodayViewModel(
                clock = fixedClock,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
                checkInRepository = checkInRepository,
                holidayRepository = holidayRepository,
                settingsRepository = settingsRepository,
                ensureCheckIns = ensureCheckIns,
                answerCheckIn = AnswerCheckIn(fixedClock, checkInRepository, holidayRepository),
                undoLastAnswer = UndoLastAnswer(fixedClock, checkInRepository),
                markHoliday =
                    MarkHoliday(
                        clock = fixedClock,
                        holidayRepository = holidayRepository,
                        notificationCanceller = {},
                        alarmScheduler = {},
                    ),
                removeHoliday =
                    RemoveHoliday(
                        clock = fixedClock,
                        holidayRepository = holidayRepository,
                        ensureCheckIns = ensureCheckIns,
                        checkInRepository = checkInRepository,
                        alarmScheduler = {},
                    ),
                observePendingCheckIns = ObservePendingCheckIns(checkInRepository),
                notificationCanceller = {},
                alarmScheduler = {},
            )
        val timetableViewModel =
            TimetableViewModel(
                savedStateHandle = SavedStateHandle(),
                clock = fixedClock,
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

        composeRule.setContent {
            AttendanceTrackerTheme {
                AttendanceAppRoot(
                    areNotificationsEnabled = areNotificationsEnabled,
                    rootViewModel = rootViewModel,
                    onboardingViewModelProvider = { _, _ -> onboardingViewModel },
                    onboardingTimetableViewModelProvider = { _, _ -> timetableSetupViewModel },
                    todayTabContent = { openPending, openHistory, openCalendar ->
                        TodayRoute(
                            onOpenPending = openPending,
                            onOpenHistory = openHistory,
                            onOpenCalendar = openCalendar,
                            areNotificationsEnabled = areNotificationsEnabled,
                            viewModel = todayViewModel,
                        )
                    },
                    timetableTabContent = { add, edit ->
                        TimetableRoute(
                            onAddClass = add,
                            onEditClass = edit,
                            viewModel = timetableViewModel,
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
                            areNotificationsEnabled = areNotificationsEnabled,
                            viewModel = settingsViewModel,
                        )
                    },
                    notificationPermissionContent = { onFinished ->
                        NotificationPermissionScreen(
                            onAllow = onFinished,
                            onNotNow = onFinished,
                        )
                    },
                    reliableRemindersContent = { onBack ->
                        ReliableRemindersScreen(
                            state = ReliableRemindersUiState(),
                            onNavigateBack = onBack,
                            onOpenNotificationSettings = {},
                            onOpenExactAlarmSettings = {},
                            onOpenAppInfoSettings = {},
                            onOpenBatterySettings = {},
                        )
                    },
                )
            }
        }
    }
}
