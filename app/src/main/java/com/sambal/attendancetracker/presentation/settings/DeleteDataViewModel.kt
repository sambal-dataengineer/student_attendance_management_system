package com.sambal.attendancetracker.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.data.local.NotificationPreferencesStore
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.BackgroundWorkCanceller
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.usecase.DeleteConfirmationValidator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeleteDataUiState(
    val confirmationInput: String = "",
    val isConfirmEnabled: Boolean = false,
    val isDeleting: Boolean = false,
)

sealed interface DeleteDataEvent {
    data object DeletedResetToOnboarding : DeleteDataEvent
}

@HiltViewModel
class DeleteDataViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val semesterRepository: SemesterRepository,
        private val onboardingProgressStore: OnboardingProgressStore,
        private val notificationPreferencesStore: NotificationPreferencesStore,
        private val backgroundWorkCanceller: BackgroundWorkCanceller,
        private val notificationCanceller: CheckInNotificationCanceller,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(DeleteDataUiState())
        val uiState: StateFlow<DeleteDataUiState> = _uiState.asStateFlow()

        private val eventsChannel = Channel<DeleteDataEvent>(Channel.BUFFERED)
        val events: Flow<DeleteDataEvent> = eventsChannel.receiveAsFlow()

        fun onConfirmationInputChange(raw: String) {
            if (_uiState.value.isDeleting) return
            val clamped = raw.take(DeleteConfirmationValidator.MAX_INPUT_LENGTH)
            _uiState.update {
                it.copy(
                    confirmationInput = clamped,
                    isConfirmEnabled = DeleteConfirmationValidator.isConfirmed(clamped),
                )
            }
        }

        fun onConfirmDeleteAll() {
            val state = _uiState.value
            if (state.isDeleting || !state.isConfirmEnabled) return

            viewModelScope.launch {
                _uiState.update { it.copy(isDeleting = true) }
                try {
                    backgroundWorkCanceller.cancelAll()
                    notificationCanceller.cancelAll()
                    onboardingProgressStore.reset()
                    notificationPreferencesStore.clear()
                    settingsRepository.clearAllData()
                    // Re-seed clean default settings and Semester 1 so the fresh onboarding flow starts ready.
                    settingsRepository.getSettings()
                    semesterRepository.getOrCreateCurrentSemester()
                    alarmScheduler.rescheduleNextAlarm()
                    eventsChannel.send(DeleteDataEvent.DeletedResetToOnboarding)
                } finally {
                    _uiState.update { it.copy(isDeleting = false) }
                }
            }
        }
    }
