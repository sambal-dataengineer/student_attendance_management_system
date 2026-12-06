package com.sambal.attendancetracker.presentation.settings

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

private const val DIAGNOSTICS_WINDOW_SIZE = 20
private const val RECENT_ENTRIES_COUNT = 5
private const val STOP_TIMEOUT_MS = 5_000L

data class ReminderLogItemUi(
    val id: String,
    val scheduledAt: Instant,
    val deliveredAt: Instant,
    val delayMs: Long,
)

data class ReminderDiagnosticsUi(
    val sampleCount: Int = 0,
    val averageDelayMs: Long = 0L,
    val maxDelayMs: Long = 0L,
    val recentEntries: List<ReminderLogItemUi> = emptyList(),
)

data class ReliableRemindersUiState(
    val notificationsEnabled: Boolean = false,
    val exactTimingEnabled: Boolean = false,
    val supportsExactAlarmSettings: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    val diagnostics: ReminderDiagnosticsUi = ReminderDiagnosticsUi(),
)

internal fun computeReminderDiagnostics(entries: List<NotificationLogEntry>): ReminderDiagnosticsUi {
    val window = entries.take(DIAGNOSTICS_WINDOW_SIZE)
    if (window.isEmpty()) return ReminderDiagnosticsUi()
    val delays =
        window.map { entry ->
            (entry.deliveredAt.toEpochMilli() - entry.scheduledFor.toEpochMilli()).coerceAtLeast(0L)
        }
    return ReminderDiagnosticsUi(
        sampleCount = window.size,
        averageDelayMs = delays.sum() / delays.size,
        maxDelayMs = delays.maxOrNull() ?: 0L,
        recentEntries =
            window.take(RECENT_ENTRIES_COUNT).mapIndexed { index, entry ->
                ReminderLogItemUi(
                    id = entry.id,
                    scheduledAt = entry.scheduledFor,
                    deliveredAt = entry.deliveredAt,
                    delayMs = delays[index],
                )
            },
    )
}

@HiltViewModel
class ReliableRemindersViewModel
    @Inject
    constructor(
        notificationLogRepository: NotificationLogRepository,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        private val permissionState = MutableStateFlow(false to false)

        val uiState: StateFlow<ReliableRemindersUiState> =
            combine(
                permissionState,
                notificationLogRepository.observeRecent(DIAGNOSTICS_WINDOW_SIZE),
            ) { (notificationsEnabled, exactTimingEnabled), entries ->
                ReliableRemindersUiState(
                    notificationsEnabled = notificationsEnabled,
                    exactTimingEnabled = exactTimingEnabled,
                    supportsExactAlarmSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    diagnostics = computeReminderDiagnostics(entries),
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = ReliableRemindersUiState(),
            )

        fun refreshStatuses(
            notificationsEnabled: Boolean,
            exactTimingEnabled: Boolean,
        ) {
            permissionState.value = notificationsEnabled to exactTimingEnabled
            viewModelScope.launch {
                alarmScheduler.rescheduleNextAlarm()
            }
        }
    }
