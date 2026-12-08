package com.sambal.attendancetracker.presentation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navigation
import com.sambal.attendancetracker.domain.model.OnboardingStep
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.presentation.checkin.HistoryCalendarRoute
import com.sambal.attendancetracker.presentation.checkin.HistoryRoute
import com.sambal.attendancetracker.presentation.checkin.PendingRoute
import com.sambal.attendancetracker.presentation.main.MainShellScreen
import com.sambal.attendancetracker.presentation.notifications.NotificationPermissionRoute
import com.sambal.attendancetracker.presentation.notifications.areAppNotificationsEnabled
import com.sambal.attendancetracker.presentation.onboarding.BasicsDoneScreen
import com.sambal.attendancetracker.presentation.onboarding.OnboardingAllSetScreen
import com.sambal.attendancetracker.presentation.onboarding.OnboardingNavEvent
import com.sambal.attendancetracker.presentation.onboarding.OnboardingOpeningCountsScreen
import com.sambal.attendancetracker.presentation.onboarding.OnboardingSummaryScreen
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableDayScreen
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableNavEvent
import com.sambal.attendancetracker.presentation.onboarding.OnboardingTimetableViewModel
import com.sambal.attendancetracker.presentation.onboarding.OnboardingViewModel
import com.sambal.attendancetracker.presentation.onboarding.PeriodLengthScreen
import com.sambal.attendancetracker.presentation.onboarding.TargetPercentScreen
import com.sambal.attendancetracker.presentation.onboarding.WelcomeScreen
import com.sambal.attendancetracker.presentation.settings.DeleteDataRoute
import com.sambal.attendancetracker.presentation.settings.ExportDataRoute
import com.sambal.attendancetracker.presentation.settings.HolidaysRoute
import com.sambal.attendancetracker.presentation.settings.ReliableRemindersRoute
import com.sambal.attendancetracker.presentation.settings.SemesterRoute
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.stats.StatsRoute
import com.sambal.attendancetracker.presentation.stats.UpdateAttendanceRoute
import com.sambal.attendancetracker.presentation.timetable.AddEditClassRoute
import com.sambal.attendancetracker.presentation.timetable.AddEditClassViewModel
import com.sambal.attendancetracker.presentation.timetable.TimetableRoute
import com.sambal.attendancetracker.presentation.today.TodayRoute

@Composable
fun AttendanceAppRoot(
    modifier: Modifier = Modifier,
    openTodaySignal: Int = 0,
    areNotificationsEnabled: (() -> Boolean)? = null,
    rootViewModel: AppRootViewModel = hiltViewModel(),
    onboardingViewModelProvider: @Composable (NavHostController, NavBackStackEntry) -> OnboardingViewModel =
        ::sharedOnboardingViewModel,
    onboardingTimetableViewModelProvider: @Composable (
        NavHostController,
        NavBackStackEntry,
    ) -> OnboardingTimetableViewModel = ::sharedOnboardingTimetableViewModel,
    todayTabContent: @Composable (
        onOpenPending: () -> Unit,
        onOpenHistory: () -> Unit,
        onOpenCalendar: () -> Unit,
    ) -> Unit = { openPending, openHistory, openCalendar ->
        TodayRoute(
            onOpenPending = openPending,
            onOpenHistory = openHistory,
            onOpenCalendar = openCalendar,
        )
    },
    timetableTabContent: @Composable (
        onAddClass: (Int) -> Unit,
        onEditClass: (Int, String, String) -> Unit,
    ) -> Unit = { add, edit ->
        TimetableRoute(onAddClass = add, onEditClass = edit)
    },
    statsTabContent: @Composable (onOpenUpdate: () -> Unit) -> Unit = { openUpdate ->
        StatsRoute(onOpenUpdate = openUpdate)
    },
    settingsTabContent: @Composable (SettingsNavActions) -> Unit = { actions ->
        SettingsRoute(
            onOpenReliableReminders = actions.onOpenReliableReminders,
            onOpenNotificationPermission = actions.onOpenNotificationPermission,
            onOpenSemester = actions.onOpenSemester,
            onOpenHolidays = actions.onOpenHolidays,
            onOpenExportData = actions.onOpenExportData,
            onOpenDeleteData = actions.onOpenDeleteData,
        )
    },
    pendingScreenContent: @Composable (() -> Unit) -> Unit = { onBack ->
        PendingRoute(onNavigateBack = onBack)
    },
    historyScreenContent: @Composable (() -> Unit) -> Unit = { onBack ->
        HistoryRoute(onNavigateBack = onBack)
    },
    calendarScreenContent: @Composable (() -> Unit) -> Unit = { onBack ->
        HistoryCalendarRoute(onNavigateBack = onBack)
    },
    updateAttendanceContent: @Composable (() -> Unit) -> Unit = { onBack ->
        UpdateAttendanceRoute(onNavigateBack = onBack)
    },
    addEditClassContent: @Composable (NavBackStackEntry, () -> Unit) -> Unit = { _, onBack ->
        AddEditClassRoute(onNavigateBack = onBack)
    },
    notificationPermissionContent: @Composable (onFinished: () -> Unit) -> Unit = { onFinished ->
        NotificationPermissionRoute(onFinished = onFinished)
    },
    reliableRemindersContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        ReliableRemindersRoute(onNavigateBack = onBack)
    },
    holidaysContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        HolidaysRoute(onNavigateBack = onBack)
    },
    exportDataContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        ExportDataRoute(onNavigateBack = onBack)
    },
    semesterContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        SemesterRoute(onNavigateBack = onBack)
    },
    deleteDataContent: @Composable (
        onNavigateBack: () -> Unit,
        onResetToOnboarding: () -> Unit,
    ) -> Unit = { onBack, onReset ->
        DeleteDataRoute(
            onNavigateBack = onBack,
            onDeletedResetToOnboarding = onReset,
        )
    },
) {
    val rootState by rootViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resolvedNotificationsEnabled =
        areNotificationsEnabled ?: { areAppNotificationsEnabled(context) }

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
            key(state.sessionId) {
                AttendanceNavHost(
                    readyState = state,
                    onResetToOnboarding = rootViewModel::resetToOnboarding,
                    openTodaySignal = openTodaySignal,
                    areNotificationsEnabled = resolvedNotificationsEnabled,
                    onboardingViewModelProvider = onboardingViewModelProvider,
                    onboardingTimetableViewModelProvider = onboardingTimetableViewModelProvider,
                    todayTabContent = todayTabContent,
                    timetableTabContent = timetableTabContent,
                    statsTabContent = statsTabContent,
                    settingsTabContent = settingsTabContent,
                    pendingScreenContent = pendingScreenContent,
                    historyScreenContent = historyScreenContent,
                    calendarScreenContent = calendarScreenContent,
                    updateAttendanceContent = updateAttendanceContent,
                    addEditClassContent = addEditClassContent,
                    notificationPermissionContent = notificationPermissionContent,
                    reliableRemindersContent = reliableRemindersContent,
                    holidaysContent = holidaysContent,
                    exportDataContent = exportDataContent,
                    semesterContent = semesterContent,
                    deleteDataContent = deleteDataContent,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
fun AttendanceNavHost(
    readyState: AppRootUiState.Ready,
    modifier: Modifier = Modifier,
    onResetToOnboarding: () -> Unit = {},
    openTodaySignal: Int = 0,
    areNotificationsEnabled: (() -> Boolean)? = null,
    onboardingViewModelProvider: @Composable (NavHostController, NavBackStackEntry) -> OnboardingViewModel =
        ::sharedOnboardingViewModel,
    onboardingTimetableViewModelProvider: @Composable (
        NavHostController,
        NavBackStackEntry,
    ) -> OnboardingTimetableViewModel = ::sharedOnboardingTimetableViewModel,
    todayTabContent: @Composable (
        onOpenPending: () -> Unit,
        onOpenHistory: () -> Unit,
        onOpenCalendar: () -> Unit,
    ) -> Unit = { openPending, openHistory, openCalendar ->
        TodayRoute(
            onOpenPending = openPending,
            onOpenHistory = openHistory,
            onOpenCalendar = openCalendar,
        )
    },
    timetableTabContent: @Composable (
        onAddClass: (Int) -> Unit,
        onEditClass: (Int, String, String) -> Unit,
    ) -> Unit = { add, edit ->
        TimetableRoute(onAddClass = add, onEditClass = edit)
    },
    statsTabContent: @Composable (onOpenUpdate: () -> Unit) -> Unit = { openUpdate ->
        StatsRoute(onOpenUpdate = openUpdate)
    },
    settingsTabContent: @Composable (SettingsNavActions) -> Unit = { actions ->
        SettingsRoute(
            onOpenReliableReminders = actions.onOpenReliableReminders,
            onOpenNotificationPermission = actions.onOpenNotificationPermission,
            onOpenSemester = actions.onOpenSemester,
            onOpenHolidays = actions.onOpenHolidays,
            onOpenExportData = actions.onOpenExportData,
            onOpenDeleteData = actions.onOpenDeleteData,
        )
    },
    pendingScreenContent: @Composable (() -> Unit) -> Unit = { onBack ->
        PendingRoute(onNavigateBack = onBack)
    },
    historyScreenContent: @Composable (() -> Unit) -> Unit = { onBack ->
        HistoryRoute(onNavigateBack = onBack)
    },
    calendarScreenContent: @Composable (() -> Unit) -> Unit = { onBack ->
        HistoryCalendarRoute(onNavigateBack = onBack)
    },
    updateAttendanceContent: @Composable (() -> Unit) -> Unit = { onBack ->
        UpdateAttendanceRoute(onNavigateBack = onBack)
    },
    addEditClassContent: @Composable (NavBackStackEntry, () -> Unit) -> Unit = { _, onBack ->
        AddEditClassRoute(onNavigateBack = onBack)
    },
    notificationPermissionContent: @Composable (onFinished: () -> Unit) -> Unit = { onFinished ->
        NotificationPermissionRoute(onFinished = onFinished)
    },
    reliableRemindersContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        ReliableRemindersRoute(onNavigateBack = onBack)
    },
    holidaysContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        HolidaysRoute(onNavigateBack = onBack)
    },
    exportDataContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        ExportDataRoute(onNavigateBack = onBack)
    },
    semesterContent: @Composable (onNavigateBack: () -> Unit) -> Unit = { onBack ->
        SemesterRoute(onNavigateBack = onBack)
    },
    deleteDataContent: @Composable (
        onNavigateBack: () -> Unit,
        onResetToOnboarding: () -> Unit,
    ) -> Unit = { onBack, onReset ->
        DeleteDataRoute(
            onNavigateBack = onBack,
            onDeletedResetToOnboarding = onReset,
        )
    },
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val resolvedNotificationsEnabled =
        areNotificationsEnabled ?: { areAppNotificationsEnabled(context) }
    val startDestination =
        if (readyState.startAtMainShell) {
            AppRoutes.MAIN_SHELL
        } else {
            AppRoutes.ONBOARDING_GRAPH
        }

    LaunchedEffect(openTodaySignal, readyState.startAtMainShell) {
        if (openTodaySignal > 0 && readyState.startAtMainShell) {
            navController.popBackStack(AppRoutes.MAIN_SHELL, inclusive = false)
        }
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

            composable(AppRoutes.ONBOARDING_TIMETABLE_DAY) { backStackEntry ->
                val viewModel = onboardingTimetableViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                OnboardingTimetableDayScreen(
                    state = uiState,
                    onAddClass = { weekday ->
                        navController.navigate(AppRoutes.addEditClassRoute(weekday = weekday))
                    },
                    onEditClass = { weekday, slotId ->
                        navController.navigate(
                            AppRoutes.addEditClassRoute(weekday = weekday, slotId = slotId),
                        )
                    },
                    onNoClasses = { viewModel.onCompleteDay(restOfWeekNoClasses = false) },
                    onRestOfWeekNoClasses = { viewModel.onCompleteDay(restOfWeekNoClasses = true) },
                    onDoneWithDay = { viewModel.onCompleteDay(restOfWeekNoClasses = false) },
                    onBack = {
                        viewModel.onBackPressed(OnboardingStep.TIMETABLE_DAY) { targetStep ->
                            navigateDirectlyInOnboarding(
                                navController = navController,
                                fromStep = OnboardingStep.TIMETABLE_DAY,
                                toStep = targetStep,
                            )
                        }
                    },
                )
            }

            composable(AppRoutes.ONBOARDING_TIMETABLE_SUMMARY) { backStackEntry ->
                val viewModel = onboardingTimetableViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                OnboardingSummaryScreen(
                    state = uiState,
                    onLooksGood = viewModel::onSummaryLooksGood,
                    onEditDay = viewModel::onEditDayFromSummary,
                    onBack = {
                        viewModel.onBackPressed(OnboardingStep.TIMETABLE_SUMMARY) { targetStep ->
                            navigateDirectlyInOnboarding(
                                navController = navController,
                                fromStep = OnboardingStep.TIMETABLE_SUMMARY,
                                toStep = targetStep,
                            )
                        }
                    },
                )
            }

            composable(AppRoutes.ONBOARDING_OPENING_COUNTS) { backStackEntry ->
                val viewModel = onboardingTimetableViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                OnboardingOpeningCountsScreen(
                    state = uiState,
                    onAttendedChange = { viewModel.onOpeningInputsChange(it, uiState.openingTotalInput) },
                    onTotalChange = { viewModel.onOpeningInputsChange(uiState.openingAttendedInput, it) },
                    onSaveNext = viewModel::onOpeningSaveNext,
                    onSkipSubject = { viewModel.onOpeningSkip(skipAll = false) },
                    onSkipAll = { viewModel.onOpeningSkip(skipAll = true) },
                    onBack = {
                        viewModel.onBackPressed(OnboardingStep.OPENING_COUNTS) { targetStep ->
                            navigateDirectlyInOnboarding(
                                navController = navController,
                                fromStep = OnboardingStep.OPENING_COUNTS,
                                toStep = targetStep,
                            )
                        }
                    },
                )
            }

            composable(AppRoutes.ONBOARDING_ALL_SET) { backStackEntry ->
                val viewModel = onboardingTimetableViewModelProvider(navController, backStackEntry)
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                OnboardingAllSetScreen(
                    isSaving = uiState.isSaving,
                    onFinish = viewModel::onAllSetFinish,
                    onBack = {
                        viewModel.onBackPressed(OnboardingStep.ALL_SET) { targetStep ->
                            navigateDirectlyInOnboarding(
                                navController = navController,
                                fromStep = OnboardingStep.ALL_SET,
                                toStep = targetStep,
                            )
                        }
                    },
                )
            }
        }

        composable(AppRoutes.MAIN_SHELL) {
            val settingsActions =
                SettingsNavActions(
                    onOpenReliableReminders = {
                        navController.navigate(AppRoutes.RELIABLE_REMINDERS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenNotificationPermission = {
                        navController.navigate(
                            AppRoutes.notificationPermissionRoute(fromOnboarding = false),
                        ) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSemester = {
                        navController.navigate(AppRoutes.SETTINGS_SEMESTER) {
                            launchSingleTop = true
                        }
                    },
                    onOpenHolidays = {
                        navController.navigate(AppRoutes.SETTINGS_HOLIDAYS) {
                            launchSingleTop = true
                        }
                    },
                    onOpenExportData = {
                        navController.navigate(AppRoutes.SETTINGS_EXPORT) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDeleteData = {
                        navController.navigate(AppRoutes.SETTINGS_DELETE_DATA) {
                            launchSingleTop = true
                        }
                    },
                )
            MainShellScreen(
                openTodaySignal = openTodaySignal,
                onAddClass = { weekday ->
                    navController.navigate(AppRoutes.addEditClassRoute(weekday = weekday))
                },
                onEditClass = { weekday, slotId, focus ->
                    navController.navigate(
                        AppRoutes.addEditClassRoute(
                            weekday = weekday,
                            slotId = slotId,
                            focus = focus,
                        ),
                    )
                },
                onOpenPending = {
                    navController.navigate(AppRoutes.CHECKIN_PENDING) {
                        launchSingleTop = true
                    }
                },
                onOpenHistory = {
                    navController.navigate(AppRoutes.CHECKIN_HISTORY) {
                        launchSingleTop = true
                    }
                },
                onOpenCalendar = {
                    navController.navigate(AppRoutes.CHECKIN_CALENDAR) {
                        launchSingleTop = true
                    }
                },
                onOpenUpdateStats = {
                    navController.navigate(AppRoutes.STATS_UPDATE) {
                        launchSingleTop = true
                    }
                },
                onOpenReliableReminders = settingsActions.onOpenReliableReminders,
                onOpenNotificationPermission = settingsActions.onOpenNotificationPermission,
                onOpenSemester = settingsActions.onOpenSemester,
                onOpenHolidays = settingsActions.onOpenHolidays,
                onOpenExportData = settingsActions.onOpenExportData,
                onOpenDeleteData = settingsActions.onOpenDeleteData,
                todayTabContent = todayTabContent,
                timetableTabContent = timetableTabContent,
                statsTabContent = statsTabContent,
                settingsTabContent = { settingsTabContent(settingsActions) },
            )
        }

        composable(AppRoutes.CHECKIN_PENDING) {
            pendingScreenContent {
                navController.popBackStack()
            }
        }

        composable(AppRoutes.CHECKIN_HISTORY) {
            historyScreenContent {
                navController.popBackStack()
            }
        }

        composable(AppRoutes.CHECKIN_CALENDAR) {
            calendarScreenContent {
                navController.popBackStack()
            }
        }

        composable(AppRoutes.STATS_UPDATE) {
            updateAttendanceContent {
                navController.popBackStack()
            }
        }

        composable(
            route = AppRoutes.NOTIFICATION_PERMISSION,
            arguments =
                listOf(
                    navArgument(AppRoutes.ARG_FROM_ONBOARDING) {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
        ) { backStackEntry ->
            val fromOnboarding =
                backStackEntry.arguments?.getBoolean(AppRoutes.ARG_FROM_ONBOARDING) == true
            notificationPermissionContent {
                if (fromOnboarding) {
                    navController.navigate(AppRoutes.MAIN_SHELL) {
                        popUpTo(AppRoutes.NOTIFICATION_PERMISSION) {
                            inclusive = true
                        }
                        launchSingleTop = true
                    }
                } else {
                    navController.popBackStack()
                }
            }
        }

        composable(AppRoutes.RELIABLE_REMINDERS) {
            reliableRemindersContent { navController.popBackStack() }
        }

        composable(AppRoutes.SETTINGS_HOLIDAYS) {
            holidaysContent { navController.popBackStack() }
        }

        composable(AppRoutes.SETTINGS_EXPORT) {
            exportDataContent { navController.popBackStack() }
        }

        composable(AppRoutes.SETTINGS_SEMESTER) {
            semesterContent { navController.popBackStack() }
        }

        composable(AppRoutes.SETTINGS_DELETE_DATA) {
            deleteDataContent(
                { navController.popBackStack() },
                onResetToOnboarding,
            )
        }

        composable(
            route = AppRoutes.ADD_EDIT_CLASS,
            arguments =
                listOf(
                    navArgument(AddEditClassViewModel.ARG_WEEKDAY) {
                        type = NavType.IntType
                        defaultValue = AppTime.MONDAY
                    },
                    navArgument(AddEditClassViewModel.ARG_SLOT_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(AddEditClassViewModel.ARG_FOCUS) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
        ) { backStackEntry ->
            addEditClassContent(backStackEntry) {
                navController.popBackStack()
            }
        }
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val onboardingGraphEntry =
        remember(currentBackStackEntry) {
            runCatching { navController.getBackStackEntry(AppRoutes.ONBOARDING_GRAPH) }.getOrNull()
        }
    if (onboardingGraphEntry != null) {
        val onboardingViewModel = onboardingViewModelProvider(navController, onboardingGraphEntry)
        val timetableViewModel = onboardingTimetableViewModelProvider(navController, onboardingGraphEntry)
        LaunchedEffect(onboardingViewModel, navController) {
            onboardingViewModel.navEvents.collect { event ->
                when (event) {
                    is OnboardingNavEvent.ToStep -> {
                        navController.navigate(event.step.toRoute()) {
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
        LaunchedEffect(timetableViewModel, navController) {
            timetableViewModel.navEvents.collect { event ->
                when (event) {
                    is OnboardingTimetableNavEvent.ToStep -> {
                        val targetRoute = event.step.toRoute()
                        if (event.step == OnboardingStep.TIMETABLE_SUMMARY &&
                            navController.popBackStack(targetRoute, inclusive = false)
                        ) {
                            return@collect
                        }
                        navController.navigate(targetRoute) {
                            launchSingleTop = true
                        }
                    }
                    OnboardingTimetableNavEvent.ToMainShell -> {
                        val targetRoute =
                            if (resolvedNotificationsEnabled()) {
                                AppRoutes.MAIN_SHELL
                            } else {
                                AppRoutes.notificationPermissionRoute(fromOnboarding = true)
                            }
                        navController.navigate(targetRoute) {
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

@Composable
private fun sharedOnboardingTimetableViewModel(
    navController: NavHostController,
    backStackEntry: NavBackStackEntry,
): OnboardingTimetableViewModel {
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
    navigateDirectlyInOnboarding(
        navController = navController,
        fromStep = currentStep,
        toStep = previousStep,
    )
}

private fun navigateDirectlyInOnboarding(
    navController: NavHostController,
    fromStep: OnboardingStep,
    toStep: OnboardingStep,
) {
    val targetRoute = toStep.toRoute()
    if (!navController.popBackStack(targetRoute, inclusive = false)) {
        navController.navigate(targetRoute) {
            popUpTo(fromStep.toRoute()) {
                inclusive = true
            }
            launchSingleTop = true
        }
    }
}
