package com.sambal.attendancetracker.presentation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navigation
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.presentation.main.MainShellScreen
import com.sambal.attendancetracker.presentation.onboarding.BasicsDoneScreen
import com.sambal.attendancetracker.presentation.onboarding.OnboardingNavEvent
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.onboarding.PeriodLengthScreen
import com.sambal.attendancetracker.presentation.onboarding.TargetPercentScreen
import com.sambal.attendancetracker.presentation.onboarding.WelcomeScreen
import com.sambal.attendancetracker.presentation.settings.SettingsRoute

@Composable
fun AttendanceAppRoot(
    modifier: Modifier = Modifier,
    rootViewModel: AppRootViewModel = hiltViewModel(),
    onboardingViewModelProvider: @Composable (NavHostController, NavBackStackEntry) -> OnboardingViewModel =
        ::sharedOnboardingViewModel,
    settingsTabContent: @Composable () -> Unit = { SettingsRoute() },
) {
    val rootState by rootViewModel.uiState.collectAsStateWithLifecycle()

    when (val state = rootState) {
        AppRootUiState.Loading -> {
            Box(
                modifier =
                    modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
        is AppRootUiState.Ready -> {
            AttendanceNavHost(
                readyState = state,
                onboardingViewModelProvider = onboardingViewModelProvider,
                settingsTabContent = settingsTabContent,
                modifier = modifier,
            )
        }
    }
}

@Composable
fun AttendanceNavHost(
    readyState: AppRootUiState.Ready,
    modifier: Modifier = Modifier,
    onboardingViewModelProvider: @Composable (NavHostController, NavBackStackEntry) -> OnboardingViewModel =
        ::sharedOnboardingViewModel,
    settingsTabContent: @Composable () -> Unit = { SettingsRoute() },
) {
    val navController = rememberNavController()
    val startDestination =
        if (readyState.startAtMainShell) {
            AppRoutes.MAIN_SHELL
        } else {
            AppRoutes.ONBOARDING_GRAPH
        }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier.fillMaxSize(),
    ) {
        navigation(
            route = AppRoutes.ONBOARDING_GRAPH,
            startDestination = readyState.initialStep.toRoute(),
        ) {
            composable(AppRoutes.ONBOARDING_WELCOME) { backStackEntry ->
                val viewModel = onboardingViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                WelcomeScreen(
                    isSaving = uiState.isSaving || !uiState.isLoaded,
                    onContinue = viewModel::onWelcomeContinue,
                )
            }

            composable(AppRoutes.ONBOARDING_PERIOD) { backStackEntry ->
                val viewModel = onboardingViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                PeriodLengthScreen(
                    state = uiState,
                    onSelectPreset = viewModel::onSelectPreset,
                    onSelectOther = viewModel::onSelectOther,
                    onCustomInputChange = viewModel::onCustomPeriodInputChange,
                    onNext = viewModel::onPeriodNext,
                    onBack = {
                        navigateBackInOnboarding(
                            navController = navController,
                            onboardingViewModel = viewModel,
                            currentStep = OnboardingStep.PERIOD_LENGTH,
                        )
                    },
                )
            }

            composable(AppRoutes.ONBOARDING_TARGET) { backStackEntry ->
                val viewModel = onboardingViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                TargetPercentScreen(
                    state = uiState,
                    onTargetChange = viewModel::onTargetPercentChange,
                    onNext = viewModel::onTargetNext,
                    onBack = {
                        navigateBackInOnboarding(
                            navController = navController,
                            onboardingViewModel = viewModel,
                            currentStep = OnboardingStep.TARGET_PERCENT,
                        )
                    },
                )
            }

            composable(AppRoutes.ONBOARDING_DONE) { backStackEntry ->
                val viewModel = onboardingViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                BasicsDoneScreen(
                    isSaving = uiState.isSaving,
                    onContinue = viewModel::onBasicsDoneContinue,
                    onBack = {
                        navigateBackInOnboarding(
                            navController = navController,
                            onboardingViewModel = viewModel,
                            currentStep = OnboardingStep.BASICS_DONE,
                        )
                    },
                )
            }
        }

        composable(AppRoutes.MAIN_SHELL) {
            MainShellScreen(settingsTabContent = settingsTabContent)
        }
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val onboardingGraphEntry =
        remember(currentBackStackEntry) {
            runCatching { navController.getBackStackEntry(AppRoutes.ONBOARDING_GRAPH) }.getOrNull()
        }
    if (onboardingGraphEntry != null) {
        val onboardingViewModel = onboardingViewModelProvider(navController, onboardingGraphEntry)
        LaunchedEffect(onboardingViewModel, navController) {
            onboardingViewModel.navEvents.collect { event ->
                when (event) {
                    is OnboardingNavEvent.ToStep -> {
                        navController.navigate(event.step.toRoute()) {
                            launchSingleTop = true
                        }
                    }
                    OnboardingNavEvent.ToMainShell -> {
                        navController.navigate(AppRoutes.MAIN_SHELL) {
                            popUpTo(AppRoutes.ONBOARDING_GRAPH) {
                                inclusive = true
                            }
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sharedOnboardingViewModel(
    navController: NavHostController,
    backStackEntry: NavBackStackEntry,
): OnboardingViewModel {
    val parentEntry =
        remember(backStackEntry) {
            navController.getBackStackEntry(AppRoutes.ONBOARDING_GRAPH)
        }
    return hiltViewModel(parentEntry)
}

private fun navigateBackInOnboarding(
    navController: NavHostController,
    onboardingViewModel: OnboardingViewModel,
    currentStep: OnboardingStep,
) {
    val previousStep = currentStep.previousOrNull() ?: return
    onboardingViewModel.onStepBack(currentStep)
    val previousRoute = previousStep.toRoute()
    if (navController.previousBackStackEntry?.destination?.route == previousRoute) {
        navController.popBackStack()
    } else {
        navController.navigate(previousRoute) {
            popUpTo(currentStep.toRoute()) {
                inclusive = true
            }
            launchSingleTop = true
        }
    }
}
