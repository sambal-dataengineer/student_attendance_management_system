package com.sambal.attendancetracker.presentation.settings

import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.PeriodValidationResult
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.TargetValidationResult
import com.sambal.attendancetracker.domain.repository.SettingsRepository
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

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var settingsRepository: FakeSettingsRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        settingsRepository = FakeSettingsRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun init_loadsPresetAndCustomSettingsCorrectly() =
        runTest(testDispatcher) {
            settingsRepository.setInitial(AppSettings(periodMinutes = 40, targetPercent = 80))
            val customViewModel = SettingsViewModel(settingsRepository)
            advanceUntilIdle()

            val customState = customViewModel.uiState.value
            assertTrue(customState.isLoaded)
            assertTrue(customState.isOtherSelected)
            assertNull(customState.selectedPresetMinutes)
            assertEquals("40", customState.customPeriodInput)
            assertEquals(80, customState.targetPercent)

            settingsRepository.setInitial(AppSettings(periodMinutes = 55, targetPercent = 75))
            val presetViewModel = SettingsViewModel(settingsRepository)
            advanceUntilIdle()

            val presetState = presetViewModel.uiState.value
            assertFalse(presetState.isOtherSelected)
            assertEquals(55, presetState.selectedPresetMinutes)
            assertEquals(75, presetState.targetPercent)
        }

    @Test
    fun selectPreset_persistsImmediatelyAndEmitsSavedEvent() =
        runTest(testDispatcher) {
            val viewModel = SettingsViewModel(settingsRepository)
            advanceUntilIdle()

            viewModel.events.test {
                viewModel.onSelectPreset(60)
                assertEquals(SettingsEvent.Saved, awaitItem())
            }

            assertEquals(60, settingsRepository.current.periodMinutes)
            assertEquals(60, viewModel.uiState.value.savedPeriodMinutes)
            assertFalse(viewModel.uiState.value.isOtherSelected)
        }

    @Test
    fun customPeriodInput_invalidValuesShowErrorAndDoNotPersist() =
        runTest(testDispatcher) {
            val viewModel = SettingsViewModel(settingsRepository)
            advanceUntilIdle()

            viewModel.onSelectOther()
            viewModel.onCustomPeriodInputChange("19")
            assertEquals(PeriodValidationResult.OutOfRange(20, 180), viewModel.uiState.value.periodError)

            viewModel.onCustomPeriodInputChange("181")
            assertEquals(PeriodValidationResult.OutOfRange(20, 180), viewModel.uiState.value.periodError)

            viewModel.onCustomPeriodInputChange("abc")
            assertEquals(PeriodValidationResult.NotANumber, viewModel.uiState.value.periodError)

            viewModel.onCustomPeriodInputChange("")
            assertEquals(PeriodValidationResult.Empty, viewModel.uiState.value.periodError)

            assertEquals(0, settingsRepository.updateCallCount)
            assertEquals(AppSettings.DEFAULT_PERIOD_MINUTES, settingsRepository.current.periodMinutes)
        }

    @Test
    fun customPeriodInput_validValuePersistsAndEmitsSavedEvent() =
        runTest(testDispatcher) {
            val viewModel = SettingsViewModel(settingsRepository)
            advanceUntilIdle()

            viewModel.events.test {
                viewModel.onSelectOther()
                viewModel.onCustomPeriodInputChange("40")
                assertEquals(SettingsEvent.Saved, awaitItem())
            }

            assertNull(viewModel.uiState.value.periodError)
            assertEquals(40, settingsRepository.current.periodMinutes)
        }

    @Test
    fun targetPercentChange_commitsValidAndRejectsOutOfRange() =
        runTest(testDispatcher) {
            val viewModel = SettingsViewModel(settingsRepository)
            advanceUntilIdle()

            viewModel.onTargetPercentChange(0, commit = true)
            assertEquals(TargetValidationResult.OutOfRange(1, 99), viewModel.uiState.value.targetError)

            viewModel.onTargetPercentChange(100, commit = true)
            assertEquals(TargetValidationResult.OutOfRange(1, 99), viewModel.uiState.value.targetError)
            assertEquals(0, settingsRepository.updateCallCount)

            // Drag preview updates state without saving until committed.
            viewModel.onTargetPercentChange(85, commit = false)
            assertEquals(85, viewModel.uiState.value.targetPercent)
            assertEquals(0, settingsRepository.updateCallCount)

            viewModel.events.test {
                viewModel.onTargetPercentChange(85, commit = true)
                assertEquals(SettingsEvent.Saved, awaitItem())
            }
            assertEquals(85, settingsRepository.current.targetPercent)
        }

    @Test
    fun demoAction_noOpHidesUiAndDebugActionPromptsAndLoads() =
        runTest(testDispatcher) {
            val noOpVm = SettingsViewModel(settingsRepository)
            advanceUntilIdle()
            assertNull(noOpVm.uiState.value.demoActionText)
            noOpVm.onDemoActionClick()
            assertFalse(noOpVm.uiState.value.isDemoConfirmVisible)

            var loadCount = 0
            val fakeAction =
                object : SettingsDemoAction {
                    override val uiText =
                        DemoActionUiText(
                            title = "Load demo data",
                            subtitle = "Debug only",
                            dialogTitle = "Load demo data?",
                            dialogBody = "Replaces all current data.",
                            confirmLabel = "Load",
                            cancelLabel = "Cancel",
                            completedMessage = "Loaded demo data",
                        )

                    override suspend fun loadDemoData() {
                        loadCount++
                    }
                }
            val debugVm = SettingsViewModel(settingsRepository, fakeAction)
            advanceUntilIdle()
            assertEquals(
                "Load demo data",
                debugVm.uiState.value.demoActionText
                    ?.title,
            )

            debugVm.onDemoActionClick()
            assertTrue(debugVm.uiState.value.isDemoConfirmVisible)
            debugVm.onDismissDemoConfirm()
            assertFalse(debugVm.uiState.value.isDemoConfirmVisible)
            assertEquals(0, loadCount)

            debugVm.events.test {
                debugVm.onDemoActionClick()
                debugVm.onConfirmLoadDemoData()
                assertEquals(SettingsEvent.DemoLoaded("Loaded demo data"), awaitItem())
            }
            assertEquals(1, loadCount)
            assertFalse(debugVm.uiState.value.isDemoConfirmVisible)
            assertFalse(debugVm.uiState.value.isLoadingDemoData)
        }

    private class FakeSettingsRepository : SettingsRepository {
        private val flow = MutableStateFlow(AppSettings())
        var updateCallCount: Int = 0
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
            updateCallCount++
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
        ): AppSettings = flow.value

        override suspend fun clearAllData() {
            flow.value = AppSettings()
        }
    }
}
