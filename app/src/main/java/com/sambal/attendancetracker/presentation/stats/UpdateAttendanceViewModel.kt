package com.sambal.attendancetracker.presentation.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.attendance.OpeningFromPortalResult
import com.sambal.attendancetracker.domain.attendance.openingFromPortal
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.usecase.ObservePortalSubjects
import com.sambal.attendancetracker.domain.usecase.PortalSubjectItem
import com.sambal.attendancetracker.domain.usecase.UpdateSubjectFromPortal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val KEY_EDITING_SUBJECT_ID = "update_editing_subject_id"
private const val KEY_ATTENDED_INPUT = "update_attended_input"
private const val KEY_TOTAL_INPUT = "update_total_input"
private const val STOP_TIMEOUT_MS = 5_000L

enum class UpdateValidationError {
    ATTENDED_EXCEEDS_TOTAL,
    TOTAL_BELOW_TRACKED,
    ATTENDED_BELOW_TRACKED,
    DONT_ADD_UP,
}

data class UpdateDialogUiState(
    val subjectId: String,
    val subjectName: String,
    val trackedCount: AttendanceCount,
    val attendedInput: String,
    val totalInput: String,
    val validationError: UpdateValidationError?,
    val canSave: Boolean,
    val isSaving: Boolean,
)

data class UpdateAttendanceUiState(
    val isLoaded: Boolean = false,
    val subjects: List<PortalSubjectItem> = emptyList(),
    val dialog: UpdateDialogUiState? = null,
)

sealed interface UpdateAttendanceEvent {
    data object ShowUpdated : UpdateAttendanceEvent
}

@HiltViewModel
class UpdateAttendanceViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        observePortalSubjects: ObservePortalSubjects,
        private val updateSubjectFromPortal: UpdateSubjectFromPortal,
    ) : ViewModel() {
        private val editingSubjectIdFlow = savedStateHandle.getStateFlow<String?>(KEY_EDITING_SUBJECT_ID, null)
        private val attendedInputFlow = savedStateHandle.getStateFlow(KEY_ATTENDED_INPUT, "")
        private val totalInputFlow = savedStateHandle.getStateFlow(KEY_TOTAL_INPUT, "")
        private val isSavingFlow = MutableStateFlow(false)

        private val _events = MutableSharedFlow<UpdateAttendanceEvent>(extraBufferCapacity = 4)
        val events: SharedFlow<UpdateAttendanceEvent> = _events.asSharedFlow()

        val uiState: StateFlow<UpdateAttendanceUiState> =
            combine(
                observePortalSubjects(),
                editingSubjectIdFlow,
                attendedInputFlow,
                totalInputFlow,
                isSavingFlow,
            ) { subjects, editingId, attendedInput, totalInput, isSaving ->
                val target = editingId?.let { id -> subjects.firstOrNull { it.subjectId == id } }
                val dialog =
                    target?.let { subject ->
                        buildDialogState(
                            subject = subject,
                            attendedInput = attendedInput,
                            totalInput = totalInput,
                            isSaving = isSaving,
                        )
                    }
                UpdateAttendanceUiState(
                    isLoaded = true,
                    subjects = subjects,
                    dialog = dialog,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UpdateAttendanceUiState(),
            )

        fun onSubjectTapped(item: PortalSubjectItem) {
            savedStateHandle[KEY_EDITING_SUBJECT_ID] = item.subjectId
            savedStateHandle[KEY_ATTENDED_INPUT] = item.combinedCount.attended.toString()
            savedStateHandle[KEY_TOTAL_INPUT] = item.combinedCount.total.toString()
        }

        fun onAttendedInputChanged(value: String) {
            savedStateHandle[KEY_ATTENDED_INPUT] = value
        }

        fun onTotalInputChanged(value: String) {
            savedStateHandle[KEY_TOTAL_INPUT] = value
        }

        fun onDismissDialog() {
            if (isSavingFlow.value) return
            clearDialogState()
        }

        fun onSave() {
            val saveRequest = resolveSaveRequest()
            if (saveRequest != null) {
                isSavingFlow.value = true
                viewModelScope.launch {
                    try {
                        val result =
                            updateSubjectFromPortal(
                                subjectId = saveRequest.subjectId,
                                portalAttended = saveRequest.attended,
                                portalTotal = saveRequest.total,
                                trackedCount = saveRequest.trackedCount,
                            )
                        if (result is OpeningFromPortalResult.Valid) {
                            clearDialogState()
                            _events.emit(UpdateAttendanceEvent.ShowUpdated)
                        }
                    } finally {
                        isSavingFlow.value = false
                    }
                }
            }
        }

        private fun resolveSaveRequest(): PortalSaveRequest? {
            val currentDialog = uiState.value.dialog
            val attended = currentDialog?.attendedInput?.trim()?.toIntOrNull()
            val total = currentDialog?.totalInput?.trim()?.toIntOrNull()
            val ready = currentDialog != null && currentDialog.canSave && !isSavingFlow.value
            return if (ready && attended != null && total != null) {
                PortalSaveRequest(
                    subjectId = currentDialog.subjectId,
                    attended = attended,
                    total = total,
                    trackedCount = currentDialog.trackedCount,
                )
            } else {
                null
            }
        }

        private data class PortalSaveRequest(
            val subjectId: String,
            val attended: Int,
            val total: Int,
            val trackedCount: AttendanceCount,
        )

        private fun clearDialogState() {
            savedStateHandle[KEY_EDITING_SUBJECT_ID] = null
            savedStateHandle[KEY_ATTENDED_INPUT] = ""
            savedStateHandle[KEY_TOTAL_INPUT] = ""
        }

        private fun buildDialogState(
            subject: PortalSubjectItem,
            attendedInput: String,
            totalInput: String,
            isSaving: Boolean,
        ): UpdateDialogUiState {
            val attended = attendedInput.trim().toIntOrNull()
            val total = totalInput.trim().toIntOrNull()
            val validationError =
                if (attended == null || total == null) {
                    null
                } else {
                    when (openingFromPortal(attended, total, subject.trackedCount)) {
                        is OpeningFromPortalResult.Valid -> null
                        OpeningFromPortalResult.PortalAttendedExceedsTotal ->
                            UpdateValidationError.ATTENDED_EXCEEDS_TOTAL
                        OpeningFromPortalResult.PortalTotalBelowTracked ->
                            UpdateValidationError.TOTAL_BELOW_TRACKED
                        OpeningFromPortalResult.PortalAttendedBelowTracked ->
                            UpdateValidationError.ATTENDED_BELOW_TRACKED
                        OpeningFromPortalResult.OpeningAttendedExceedsTotal ->
                            UpdateValidationError.DONT_ADD_UP
                    }
                }
            val canSave = !isSaving && attended != null && total != null && validationError == null
            return UpdateDialogUiState(
                subjectId = subject.subjectId,
                subjectName = subject.subjectName,
                trackedCount = subject.trackedCount,
                attendedInput = attendedInput,
                totalInput = totalInput,
                validationError = validationError,
                canSave = canSave,
                isSaving = isSaving,
            )
        }
    }
