package com.sambal.attendancetracker.presentation.navigation

import app.cash.turbine.test
import com.sambal.attendancetracker.domain.model.OnboardingProgress
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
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
            val viewModel = AppRootViewModel(store)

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
            val viewModel = AppRootViewModel(store)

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
    fun completedOnboarding_startsAtMainShell() =
        runTest(testDispatcher) {
            val store =
                FakeOnboardingProgressStore(
                    OnboardingProgress(
                        currentStep = OnboardingStep.BASICS_DONE,
                        isBasicsDone = true,
                    ),
                )
            val viewModel = AppRootViewModel(store)

            viewModel.uiState.test {
                assertEquals(AppRootUiState.Loading, awaitItem())
                assertEquals(
                    AppRootUiState.Ready(
                        startAtMainShell = true,
                        initialStep = OnboardingStep.BASICS_DONE,
                    ),
                    awaitItem(),
                )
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
                OnboardingProgress(
                    currentStep = OnboardingStep.BASICS_DONE,
                    isBasicsDone = true,
                )
        }

        override suspend fun reset() {
            state.value = OnboardingProgress()
        }
    }
}
