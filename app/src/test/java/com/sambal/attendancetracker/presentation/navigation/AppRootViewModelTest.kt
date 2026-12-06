package com.sambal.attendancetracker.presentation.navigation

import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.OnboardingProgress
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppRootViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun freshStore_startsAtWelcomeOnboarding() =
        runTest(testDispatcher) {
            val store = FakeOnboardingProgressStore(OnboardingProgress())
            val settingsRepo = FakeSettingsRepository(AppSettings(setupState = SetupState.IN_PROGRESS))
            val viewModel = AppRootViewModel(store, settingsRepo)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                assertEquals(
                    AppRootUiState.Ready(
                        startAtMainShell = false,
                        initialStep = OnboardingStep.WELCOME,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun interruptedOnboarding_resumesAtSavedStep() =
        runTest(testDispatcher) {
            val store =
                FakeOnboardingProgressStore(
                    OnboardingProgress(
                        currentStep = OnboardingStep.TARGET_PERCENT,
                        isBasicsDone = false,
                    ),
                )
            val settingsRepo = FakeSettingsRepository(AppSettings(setupState = SetupState.IN_PROGRESS))
            val viewModel = AppRootViewModel(store, settingsRepo)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                assertEquals(
                    AppRootUiState.Ready(
                        startAtMainShell = false,
                        initialStep = OnboardingStep.TARGET_PERCENT,
                    ),
                    awaitItem(),
                )

                // Subsequent step changes must not recreate the root graph mid-flow.
                store.setCurrentStep(OnboardingStep.BASICS_DONE)
                expectNoEvents()
            }
        }

    @Test
    fun basicsDoneWithIncompleteSetup_startsAtTimetableDay() =
        runTest(testDispatcher) {
            val store =
                FakeOnboardingProgressStore(
                    OnboardingProgress(
                        currentStep = OnboardingStep.BASICS_DONE,
                        isBasicsDone = true,
                        isSetupComplete = false,
                    ),
                )
            val settingsRepo = FakeSettingsRepository(AppSettings(setupState = SetupState.IN_PROGRESS))
            val viewModel = AppRootViewModel(store, settingsRepo)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                assertEquals(
                    AppRootUiState.Ready(
                        startAtMainShell = false,
                        initialStep = OnboardingStep.TIMETABLE_DAY,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun resumedMidTimetable_startsAtStoredStepWithoutMainShell() =
        runTest(testDispatcher) {
            val store =
                FakeOnboardingProgressStore(
                    OnboardingProgress(
                        currentStep = OnboardingStep.OPENING_COUNTS,
                        isBasicsDone = true,
                        isSetupComplete = false,
                    ),
                )
            val settingsRepo = FakeSettingsRepository(AppSettings(setupState = SetupState.IN_PROGRESS))
            val viewModel = AppRootViewModel(store, settingsRepo)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                assertEquals(
                    AppRootUiState.Ready(
                        startAtMainShell = false,
                        initialStep = OnboardingStep.OPENING_COUNTS,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun activeSetup_startsAtMainShell() =
        runTest(testDispatcher) {
            val store =
                FakeOnboardingProgressStore(
                    OnboardingProgress(
                        currentStep = OnboardingStep.ALL_SET,
                        isBasicsDone = true,
                        isSetupComplete = true,
                    ),
                )
            val settingsRepo = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
            val viewModel = AppRootViewModel(store, settingsRepo)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                assertEquals(
                    AppRootUiState.Ready(
                        startAtMainShell = true,
                        initialStep = OnboardingStep.ALL_SET,
                    ),
                    awaitItem(),
                )
            }
        }

    @Test
    fun resetToOnboarding_incrementsSessionAndResetsToWelcome() =
        runTest(testDispatcher) {
            val store =
                FakeOnboardingProgressStore(
                    OnboardingProgress(
                        currentStep = OnboardingStep.ALL_SET,
                        isBasicsDone = true,
                        isSetupComplete = true,
                    ),
                )
            val settingsRepo = FakeSettingsRepository(AppSettings(setupState = SetupState.ACTIVE))
            val viewModel = AppRootViewModel(store, settingsRepo)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                val first = awaitItem() as AppRootUiState.Ready
                assertEquals(true, first.startAtMainShell)
                assertEquals(0, first.sessionId)

                viewModel.resetToOnboarding()
                val reset = awaitItem() as AppRootUiState.Ready
                assertEquals(false, reset.startAtMainShell)
                assertEquals(OnboardingStep.WELCOME, reset.initialStep)
                assertEquals(1, reset.sessionId)
            }
        }

    private class FakeOnboardingProgressStore(
        initial: OnboardingProgress,
    ) : OnboardingProgressStore {
        private val state = MutableStateFlow(initial)
        override val progress: Flow<OnboardingProgress> = state

        override suspend fun setCurrentStep(step: OnboardingStep) {
            state.value = state.value.copy(currentStep = step)
        }

        override suspend fun markBasicsDone() {
            state.value =
                state.value.copy(
                    currentStep = OnboardingStep.TIMETABLE_DAY,
                    isBasicsDone = true,
                )
        }

        override suspend fun markSetupComplete() {
            state.value =
                OnboardingProgress(
                    currentStep = OnboardingStep.ALL_SET,
                    isBasicsDone = true,
                    isSetupComplete = true,
                )
        }

        override suspend fun reset() {
            state.value = OnboardingProgress()
        }
    }

    private class FakeSettingsRepository(
        initial: AppSettings,
    ) : SettingsRepository {
        private val state = MutableStateFlow(initial)

        override fun observeSettings(): Flow<AppSettings> = state

        override suspend fun getSettings(): AppSettings = state.value

        override suspend fun updatePreferences(
            periodMinutes: Int,
            targetPercent: Int,
        ): AppSettings = state.value

        override suspend fun updateSetupProgress(
            setupState: SetupState,
            setupNextWeekday: Int,
        ): AppSettings = state.value

        override suspend fun clearAllData() {
            state.value = AppSettings()
        }
    }
}
