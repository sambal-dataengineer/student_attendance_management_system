package com.sambal.attendancetracker.presentation.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.turbine.test
import com.sambal.attendancetracker.data.local.NotificationPreferencesStore
import com.sambal.attendancetracker.domain.export.CsvWriter
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.BuildAttendanceRecordsCsv
import com.sambal.attendancetracker.domain.usecase.BuildSubjectSummaryCsv
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.MarkHoliday
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.RemoveHoliday
import com.sambal.attendancetracker.domain.usecase.StartNewSemester
import com.sambal.attendancetracker.testfakes.FakeCheckInRepository
import com.sambal.attendancetracker.testfakes.FakeHolidayRepository
import com.sambal.attendancetracker.testfakes.FakeSemesterRepository
import com.sambal.attendancetracker.testfakes.FakeSettingsRepository
import com.sambal.attendancetracker.testfakes.FakeSlotRepository
import com.sambal.attendancetracker.testfakes.FakeSubjectRepository
import com.sambal.attendancetracker.testfakes.MutableClock
import com.sambal.attendancetracker.testfakes.testSubject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSubScreensViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var clock: MutableClock
    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var subjectRepository: FakeSubjectRepository
    private lateinit var slotRepository: FakeSlotRepository
    private lateinit var semesterRepository: FakeSemesterRepository
    private lateinit var checkInRepository: FakeCheckInRepository
    private lateinit var holidayRepository: FakeHolidayRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        clock = MutableClock(Instant.parse("2026-12-08T06:00:00Z"))
        settingsRepository = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
        subjectRepository = FakeSubjectRepository()
        slotRepository = FakeSlotRepository()
        semesterRepository =
            FakeSemesterRepository(
                subjectRepository = subjectRepository,
                slotRepository = slotRepository,
            )
        checkInRepository = FakeCheckInRepository(subjectRepository)
        holidayRepository = FakeHolidayRepository(checkInRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun holidaysViewModel_splitsUpcomingAndPast_andMarksAndRemoves() =
        runTest(testDispatcher) {
            val today = LocalDate.of(2026, 12, 8)
            holidayRepository.addHoliday(today.minusDays(2))
            holidayRepository.addHoliday(today.plusDays(5))

            val ensureCheckIns =
                EnsureCheckIns(
                    clock,
                    settingsRepository,
                    semesterRepository,
                    subjectRepository,
                    slotRepository,
                    holidayRepository,
                    checkInRepository,
                )
            val viewModel =
                HolidaysViewModel(
                    clock = clock,
                    holidayRepository = holidayRepository,
                    checkInRepository = checkInRepository,
                    markHoliday = MarkHoliday(clock, holidayRepository, {}, {}),
                    removeHoliday = RemoveHoliday(clock, holidayRepository, ensureCheckIns, checkInRepository) {},
                )
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                assertEquals(
                    listOf(today.plusDays(5)),
                    viewModel.uiState.value.upcomingHolidays
                        .map { it.holidayDate },
                )
                assertEquals(
                    listOf(today.minusDays(2)),
                    viewModel.uiState.value.pastHolidays
                        .map { it.holidayDate },
                )

                viewModel.onAddHolidayDate(today)
                advanceUntilIdle()
                assertEquals(HolidaysEvent.ShowMarked(today, alreadyMarked = false), awaitItem())
                assertEquals(
                    listOf(today, today.plusDays(5)),
                    viewModel.uiState.value.upcomingHolidays
                        .map { it.holidayDate },
                )

                viewModel.onRequestRemove(today)
                advanceUntilIdle()
                assertEquals(today, viewModel.uiState.value.confirmRemoveDate)
                viewModel.onConfirmRemove()
                advanceUntilIdle()
                assertEquals(HolidaysEvent.ShowRemoved(today), awaitItem())
                assertNull(viewModel.uiState.value.confirmRemoveDate)
                assertEquals(
                    listOf(today.plusDays(5)),
                    viewModel.uiState.value.upcomingHolidays
                        .map { it.holidayDate },
                )
                cancelAndIgnoreRemainingEvents()
            }
            job.cancel()
        }

    @Test
    fun holidaysViewModel_rejectsPastRemoval_andLocksTodayWhenAnswered() =
        runTest(testDispatcher) {
            val today = LocalDate.of(2026, 12, 8)
            holidayRepository.addHoliday(today.minusDays(2))

            val ensureCheckIns =
                EnsureCheckIns(
                    clock,
                    settingsRepository,
                    semesterRepository,
                    subjectRepository,
                    slotRepository,
                    holidayRepository,
                    checkInRepository,
                )
            val viewModel =
                HolidaysViewModel(
                    clock = clock,
                    holidayRepository = holidayRepository,
                    checkInRepository = checkInRepository,
                    markHoliday = MarkHoliday(clock, holidayRepository, {}, {}),
                    removeHoliday = RemoveHoliday(clock, holidayRepository, ensureCheckIns, checkInRepository) {},
                )
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                assertEquals(today, viewModel.uiState.value.minSelectableDate)

                viewModel.onRequestRemove(today.minusDays(2))
                advanceUntilIdle()
                assertEquals(HolidaysEvent.ShowLockedPast, awaitItem())
                assertNull(viewModel.uiState.value.confirmRemoveDate)

                checkInRepository.checkInsFlow.value =
                    listOf(
                        CheckIn(
                            id = "ci-today",
                            subjectId = "s1",
                            slotId = "sl-1",
                            localDate = today,
                            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                            weight = 1,
                            dueAt = today.atTime(9, 50).atZone(AppTime.ZONE_ID).toInstant(),
                            status = CheckInStatus.NOTIFIED,
                            answer = Answer.ATTENDED,
                            attendedPeriods = 1,
                            answeredAt = clock.instant(),
                            updatedAt = clock.instant(),
                        ),
                    )
                advanceUntilIdle()
                assertTrue(viewModel.uiState.value.todayHasAnswers)
                assertEquals(today.plusDays(1), viewModel.uiState.value.minSelectableDate)

                viewModel.onAddHolidayDate(today)
                advanceUntilIdle()
                assertEquals(HolidaysEvent.ShowLockedAnswered, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            job.cancel()
        }

    @Test
    fun exportDataViewModel_handlesCancelSuccessAndWriteFailure() =
        runTest(testDispatcher) {
            subjectRepository.flow.value = listOf(testSubject("s1", "Maths", 18, 22))
            val viewModel =
                ExportDataViewModel(
                    clock = clock,
                    buildAttendanceRecordsCsv =
                        BuildAttendanceRecordsCsv(
                            clock,
                            semesterRepository,
                            subjectRepository,
                            checkInRepository,
                        ),
                    buildSubjectSummaryCsv =
                        BuildSubjectSummaryCsv(
                            clock,
                            ObserveStats(
                                settingsRepository,
                                semesterRepository,
                                subjectRepository,
                                slotRepository,
                                checkInRepository,
                            ),
                        ),
                    ioDispatcher = testDispatcher,
                )

            viewModel.events.test {
                viewModel.onRequestExport(ExportKind.RECORDS)
                assertEquals(
                    ExportDataEvent.LaunchDocumentPicker(ExportKind.RECORDS, "attendance_records_2026-12-08.csv"),
                    awaitItem(),
                )
                viewModel.onDocumentPickerCancelled()
                expectNoEvents()

                viewModel.onRequestExport(ExportKind.SUMMARY)
                assertEquals(
                    ExportDataEvent.LaunchDocumentPicker(ExportKind.SUMMARY, "subject_summary_2026-12-08.csv"),
                    awaitItem(),
                )
                val out = ByteArrayOutputStream()
                viewModel.onDocumentSelected { content -> writeCsvToOutputStream(out, content) }
                advanceUntilIdle()
                assertEquals(ExportDataEvent.ShowSuccess("subject_summary_2026-12-08.csv"), awaitItem())
                assertTrue(out.toString(Charsets.UTF_8.name()).startsWith(CsvWriter.UTF8_BOM))

                viewModel.onRequestExport(ExportKind.RECORDS)
                awaitItem()
                viewModel.onDocumentSelected { throw IOException("Disk full") }
                advanceUntilIdle()
                assertEquals(ExportDataEvent.ShowError, awaitItem())
                assertFalse(viewModel.uiState.value.isExporting)
            }
        }

    @Test
    fun semesterViewModel_validatesNameAndCompletesTwoStepStart() =
        runTest(testDispatcher) {
            val viewModel =
                SemesterViewModel(
                    semesterRepository = semesterRepository,
                    startNewSemester = StartNewSemester(clock, semesterRepository, {}, {}),
                )
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

            viewModel.events.test {
                advanceUntilIdle()
                assertEquals(
                    "Semester 1",
                    viewModel.uiState.value.currentSemester
                        ?.name,
                )

                viewModel.onOpenNewSemesterDialog()
                advanceUntilIdle()
                assertTrue(viewModel.uiState.value.showNewSemesterDialog)
                assertEquals("Semester 2", viewModel.uiState.value.nameInput)

                viewModel.onNameInputChange("   ")
                viewModel.onContinueToConfirm()
                advanceUntilIdle()
                assertEquals(SemesterNameError.EMPTY, viewModel.uiState.value.nameError)

                viewModel.onNameInputChange("Spring 2027")
                viewModel.onCopyTimetableChange(false)
                viewModel.onContinueToConfirm()
                advanceUntilIdle()
                assertFalse(viewModel.uiState.value.showNewSemesterDialog)
                assertTrue(viewModel.uiState.value.showConfirmDialog)

                viewModel.onConfirmStartNewSemester()
                advanceUntilIdle()
                assertEquals(SemesterEvent.ShowStarted("Spring 2027"), awaitItem())
                assertEquals(
                    "Spring 2027",
                    viewModel.uiState.value.currentSemester
                        ?.name,
                )
                assertEquals(
                    listOf("Semester 1"),
                    viewModel.uiState.value.pastSemesters
                        .map { it.name },
                )
                cancelAndIgnoreRemainingEvents()
            }
            job.cancel()
        }

    @Test
    fun deleteDataViewModel_gatesConfirmOnExactDelete_andClearsEverything() =
        runTest(testDispatcher) {
            val dataStore = InMemoryPreferencesDataStore()
            val notifPrefs = NotificationPreferencesStore(dataStore)
            notifPrefs.markNotificationPermissionPrompted()

            var onboardingReset = false
            val onboardingStore =
                object : OnboardingProgressStore {
                    private val flow =
                        MutableStateFlow(
                            com.sambal.attendancetracker.domain.model.OnboardingProgress(
                                currentStep = OnboardingStep.ALL_SET,
                                isBasicsDone = true,
                                isSetupComplete = true,
                            ),
                        )
                    override val progress: Flow<com.sambal.attendancetracker.domain.model.OnboardingProgress> = flow

                    override suspend fun setCurrentStep(step: OnboardingStep) = Unit

                    override suspend fun markBasicsDone() = Unit

                    override suspend fun markSetupComplete() = Unit

                    override suspend fun reset() {
                        onboardingReset = true
                        flow.value =
                            com.sambal.attendancetracker.domain.model
                                .OnboardingProgress()
                    }
                }

            var workCancelled = false
            var notificationsCancelledAll = false
            var alarmRescheduled = false

            val viewModel =
                DeleteDataViewModel(
                    settingsRepository = settingsRepository,
                    semesterRepository = semesterRepository,
                    onboardingProgressStore = onboardingStore,
                    notificationPreferencesStore = notifPrefs,
                    backgroundWorkCanceller = { workCancelled = true },
                    notificationCanceller =
                        object : CheckInNotificationCanceller {
                            override fun cancelForCheckIn(checkInId: String) = Unit

                            override fun cancelAll() {
                                notificationsCancelledAll = true
                            }
                        },
                    alarmScheduler = { alarmRescheduled = true },
                )

            viewModel.onConfirmationInputChange("delete")
            assertFalse(viewModel.uiState.value.isConfirmEnabled)

            viewModel.onConfirmationInputChange("DELETE123456")
            assertEquals("DELETE1234", viewModel.uiState.value.confirmationInput)
            assertFalse(viewModel.uiState.value.isConfirmEnabled)

            viewModel.onConfirmationInputChange("DELETE")
            assertTrue(viewModel.uiState.value.isConfirmEnabled)

            viewModel.events.test {
                viewModel.onConfirmDeleteAll()
                advanceUntilIdle()
                assertEquals(DeleteDataEvent.DeletedResetToOnboarding, awaitItem())
            }

            assertTrue(workCancelled)
            assertTrue(notificationsCancelledAll)
            assertTrue(onboardingReset)
            assertTrue(alarmRescheduled)
            assertFalse(notifPrefs.hasPromptedNotificationPermission.first())
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.getSettings().setupState)
        }
}

private class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val mutex = Mutex()
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        mutex.withLock {
            val updated = transform(state.value)
            state.value = updated
            updated
        }
}
