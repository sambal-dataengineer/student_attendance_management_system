package com.sambal.attendancetracker.presentation.main

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sambal.attendancetracker.BuildConfig
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.navigation.AppRoutes
import com.sambal.attendancetracker.presentation.settings.SettingsRoute
import com.sambal.attendancetracker.presentation.settings.SettingsScreen
import com.sambal.attendancetracker.presentation.settings.SettingsUiState
import com.sambal.attendancetracker.presentation.stats.StatsRoute
import com.sambal.attendancetracker.presentation.stats.StatsScreen
import com.sambal.attendancetracker.presentation.stats.StatsUiState
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import com.sambal.attendancetracker.presentation.timetable.TimetableRoute
import com.sambal.attendancetracker.presentation.timetable.TimetableScreen
import com.sambal.attendancetracker.presentation.timetable.TimetableUiState
import com.sambal.attendancetracker.presentation.today.TodayRoute
import com.sambal.attendancetracker.presentation.today.TodayScreen
import com.sambal.attendancetracker.presentation.today.TodayUiState

private const val ZERO_INSET = 0

enum class MainTab(
    val route: String,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
) {
    TODAY(
        route = AppRoutes.TAB_TODAY,
        labelRes = R.string.tab_today,
        iconRes = R.drawable.ic_today,
    ),
    TIMETABLE(
        route = AppRoutes.TAB_TIMETABLE,
        labelRes = R.string.tab_timetable,
        iconRes = R.drawable.ic_timetable,
    ),
    STATS(
        route = AppRoutes.TAB_STATS,
        labelRes = R.string.tab_stats,
        iconRes = R.drawable.ic_stats,
    ),
    SETTINGS(
        route = AppRoutes.TAB_SETTINGS,
        labelRes = R.string.tab_settings,
        iconRes = R.drawable.ic_settings,
    ),
}

@Composable
fun MainShellScreen(
    modifier: Modifier = Modifier,
    openTodaySignal: Int = 0,
    onAddClass: (weekday: Int) -> Unit = {},
    onEditClass: (weekday: Int, slotId: String, focus: String) -> Unit = { _, _, _ -> },
    onOpenPending: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenUpdateStats: () -> Unit = {},
    onOpenReliableReminders: () -> Unit = {},
    onOpenNotificationPermission: () -> Unit = {},
    onOpenSemester: () -> Unit = {},
    onOpenHolidays: () -> Unit = {},
    onOpenExportData: () -> Unit = {},
    onOpenDeleteData: () -> Unit = {},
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
        TimetableRoute(
            onAddClass = add,
            onEditClass = edit,
        )
    },
    statsTabContent: @Composable (onOpenUpdate: () -> Unit) -> Unit = { openUpdate ->
        StatsRoute(onOpenUpdate = openUpdate)
    },
    settingsTabContent: @Composable () -> Unit = {
        SettingsRoute(
            onOpenReliableReminders = onOpenReliableReminders,
            onOpenNotificationPermission = onOpenNotificationPermission,
            onOpenSemester = onOpenSemester,
            onOpenHolidays = onOpenHolidays,
            onOpenExportData = onOpenExportData,
            onOpenDeleteData = onOpenDeleteData,
        )
    },
) {
    val tabNavController = rememberNavController()
    val backStackEntry by tabNavController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    LaunchedEffect(openTodaySignal) {
        if (openTodaySignal > 0) {
            tabNavController.navigate(AppRoutes.TAB_TODAY) {
                popUpTo(tabNavController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    val label = stringResource(tab.labelRes)
                    val selected =
                        currentDestination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            tabNavController.navigate(tab.route) {
                                popUpTo(tabNavController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconRes),
                                contentDescription = label,
                            )
                        },
                        label = { Text(text = label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = tabNavController,
            startDestination = AppRoutes.TAB_TODAY,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
        ) {
            composable(AppRoutes.TAB_TODAY) {
                todayTabContent(onOpenPending, onOpenHistory, onOpenCalendar)
            }
            composable(AppRoutes.TAB_TIMETABLE) {
                timetableTabContent(onAddClass, onEditClass)
            }
            composable(AppRoutes.TAB_STATS) {
                statsTabContent(onOpenUpdateStats)
            }
            composable(AppRoutes.TAB_SETTINGS) {
                settingsTabContent()
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MainShellScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            MainShellScreen(
                todayTabContent = { _, _, _ ->
                    TodayScreen(
                        state = TodayUiState(isLoaded = true),
                        snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                        onOpenPending = {},
                        onOpenHistory = {},
                        onAnswerCheckIn = { _, _ -> },
                    )
                },
                timetableTabContent = { _, _ ->
                    TimetableScreen(
                        state = TimetableUiState(isLoaded = true),
                        onSelectWeekday = {},
                        onToggleFullWeek = {},
                        onAddClass = {},
                        onSlotTapped = {},
                        onDismissActionSheet = {},
                        onChangeTime = {},
                        onChangeWeight = {},
                        onRequestDelete = {},
                        onDismissDeleteDialog = {},
                        onConfirmDelete = {},
                    )
                },
                statsTabContent = { _ ->
                    StatsScreen(
                        state = StatsUiState(isLoaded = true),
                        onToggleSubject = {},
                        onSetWhatIfAction = { _, _ -> },
                        onChangeWhatIfClasses = { _, _ -> },
                        onSetWhatIfWeight = { _, _ -> },
                    )
                },
                settingsTabContent = {
                    SettingsScreen(
                        state = SettingsUiState(isLoaded = true),
                        versionName = BuildConfig.VERSION_NAME,
                        snackbarHostState = androidx.compose.material3.SnackbarHostState(),
                        onSelectPreset = {},
                        onSelectOther = {},
                        onCustomInputChange = {},
                        onTargetValueChange = {},
                        onTargetValueCommit = {},
                    )
                },
            )
        }
    }
}
