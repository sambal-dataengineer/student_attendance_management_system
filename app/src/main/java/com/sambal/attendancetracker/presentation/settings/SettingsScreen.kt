package com.sambal.attendancetracker.presentation.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.BuildConfig
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.components.PeriodLengthSelector
import com.sambal.attendancetracker.presentation.components.TargetPercentSelector
import com.sambal.attendancetracker.presentation.notifications.areAppNotificationsEnabled
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val SCREEN_PADDING = 20.dp
private val CARD_PADDING = 16.dp
private val ITEM_GAP = 12.dp
private val CARD_GAP = 4.dp
private val SECTION_GAP = 24.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val ZERO_INSET = 0

const val TEST_TAG_SETTINGS_RELIABLE_REMINDERS = "settings_reliable_reminders"
const val TEST_TAG_SETTINGS_ALLOW_NOTIFICATIONS = "settings_allow_notifications"
const val TEST_TAG_SETTINGS_SEMESTER = "settings_semester"
const val TEST_TAG_SETTINGS_HOLIDAYS = "settings_holidays"
const val TEST_TAG_SETTINGS_EXPORT_DATA = "settings_export_data"
const val TEST_TAG_SETTINGS_DELETE_DATA = "settings_delete_data"
const val TEST_TAG_SETTINGS_LOAD_DEMO_DATA = "settings_load_demo_data"
const val TEST_TAG_SETTINGS_LOAD_DEMO_CONFIRM = "settings_load_demo_confirm"
const val TEST_TAG_SETTINGS_LOAD_DEMO_CANCEL = "settings_load_demo_cancel"

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    onOpenReliableReminders: () -> Unit = {},
    onOpenNotificationPermission: () -> Unit = {},
    onOpenSemester: () -> Unit = {},
    onOpenHolidays: () -> Unit = {},
    onOpenExportData: () -> Unit = {},
    onOpenDeleteData: () -> Unit = {},
    areNotificationsEnabled: (() -> Boolean)? = null,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.settings_saved_confirmation)
    val context = LocalContext.current
    val resolvedNotificationsEnabled = areNotificationsEnabled ?: { areAppNotificationsEnabled(context) }
    var notificationsEnabled by remember { mutableStateOf(resolvedNotificationsEnabled()) }

    LifecycleResumeEffect(context, areNotificationsEnabled) {
        notificationsEnabled = resolvedNotificationsEnabled()
        onPauseOrDispose {}
    }

    LaunchedEffect(viewModel, savedMessage) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.Saved -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = savedMessage,
                        duration = SnackbarDuration.Short,
                    )
                }
                is SettingsEvent.DemoLoaded -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = event.message,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    SettingsScreen(
        state = uiState,
        versionName = BuildConfig.VERSION_NAME,
        snackbarHostState = snackbarHostState,
        onSelectPreset = viewModel::onSelectPreset,
        onSelectOther = viewModel::onSelectOther,
        onCustomInputChange = viewModel::onCustomPeriodInputChange,
        onTargetValueChange = { percent -> viewModel.onTargetPercentChange(percent, commit = false) },
        onTargetValueCommit = { percent -> viewModel.onTargetPercentChange(percent, commit = true) },
        notificationsEnabled = notificationsEnabled,
        onOpenReliableReminders = onOpenReliableReminders,
        onOpenNotificationPermission = onOpenNotificationPermission,
        onOpenSemester = onOpenSemester,
        onOpenHolidays = onOpenHolidays,
        onOpenExportData = onOpenExportData,
        onOpenDeleteData = onOpenDeleteData,
        onDemoActionClick = viewModel::onDemoActionClick,
        onDismissDemoConfirm = viewModel::onDismissDemoConfirm,
        onConfirmLoadDemoData = viewModel::onConfirmLoadDemoData,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    versionName: String,
    snackbarHostState: SnackbarHostState,
    onSelectPreset: (Int) -> Unit,
    onSelectOther: () -> Unit,
    onCustomInputChange: (String) -> Unit,
    onTargetValueChange: (Int) -> Unit,
    onTargetValueCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
    notificationsEnabled: Boolean = true,
    onOpenReliableReminders: () -> Unit = {},
    onOpenNotificationPermission: () -> Unit = {},
    onOpenSemester: () -> Unit = {},
    onOpenHolidays: () -> Unit = {},
    onOpenExportData: () -> Unit = {},
    onOpenDeleteData: () -> Unit = {},
    onDemoActionClick: () -> Unit = {},
    onDismissDemoConfirm: () -> Unit = {},
    onConfirmLoadDemoData: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(SCREEN_PADDING),
        ) {
            Text(
                text = stringResource(R.string.settings_period_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            PeriodLengthSelector(
                selectedPresetMinutes = state.selectedPresetMinutes,
                isOtherSelected = state.isOtherSelected,
                customInput = state.customPeriodInput,
                validationError = state.periodError,
                onSelectPreset = onSelectPreset,
                onSelectOther = onSelectOther,
                onCustomInputChange = onCustomInputChange,
            )

            Spacer(modifier = Modifier.height(SECTION_GAP))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_target_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            TargetPercentSelector(
                targetPercent = state.targetPercent,
                validationError = state.targetError,
                onValueChange = onTargetValueChange,
                onValueCommit = onTargetValueCommit,
            )

            Spacer(modifier = Modifier.height(SECTION_GAP))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_reminders_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            if (!notificationsEnabled) {
                OutlinedButton(
                    onClick = onOpenNotificationPermission,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_SETTINGS_ALLOW_NOTIFICATIONS),
                ) {
                    Text(text = stringResource(R.string.settings_turn_on_notifications))
                }
                Spacer(modifier = Modifier.height(ITEM_GAP))
            }
            ElevatedCard(
                onClick = onOpenReliableReminders,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_SETTINGS_RELIABLE_REMINDERS),
            ) {
                Column(
                    modifier = Modifier.padding(CARD_PADDING),
                    verticalArrangement = Arrangement.spacedBy(CARD_GAP),
                ) {
                    Text(
                        text = stringResource(R.string.settings_reliable_reminders_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_reliable_reminders_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_schedule_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            SettingsNavigationCard(
                title = stringResource(R.string.settings_semester_title),
                subtitle = stringResource(R.string.settings_semester_subtitle),
                testTag = TEST_TAG_SETTINGS_SEMESTER,
                onClick = onOpenSemester,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            SettingsNavigationCard(
                title = stringResource(R.string.settings_holidays_title),
                subtitle = stringResource(R.string.settings_holidays_subtitle),
                testTag = TEST_TAG_SETTINGS_HOLIDAYS,
                onClick = onOpenHolidays,
            )

            Spacer(modifier = Modifier.height(SECTION_GAP))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_data_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            SettingsNavigationCard(
                title = stringResource(R.string.settings_export_title),
                subtitle = stringResource(R.string.settings_export_subtitle),
                testTag = TEST_TAG_SETTINGS_EXPORT_DATA,
                onClick = onOpenExportData,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            SettingsNavigationCard(
                title = stringResource(R.string.settings_delete_data_title),
                subtitle = stringResource(R.string.settings_delete_data_subtitle),
                testTag = TEST_TAG_SETTINGS_DELETE_DATA,
                isDestructive = true,
                onClick = onOpenDeleteData,
            )

            val demoText = state.demoActionText
            if (demoText != null) {
                Spacer(modifier = Modifier.height(ITEM_GAP))
                SettingsNavigationCard(
                    title = demoText.title,
                    subtitle = demoText.subtitle,
                    testTag = TEST_TAG_SETTINGS_LOAD_DEMO_DATA,
                    onClick = onDemoActionClick,
                )
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_app_version, versionName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    val dialogDemoText = state.demoActionText
    if (state.isDemoConfirmVisible && dialogDemoText != null) {
        AlertDialog(
            onDismissRequest = onDismissDemoConfirm,
            title = { Text(text = dialogDemoText.dialogTitle) },
            text = { Text(text = dialogDemoText.dialogBody) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmLoadDemoData,
                    enabled = !state.isLoadingDemoData,
                    modifier = Modifier.testTag(TEST_TAG_SETTINGS_LOAD_DEMO_CONFIRM),
                ) {
                    Text(text = dialogDemoText.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDemoConfirm,
                    enabled = !state.isLoadingDemoData,
                    modifier = Modifier.testTag(TEST_TAG_SETTINGS_LOAD_DEMO_CANCEL),
                ) {
                    Text(text = dialogDemoText.cancelLabel)
                }
            },
        )
    }
}

@Composable
private fun SettingsNavigationCard(
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
) {
    ElevatedCard(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_TOUCH_HEIGHT)
                .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(CARD_GAP),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color =
                    if (isDestructive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            SettingsScreen(
                state = SettingsUiState(isLoaded = true),
                versionName = BuildConfig.VERSION_NAME,
                snackbarHostState = remember { SnackbarHostState() },
                onSelectPreset = {},
                onSelectOther = {},
                onCustomInputChange = {},
                onTargetValueChange = {},
                onTargetValueCommit = {},
                notificationsEnabled = false,
            )
        }
    }
}
