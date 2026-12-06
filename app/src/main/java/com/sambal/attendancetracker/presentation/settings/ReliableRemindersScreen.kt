package com.sambal.attendancetracker.presentation.settings

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.presentation.components.formatShortDisplay
import com.sambal.attendancetracker.presentation.notifications.areAppNotificationsEnabled
import com.sambal.attendancetracker.presentation.notifications.canScheduleExactAlarms
import com.sambal.attendancetracker.presentation.notifications.openAppDetailsSettings
import com.sambal.attendancetracker.presentation.notifications.openAppNotificationSettings
import com.sambal.attendancetracker.presentation.notifications.openBatteryOptimizationSettings
import com.sambal.attendancetracker.presentation.notifications.openExactAlarmSettings
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.Instant

private val SCREEN_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val SECTION_GAP = 16.dp
private val ITEM_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val ZERO_INSET = 0
private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L

@Composable
fun ReliableRemindersRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReliableRemindersViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(context, viewModel) {
        viewModel.refreshStatuses(
            notificationsEnabled = areAppNotificationsEnabled(context),
            exactTimingEnabled = canScheduleExactAlarms(context),
        )
        onPauseOrDispose {}
    }

    ReliableRemindersScreen(
        state = state,
        onNavigateBack = onNavigateBack,
        onOpenNotificationSettings = { openAppNotificationSettings(context) },
        onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
        onOpenAppInfoSettings = { openAppDetailsSettings(context) },
        onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReliableRemindersScreen(
    state: ReliableRemindersUiState,
    onNavigateBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.reliable_reminders_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.onboarding_back_cd),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(SCREEN_PADDING),
            verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
        ) {
            PermissionsStatusCard(
                state = state,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenExactAlarmSettings = onOpenExactAlarmSettings,
            )

            BatteryGuidanceCard(
                onOpenAppInfoSettings = onOpenAppInfoSettings,
                onOpenBatterySettings = onOpenBatterySettings,
            )

            DiagnosticsCard(diagnostics = state.diagnostics)
        }
    }
}

@Composable
private fun PermissionsStatusCard(
    state: ReliableRemindersUiState,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
) {
    val onLabel = stringResource(R.string.reliable_reminders_status_on)
    val offLabel = stringResource(R.string.reliable_reminders_status_off)

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
        ) {
            StatusRow(
                label =
                    stringResource(
                        R.string.reliable_reminders_notifications_label,
                        if (state.notificationsEnabled) onLabel else offLabel,
                    ),
                buttonLabel = stringResource(R.string.reliable_reminders_notifications_button),
                onClick = onOpenNotificationSettings,
            )
            HorizontalDivider()
            if (state.supportsExactAlarmSettings) {
                StatusRow(
                    label =
                        stringResource(
                            R.string.reliable_reminders_exact_timing_label,
                            if (state.exactTimingEnabled) onLabel else offLabel,
                        ),
                    buttonLabel = stringResource(R.string.reliable_reminders_exact_timing_button),
                    onClick = onOpenExactAlarmSettings,
                )
            } else {
                Text(
                    text =
                        stringResource(
                            R.string.reliable_reminders_exact_timing_label,
                            onLabel,
                        ),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.reliable_reminders_exact_timing_legacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
        ) {
            Text(text = buttonLabel)
        }
    }
}

@Composable
private fun BatteryGuidanceCard(
    onOpenAppInfoSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
        ) {
            Text(
                text = stringResource(R.string.reliable_reminders_battery_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.reliable_reminders_battery_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            Button(
                onClick = onOpenAppInfoSettings,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.reliable_reminders_app_settings_button))
            }
            OutlinedButton(
                onClick = onOpenBatterySettings,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.reliable_reminders_battery_settings_button))
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(diagnostics: ReminderDiagnosticsUi) {
    val context = LocalContext.current
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
        ) {
            Text(
                text = stringResource(R.string.reliable_reminders_diagnostics_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (diagnostics.sampleCount == 0) {
                Text(
                    text = stringResource(R.string.reliable_reminders_diagnostics_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text =
                        stringResource(
                            R.string.reliable_reminders_diagnostics_summary,
                            diagnostics.sampleCount,
                            formatDelay(context, diagnostics.averageDelayMs),
                            formatDelay(context, diagnostics.maxDelayMs),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider()
                Text(
                    text =
                        stringResource(
                            R.string.reliable_reminders_diagnostics_recent_header,
                            diagnostics.recentEntries.size,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                diagnostics.recentEntries.forEach { item ->
                    Text(
                        text =
                            stringResource(
                                R.string.reliable_reminders_diagnostics_entry,
                                formatIstTimestamp(item.scheduledAt),
                                formatIstTimestamp(item.deliveredAt),
                                formatDelay(context, item.delayMs),
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatIstTimestamp(instant: Instant): String {
    val zoned = instant.atZone(AppTime.ZONE_ID)
    val date = zoned.toLocalDate().formatShortDisplay()
    val time = TimeFormatter.formatTime12Hour(zoned.toLocalTime())
    return "$date $time"
}

private fun formatDelay(
    context: Context,
    delayMs: Long,
): String =
    when {
        delayMs < MILLIS_PER_SECOND ->
            context.getString(R.string.reliable_reminders_delay_ms, delayMs.toInt())
        delayMs < SECONDS_PER_MINUTE * MILLIS_PER_SECOND ->
            context.getString(
                R.string.reliable_reminders_delay_sec,
                delayMs.toDouble() / MILLIS_PER_SECOND,
            )
        else -> {
            val totalSeconds = delayMs / MILLIS_PER_SECOND
            val minutes = (totalSeconds / SECONDS_PER_MINUTE).toInt()
            val seconds = (totalSeconds % SECONDS_PER_MINUTE).toInt()
            context.getString(R.string.reliable_reminders_delay_min_sec, minutes, seconds)
        }
    }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReliableRemindersScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            ReliableRemindersScreen(
                state =
                    ReliableRemindersUiState(
                        notificationsEnabled = true,
                        exactTimingEnabled = false,
                        supportsExactAlarmSettings = true,
                        diagnostics =
                            ReminderDiagnosticsUi(
                                sampleCount = 2,
                                averageDelayMs = 1_500L,
                                maxDelayMs = 2_400L,
                                recentEntries =
                                    listOf(
                                        ReminderLogItemUi(
                                            id = "1",
                                            scheduledAt = Instant.parse("2026-12-07T04:20:00Z"),
                                            deliveredAt = Instant.parse("2026-12-07T04:20:02.400Z"),
                                            delayMs = 2_400L,
                                        ),
                                    ),
                            ),
                    ),
                onNavigateBack = {},
                onOpenNotificationSettings = {},
                onOpenExactAlarmSettings = {},
                onOpenAppInfoSettings = {},
                onOpenBatterySettings = {},
            )
        }
    }
}
