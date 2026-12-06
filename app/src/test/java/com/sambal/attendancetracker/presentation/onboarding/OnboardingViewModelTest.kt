package com.sambal.attendancetracker.presentation.onboarding

import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.OnboardingProgress
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.PeriodValidationResult
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.TargetValidationResult
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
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
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var semesterRepository: SemesterRepository
    private lateinit var progressStore: FakeProgressStore

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        settingsRepository = FakeSettingsRepository()
        semesterRepository = mockk()
        coEvery { semesterRepository.getOrCreateCurrentSemester() } returns
            Semester(
                id = "sem-1",
                name = "Semester 1",
                startedOn = LocalDate.of(2026, 8, 1),
                endedOn = null,
                isCurrent = true,
                updatedAt = Instant.EPOCH,
            )
        progressStore = FakeProgressStore()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_restoresCustomPeriodAndTargetFromSavedSettings() =
        runTest(testDispatcher) {
            settingsRepository.setInitial(AppSettings(periodMinutes = 40, targetPercent = 80))

            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.isLoaded)
            assertTrue(state.isOtherSelected)
            assertNull(state.selectedPresetMinutes)
            assertEquals("40", state.customPeriodInput)
            assertEquals(80, state.targetPercent)
        }

    @Test
    fun welcomeContinue_updatesStepAndNavigatesToPeriodLength() =
        runTest(testDispatcher) {
            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            viewModel.navEvents.test {
                viewModel.onWelcomeContinue()
                assertEquals(OnboardingNavEvent.ToStep(OnboardingStep.PERIOD_LENGTH), awaitItem())
            }
            assertEquals(OnboardingStep.PERIOD_LENGTH, progressStore.current.currentStep)
        }

    @Test
    fun periodNext_invalidInputsShowErrorAndDoNotSaveOrNavigate() =
        runTest(testDispatcher) {
            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            viewModel.onSelectOther()
            viewModel.onPeriodNext()
            assertEquals(PeriodValidationResult.Empty, viewModel.uiState.value.periodError)

            viewModel.onCustomPeriodInputChange("19")
            viewModel.onPeriodNext()
            assertEquals(PeriodValidationResult.OutOfRange(20, 180), viewModel.uiState.value.periodError)

            viewModel.onCustomPeriodInputChange("181")
            viewModel.onPeriodNext()
            assertEquals(PeriodValidationResult.OutOfRange(20, 180), viewModel.uiState.value.periodError)

            viewModel.onCustomPeriodInputChange("abc")
            viewModel.onPeriodNext()
            assertEquals(PeriodValidationResult.NotANumber, viewModel.uiState.value.periodError)

            assertEquals(0, settingsRepository.updatePreferencesCallCount)
            assertEquals(OnboardingStep.WELCOME, progressStore.current.currentStep)
        }

    @Test
    fun periodNext_validCustomInputSavesAndAdvancesToTarget() =
        runTest(testDispatcher) {
            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            viewModel.onSelectOther()
            viewModel.onCustomPeriodInputChange("40")

            viewModel.navEvents.test {
                viewModel.onPeriodNext()
                assertEquals(OnboardingNavEvent.ToStep(OnboardingStep.TARGET_PERCENT), awaitItem())
            }

            assertEquals(40, settingsRepository.current.periodMinutes)
            assertEquals(OnboardingStep.TARGET_PERCENT, progressStore.current.currentStep)
        }

    @Test
    fun targetNext_invalidValuesShowErrorAndValidValueSavesAndAdvances() =
        runTest(testDispatcher) {
            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            viewModel.onTargetPercentChange(0)
            viewModel.onTargetNext()
            assertEquals(TargetValidationResult.OutOfRange(1, 99), viewModel.uiState.value.targetError)
            assertEquals(0, settingsRepository.updatePreferencesCallCount)

            viewModel.onTargetPercentChange(100)
            viewModel.onTargetNext()
            assertEquals(TargetValidationResult.OutOfRange(1, 99), viewModel.uiState.value.targetError)
            assertEquals(0, settingsRepository.updatePreferencesCallCount)

            viewModel.onTargetPercentChange(85)
            assertNull(viewModel.uiState.value.targetError)

            viewModel.navEvents.test {
                viewModel.onTargetNext()
                assertEquals(OnboardingNavEvent.ToStep(OnboardingStep.BASICS_DONE), awaitItem())
            }

            assertEquals(85, settingsRepository.current.targetPercent)
            assertEquals(OnboardingStep.BASICS_DONE, progressStore.current.currentStep)
        }

    @Test
    fun basicsDoneContinue_createsSemesterMarksBasicsDoneAndAdvancesToTimetableDay() =
        runTest(testDispatcher) {
            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            viewModel.navEvents.test {
                viewModel.onBasicsDoneContinue()
                assertEquals(OnboardingNavEvent.ToStep(OnboardingStep.TIMETABLE_DAY), awaitItem())
            }

            coVerify(exactly = 1) { semesterRepository.getOrCreateCurrentSemester() }
            assertTrue(progressStore.current.isBasicsDone)
            assertEquals(OnboardingStep.TIMETABLE_DAY, progressStore.current.currentStep)
            assertEquals(SetupState.IN_PROGRESS, settingsRepository.current.setupState)
            assertEquals(AppTime.MONDAY, settingsRepository.current.setupNextWeekday)
        }

    @Test
    fun stepBack_updatesStoredStepWhenNotOnFirstStep() =
        runTest(testDispatcher) {
            progressStore.setCurrentStep(OnboardingStep.TARGET_PERCENT)
            val viewModel = OnboardingViewModel(settingsRepository, semesterRepository, progressStore)
            advanceUntilIdle()

            viewModel.onStepBack(OnboardingStep.TARGET_PERCENT)
            advanceUntilIdle()
            assertEquals(OnboardingStep.PERIOD_LENGTH, progressStore.current.currentStep)

            viewModel.onStepBack(OnboardingStep.WELCOME)
            advanceUntilIdle()
            assertEquals(OnboardingStep.PERIOD_LENGTH, progressStore.current.currentStep)
            assertFalse(progressStore.current.isBasicsDone)
        }

    private class FakeSettingsRepository : SettingsRepository {
        private val flow = MutableStateFlow(AppSettings())
        var updatePreferencesCallCount: Int = 0
            private set

        val current: AppSettings
            get() = flow.value

        fun setInitial(settings: AppSettings) {
            flow.value = settings
        }

        override fun observeSettings(): Flow<AppSettings> = flow

        override suspend fun getSettings(): AppSettings = flow.value

        override suspend fun updatePreferences(
            periodMinutes: Int,
            targetPercent: Int,
        ): AppSettings {
            updatePreferencesCallCount++
            val updated =
                flow.value.copy(
                    periodMinutes = periodMinutes,
                    targetPercent = targetPercent,
                    updatedAt = Instant.now(),
                )
            flow.value = updated
            return updated
        }

        override suspend fun updateSetupProgress(
            setupState: SetupState,
            setupNextWeekday: Int,
        ): AppSettings {
            val updated =
                flow.value.copy(
                    setupState = setupState,
                    setupNextWeekday = setupNextWeekday,
                )
            flow.value = updated
            return updated
        }

        override suspend fun clearAllData() {
            flow.value = AppSettings()
        }
    }

    private class FakeProgressStore : OnboardingProgressStore {
        private val flow = MutableStateFlow(OnboardingProgress())

        val current: OnboardingProgress
            get() = flow.value

        override val progress: Flow<OnboardingProgress> = flow

        override suspend fun setCurrentStep(step: OnboardingStep) {
            flow.value = flow.value.copy(currentStep = step)
        }

        override suspend fun markBasicsDone() {
            flow.value =
                flow.value.copy(
                    currentStep = OnboardingStep.TIMETABLE_DAY,
                    isBasicsDone = true,
                )
        }

        override suspend fun markSetupComplete() {
            flow.value =
                OnboardingProgress(
                    currentStep = OnboardingStep.ALL_SET,
                    isBasicsDone = true,
                    isSetupComplete = true,
                )
        }

        override suspend fun reset() {
            flow.value = OnboardingProgress()
        }
    }
}
