package com.sambal.attendancetracker.presentation.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.data.local.NotificationPreferencesStore
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

@HiltViewModel
class NotificationPermissionViewModel
    @Inject
    constructor(
        private val notificationPreferencesStore: NotificationPreferencesStore,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        val hasPromptedBefore: StateFlow<Boolean> =
            notificationPreferencesStore.hasPromptedNotificationPermission.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = false,
            )

        fun onSystemPromptLaunched() {
            viewModelScope.launch {
                notificationPreferencesStore.markNotificationPermissionPrompted()
            }
        }

        fun onPermissionStateChanged() {
            viewModelScope.launch {
                alarmScheduler.rescheduleNextAlarm()
            }
        }
    }
