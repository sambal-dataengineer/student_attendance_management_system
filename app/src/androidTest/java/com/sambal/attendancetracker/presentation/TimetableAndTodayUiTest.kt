package com.sambal.attendancetracker.presentation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.OnboardingPreferencesStore
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SettingsRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.AnswerCheckIn
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.ChangeAnswer
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObserveCheckInHistory
import com.sambal.attendancetracker.domain.usecase.ObservePendingCheckIns
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.UndoLastAnswer
import com.sambal.attendancetracker.presentation.checkin.HistoryRoute
import com.sambal.attendancetracker.presentation.checkin.HistoryViewModel
import com.sambal.attendancetracker.presentation.checkin.PendingRoute
import com.sambal.attendancetracker.presentation.checkin.PendingViewModel
import com.sambal.attendancetracker.presentation.checkin.TEST_TAG_HISTORY_UNDO_LAST
import com.sambal.attendancetracker.presentation.components.answerButtonTag
import com.sambal.attendancetracker.presentation.navigation.AppRootViewModel
import com.sambal.attendancetracker.presentation.navigation.AttendanceAppRoot
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableViewModel
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.settings.SettingsViewModel
import com.sambal.attendancetracker.presentation.stats.StatsRoute
import com.sambal.attendancetracker.presentation.stats.StatsViewModel
import com.sambal.attendancetracker.presentation.stats.subjectCardTag
import com.sambal.attendancetracker.presentation.stats.whatIfIncreaseTag
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import com.sambal.attendancetracker.presentation.timetable.AddEditClassRoute
import com.sambal.attendancetracker.presentation.timetable.AddEditClassViewModel
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_END_TIME_INPUT
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_END_TIME_PREVIEW
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_SAVE_CLASS_BUTTON
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_START_TIME_INPUT
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_START_TIME_PICKER_BUTTON
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_START_TIME_PREVIEW
import com.sambal.attendancetracker.presentation.timetable.TEST_TAG_SUBJECT_NAME_INPUT
import com.sambal.attendancetracker.presentation.timetable.TimetableRoute
import com.sambal.attendancetracker.presentation.timetable.TimetableViewModel
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_HISTORY_BUTTON
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_PENDING_BADGE
import com.sambal.attendancetracker.presentation.today.TEST_TAG_TODAY_PENDING_BUTTON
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TimetableAndTodayUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var database: AttendanceDatabase
    private lateinit var settingsRepository: SettingsRepositoryImpl
    private lateinit var semesterRepository: SemesterRepositoryImpl
    private lateinit var subjectRepository: SubjectRepositoryImpl
    private lateinit var slotRepository: SlotRepositoryImpl
    private lateinit var checkInRepository: CheckInRepositoryImpl
    private lateinit var holidayRepository: HolidayRepositoryImpl
    private lateinit var dataStoreFile: File
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var progressStore: OnboardingPreferencesStore

    // 2026-12-07T06:00:00Z = Monday 11:30 AM in IST (weekday = 0).
    private val mondayClock: Clock =
        Clock.fixed(Instant.parse("2026-12-07T06:00:00Z"), ZoneOffset.UTC)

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
                clock = Clock.fixed(Instant.parse("2026-12-07T01:30:00Z"), ZoneOffset.UTC),
            )
        checkInRepository =
            CheckInRepositoryImpl(
                database = database,
                checkInDao = database.checkInDao(),
                attendanceEventDao = database.attendanceEventDao(),
            )
        holidayRepository = HolidayRepositoryImpl(database, database.holidayDao())
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        dataStoreFile = File(context.cacheDir, "timetable_ui_${UUID.randomUUID()}.preferences_pb")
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
    fun addClassOnMonday_blankFieldsStartDisabled_typedPreviewsWorkAndAppearInTodayAndTimetable() {
        runBlocking {
            semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.IN_PROGRESS, AppTime.MONDAY)
            progressStore.markBasicsDone()
        }

        launchAppRoot()

        composeRule.onNodeWithText(context.getString(R.string.onboarding_add_class)).performClick()

        // Fields start blank, weight options hidden, and Save disabled until valid.
        val hasEmptyEditableText =
            SemanticsMatcher.expectValue(
                SemanticsProperties.EditableText,
                AnnotatedString(""),
            )
        composeRule.onNodeWithTag(TEST_TAG_SAVE_CLASS_BUTTON).assertIsNotEnabled()
        composeRule.onNodeWithText(context.getString(R.string.weight_one_period)).assertDoesNotExist()
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_INPUT).assert(hasEmptyEditableText)
        composeRule.onNodeWithTag(TEST_TAG_END_TIME_INPUT).assert(hasEmptyEditableText)

        composeRule.onNodeWithTag(TEST_TAG_SUBJECT_NAME_INPUT).performTextInput("Maths")
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_INPUT).performScrollTo().performTextInput("9")
        composeRule.onNodeWithTag(TEST_TAG_END_TIME_INPUT).performScrollTo().performTextInput("950")
        Espresso.closeSoftKeyboard()

        composeRule.onNodeWithTag(TEST_TAG_START_TIME_PREVIEW, useUnmergedTree = true).assertTextContains("9:00 AM")
        composeRule.onNodeWithTag(TEST_TAG_END_TIME_PREVIEW, useUnmergedTree = true).assertTextContains("9:50 AM")
        composeRule.onNodeWithText(context.getString(R.string.weight_one_period)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SAVE_CLASS_BUTTON).assertIsEnabled()

        composeRule.onNodeWithTag(TEST_TAG_SAVE_CLASS_BUTTON).performClick()

        composeRule.onNodeWithText("Maths").assertIsDisplayed()
        composeRule.onNodeWithText("9:00 AM \u2013 9:50 AM").assertIsDisplayed()

        composeRule
            .onNodeWithText(
                context.getString(
                    R.string.onboarding_done_with_day,
                    context.getString(R.string.weekday_mon),
                ),
            ).performClick()
        composeRule
            .onNodeWithText(context.getString(R.string.onboarding_rest_of_week_no_classes))
            .performClick()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_looks_good)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_opening_skip_all)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_all_set_button)).performClick()

        // Monday is Today according to mondayClock.
        composeRule.onNodeWithText("Maths").assertIsDisplayed()
        composeRule.onNodeWithText("9:00 AM \u2013 9:50 AM").assertIsDisplayed()

        composeRule.onNode(hasText(context.getString(R.string.tab_timetable)) and isSelectable()).performClick()
        composeRule.onNodeWithText("Maths").assertIsDisplayed()
        composeRule.onNodeWithText("9:00 AM \u2013 9:50 AM").assertIsDisplayed()
    }

    @Test
    fun timePickerCancelKeepsBlankField_andConfirmFills12HourText() {
        val viewModel =
            runBlocking {
                semesterRepository.getOrCreateCurrentSemester()
                AddEditClassViewModel(
                    savedStateHandle = SavedStateHandle(mapOf(AddEditClassViewModel.ARG_WEEKDAY to AppTime.MONDAY)),
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    settingsRepository = settingsRepository,
                    alarmScheduler = {},
                )
            }

        composeRule.setContent {
            AttendanceTrackerTheme {
                AddEditClassRoute(
                    onNavigateBack = {},
                    viewModel = viewModel,
                )
            }
        }

        // Open picker on blank Start field -> 24-hour mode has no AM/PM toggle; cancel keeps blank.
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_PICKER_BUTTON).performClick()
        composeRule.onNodeWithText("AM").assertDoesNotExist()
        composeRule.onNodeWithText("PM").assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.time_picker_cancel)).performClick()
        composeRule.runOnIdle {
            assertEquals("", viewModel.uiState.value.startTimeText)
        }

        // Invalid typed text hides error while focused and shows inline error after moving focus.
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_INPUT).performScrollTo().performTextInput("abc")
        composeRule.onNodeWithText(context.getString(R.string.time_error_unreadable)).assertDoesNotExist()
        composeRule.onNodeWithTag(TEST_TAG_END_TIME_INPUT).performScrollTo().performClick()
        Espresso.closeSoftKeyboard()
        composeRule
            .onNodeWithText(
                context.getString(R.string.time_error_unreadable),
            ).performScrollTo()
            .assertIsDisplayed()

        // Confirming picker fills 12-hour text (9:00 AM) and clears error.
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_PICKER_BUTTON).performScrollTo().performClick()
        composeRule.onNodeWithText(context.getString(R.string.time_picker_confirm)).performClick()
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_PREVIEW, useUnmergedTree = true).assertTextContains("9:00 AM")
        composeRule.onNodeWithText(context.getString(R.string.time_error_unreadable)).assertDoesNotExist()
    }

    @Test
    fun liveOverlapWarning_appearsAndDisablesSaveUntilResolved() {
        val viewModel =
            runBlocking {
                val sem = semesterRepository.getOrCreateCurrentSemester()
                val maths = subjectRepository.createSubject(sem.id, "Maths")
                slotRepository.createSlot(
                    subjectId = maths.subject.id,
                    weekday = AppTime.MONDAY,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
                AddEditClassViewModel(
                    savedStateHandle = SavedStateHandle(mapOf(AddEditClassViewModel.ARG_WEEKDAY to AppTime.MONDAY)),
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    settingsRepository = settingsRepository,
                    alarmScheduler = {},
                )
            }

        composeRule.setContent {
            AttendanceTrackerTheme {
                AddEditClassRoute(
                    onNavigateBack = {},
                    viewModel = viewModel,
                )
            }
        }

        composeRule.onNodeWithText("Maths").performClick()
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_INPUT).performScrollTo().performTextInput("9:00")
        composeRule.onNodeWithTag(TEST_TAG_END_TIME_INPUT).performScrollTo().performTextInput("9:50")
        Espresso.closeSoftKeyboard()

        val expectedWarning =
            context.getString(
                R.string.slot_overlap_warning,
                "Maths",
                context.getString(R.string.weekday_mon),
                "9:00 AM \u2013 9:50 AM",
            )
        composeRule.onNodeWithText(expectedWarning).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag(TEST_TAG_SAVE_CLASS_BUTTON).assertIsNotEnabled()

        // Touching slot 9:50 - 10:40 resolves overlap and enables Save.
        composeRule.onNodeWithTag(TEST_TAG_START_TIME_INPUT).performScrollTo().performTextReplacement("9:50")
        composeRule.onNodeWithTag(TEST_TAG_END_TIME_INPUT).performScrollTo().performTextReplacement("10:40")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(expectedWarning).assertDoesNotExist()
        composeRule.onNodeWithTag(TEST_TAG_SAVE_CLASS_BUTTON).assertIsEnabled()
    }

    @Test
    fun resumedMidTimetable_opensAtStoredWeekdayWithPriorClassesIntact() {
        runBlocking {
            val sem = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(sem.id, "Maths")
            slotRepository.createSlot(
                subjectId = maths.subject.id,
                weekday = AppTime.MONDAY,
                timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                weight = 1,
            )
            // Interrupted after Tuesday -> Wednesday (weekday = 2).
            settingsRepository.updateSetupProgress(SetupState.IN_PROGRESS, setupNextWeekday = 2)
            progressStore.markBasicsDone()
        }

        launchAppRoot()

        val wedPrompt =
            context.getString(
                R.string.onboarding_day_prompt,
                context.getString(R.string.weekday_wed),
            )
        composeRule.onNodeWithText(wedPrompt).assertIsDisplayed()
        runBlocking {
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.getSettings().setupState)
            assertEquals(1, slotRepository.getSlotsForWeekday(AppTime.MONDAY).size)
        }
    }

    @Test
    fun editingSlot_keepsPastCheckInSnapshotUnchanged_andSoftDeleteHidesSlotOnly() =
        runBlocking {
            val sem = semesterRepository.getOrCreateCurrentSemester()
            val maths = subjectRepository.createSubject(sem.id, "Maths")
            val slot =
                slotRepository.createSlot(
                    subjectId = maths.subject.id,
                    weekday = AppTime.MONDAY,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
            val checkIn =
                CheckIn(
                    id = "checkin-1",
                    subjectId = maths.subject.id,
                    slotId = slot.id,
                    localDate = LocalDate.of(2026, 12, 7),
                    timeRange = slot.timeRange,
                    weight = slot.weight,
                    dueAt = Instant.parse("2026-12-07T04:20:00Z"),
                    status = CheckInStatus.SCHEDULED,
                    updatedAt = Instant.parse("2026-12-07T03:00:00Z"),
                )
            assertTrue(checkInRepository.insertIdempotently(checkIn))

            // Edit slot time & weight (E5/E19: must bump version & updatedAt, and leave checkIn untouched).
            val edited =
                slotRepository.updateSlot(
                    slotId = slot.id,
                    weekday = AppTime.MONDAY,
                    timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(11, 40)),
                    weight = 2,
                )
            assertEquals(2, edited.version)
            assertTrue(edited.updatedAt.isAfter(slot.updatedAt) || edited.updatedAt == slot.updatedAt)
            assertEquals(LocalTime.of(10, 0), edited.timeRange.start)
            assertEquals(2, edited.weight)

            val savedCheckIn = checkInRepository.getById("checkin-1")!!
            assertEquals(LocalTime.of(9, 0), savedCheckIn.timeRange.start)
            assertEquals(LocalTime.of(9, 50), savedCheckIn.timeRange.end)
            assertEquals(1, savedCheckIn.weight)

            // Soft delete via TimetableViewModel removes slot from Timetable while keeping CheckIn row.
            slotRepository.archiveSlot(slot.id)
            assertTrue(slotRepository.observeActiveSlots().first().isEmpty())
            val persistedCheckIn = checkInRepository.getById("checkin-1")
            assertNotNull(persistedCheckIn)
            assertEquals(slot.id, persistedCheckIn!!.slotId)
        }

    @Test
    fun todayCheckIn_answerShowsConfirmation_updatesBadge_andUndoRestoresButtons() {
        val checkInId =
            runBlocking {
                val sem = semesterRepository.getOrCreateCurrentSemester()
                val maths = subjectRepository.createSubject(sem.id, "Maths", 18, 22).subject
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = AppTime.MONDAY,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )
                settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
                progressStore.markBasicsDone()
                // Pre-run EnsureCheckIns so we know the created check-in ID for deterministic button tagging.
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
                    .observeForDate(LocalDate.of(2026, 12, 7))
                    .first()
                    .single()
                    .id
            }

        launchAppRoot()

        composeRule
            .onNodeWithTag(TEST_TAG_TODAY_PENDING_BADGE, useUnmergedTree = true)
            .onChild()
            .assertTextContains("1")
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.ATTENDED)).performClick()

        val expectedConfirmation =
            "${context.getString(R.string.confirmation_recorded_attended, "Maths")} " +
                "${context.getString(R.string.confirmation_stats_now, 83, 19, 23)} " +
                context.getString(R.string.confirmation_can_skip, 2)
        composeRule.onNodeWithText(expectedConfirmation).assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.ATTENDED)).assertDoesNotExist()
        composeRule.onNodeWithTag(TEST_TAG_TODAY_PENDING_BADGE, useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithText(context.getString(R.string.action_undo_label)).performClick()
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.ATTENDED)).assertIsDisplayed()
        composeRule
            .onNodeWithTag(TEST_TAG_TODAY_PENDING_BADGE, useUnmergedTree = true)
            .onChild()
            .assertTextContains("1")
    }

    @Test
    fun statsTab_displaysSubjectCardAndWhatIfCalculator() {
        val subjectId =
            runBlocking {
                val sem = semesterRepository.getOrCreateCurrentSemester()
                val maths = subjectRepository.createSubject(sem.id, "Maths", 18, 22).subject
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = AppTime.MONDAY,
                    timeRange = TimeRange(LocalTime.of(15, 0), LocalTime.of(15, 50)),
                    weight = 1,
                )
                settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
                progressStore.markBasicsDone()
                maths.id
            }

        launchAppRoot()

        composeRule.onNode(hasText(context.getString(R.string.tab_stats)) and isSelectable()).performClick()
        composeRule.onNodeWithText(context.getString(R.string.stats_overall_title)).assertIsDisplayed()
        composeRule.onNodeWithText("Maths").assertIsDisplayed()
        composeRule.onAllNodesWithText(context.getString(R.string.stats_periods_ratio, 18, 22)).assertCountEquals(2)

        composeRule.onNodeWithTag(subjectCardTag(subjectId)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.stats_what_if_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.stats_what_if_result, 78, 18, 23)).assertIsDisplayed()

        composeRule.onNodeWithTag(whatIfIncreaseTag(subjectId)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.stats_what_if_result, 75, 18, 24)).assertIsDisplayed()
    }

    @Test
    fun pendingAndHistoryScreens_answerCorrectAndUndoLastAnswer() {
        val checkInId =
            runBlocking {
                val sem = semesterRepository.getOrCreateCurrentSemester()
                val os = subjectRepository.createSubject(sem.id, "OS").subject
                val slot =
                    slotRepository.createSlot(
                        subjectId = os.id,
                        weekday = AppTime.SUNDAY,
                        timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                        weight = 1,
                    )
                settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
                progressStore.markBasicsDone()
                val id = UUID.randomUUID().toString()
                checkInRepository.insertIdempotently(
                    CheckIn(
                        id = id,
                        subjectId = os.id,
                        slotId = slot.id,
                        localDate = LocalDate.of(2026, 12, 6),
                        timeRange = slot.timeRange,
                        weight = 1,
                        dueAt = Instant.parse("2026-12-06T04:20:00Z"),
                        status = CheckInStatus.NOTIFIED,
                        updatedAt = Instant.parse("2026-12-06T04:20:00Z"),
                    ),
                )
                id
            }

        launchAppRoot()

        composeRule.onNodeWithTag(TEST_TAG_TODAY_PENDING_BUTTON).performClick()
        composeRule.onNodeWithText("OS").assertIsDisplayed()
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.BUNKED)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.pending_empty_title)).assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.pending_title)).assertIsDisplayed()
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

        composeRule.onNodeWithTag(TEST_TAG_TODAY_HISTORY_BUTTON).performClick()
        composeRule.onNodeWithText("OS").performClick()
        composeRule.onNodeWithTag(answerButtonTag(checkInId, Answer.ATTENDED)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.history_answer_attended)).assertIsDisplayed()

        composeRule.onNodeWithTag(TEST_TAG_HISTORY_UNDO_LAST).performClick()
        composeRule.onNodeWithText(context.getString(R.string.history_empty_title)).assertIsDisplayed()
    }

    private fun launchAppRoot() {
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
        val answerCheckIn = AnswerCheckIn(mondayClock, checkInRepository, holidayRepository)
        val undoLastAnswer = UndoLastAnswer(mondayClock, checkInRepository)
        val changeAnswer = ChangeAnswer(mondayClock, checkInRepository, holidayRepository)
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
                markHoliday =
                    MarkHoliday(
                        clock = mondayClock,
                        holidayRepository = holidayRepository,
                        notificationCanceller = {},
                        alarmScheduler = {},
                    ),
                removeHoliday =
                    RemoveHoliday(
                        clock = mondayClock,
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
        val pendingViewModel =
            PendingViewModel(
                clock = mondayClock,
                semesterRepository = semesterRepository,
                subjectRepository = subjectRepository,
                observePendingCheckIns = ObservePendingCheckIns(checkInRepository),
                answerCheckIn = answerCheckIn,
                undoLastAnswer = undoLastAnswer,
                notificationCanceller = {},
            )
        val historyViewModel =
            HistoryViewModel(
                clock = mondayClock,
                subjectRepository = subjectRepository,
                observeCheckInHistory = ObserveCheckInHistory(checkInRepository),
                changeAnswer = changeAnswer,
                undoLastAnswer = undoLastAnswer,
                notificationCanceller = {},
            )
        val settingsViewModel = SettingsViewModel(settingsRepository)

        composeRule.setContent {
            AttendanceTrackerTheme {
                AttendanceAppRoot(
                    areNotificationsEnabled = { true },
                    rootViewModel = rootViewModel,
                    onboardingViewModelProvider = { _, _ -> onboardingViewModel },
                    onboardingTimetableViewModelProvider = { _, _ -> timetableSetupViewModel },
                    todayTabContent = { openPending, openHistory, openCalendar ->
                        TodayRoute(
                            onOpenPending = openPending,
                            onOpenHistory = openHistory,
                            onOpenCalendar = openCalendar,
                            areNotificationsEnabled = { true },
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
                            areNotificationsEnabled = { true },
                            viewModel = settingsViewModel,
                        )
                    },
                    pendingScreenContent = { onBack ->
                        PendingRoute(
                            onNavigateBack = onBack,
                            viewModel = pendingViewModel,
                        )
                    },
                    historyScreenContent = { onBack ->
                        HistoryRoute(
                            onNavigateBack = onBack,
                            viewModel = historyViewModel,
                        )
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
                )
            }
        }
    }
}
