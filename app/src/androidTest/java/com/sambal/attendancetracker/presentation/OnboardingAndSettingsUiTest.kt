package com.sambal.attendancetracker.presentation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sambal.attendancetracker.BuildConfig
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.OnboardingPreferencesStore
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.presentation.components.TEST_TAG_CUSTOM_PERIOD_INPUT
import com.sambal.attendancetracker.presentation.navigation.AppRootViewModel
import com.sambal.attendancetracker.presentation.navigation.AttendanceAppRoot
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.settings.SettingsViewModel
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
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
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OnboardingAndSettingsUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var database: AttendanceDatabase
    private lateinit var settingsRepository: SettingsRepositoryImpl
    private lateinit var semesterRepository: SemesterRepositoryImpl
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

        composeRule.onNodeWithText(context.getString(R.string.onboarding_continue)).performClick()

        composeRule.onNodeWithText(context.getString(R.string.period_chip_other)).performClick()
        composeRule.onNodeWithTag(TEST_TAG_CUSTOM_PERIOD_INPUT).performTextInput("40")
        composeRule.onNodeWithText(context.getString(R.string.onboarding_next)).performClick()

        val increaseDesc = context.getString(R.string.target_increase_cd)
        repeat(5) {
            composeRule.onNodeWithContentDescription(increaseDesc).performClick()
        }
        composeRule.onNodeWithText(context.getString(R.string.target_percent_value, 80)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_next)).performClick()

        composeRule.onNodeWithText(context.getString(R.string.onboarding_done_body)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_done_button)).performClick()

        composeRule.onNode(hasText(context.getString(R.string.tab_today)) and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_timetable)) and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_stats)) and isSelectable()).assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.today_empty_title)).assertIsDisplayed()

        composeRule.onNode(hasText(context.getString(R.string.tab_settings)) and isSelectable()).performClick()

        composeRule.onNodeWithText("40").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.target_percent_value, 80)).assertIsDisplayed()
        composeRule
            .onNodeWithText(context.getString(R.string.settings_app_version, BuildConfig.VERSION_NAME))
            .assertIsDisplayed()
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

    private fun launchAppRoot() {
        val rootViewModel = AppRootViewModel(progressStore)
        val onboardingViewModel =
            OnboardingViewModel(
                settingsRepository = settingsRepository,
                semesterRepository = semesterRepository,
                onboardingProgressStore = progressStore,
            )
        val settingsViewModel = SettingsViewModel(settingsRepository)

        composeRule.setContent {
            AttendanceTrackerTheme {
                AttendanceAppRoot(
                    rootViewModel = rootViewModel,
                    onboardingViewModelProvider = { _, _ -> onboardingViewModel },
                    settingsTabContent = { SettingsRoute(viewModel = settingsViewModel) },
                )
            }
        }
    }
}
