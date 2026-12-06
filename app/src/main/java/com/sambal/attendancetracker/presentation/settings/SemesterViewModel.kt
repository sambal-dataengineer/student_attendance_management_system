package com.sambal.attendancetracker.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.text.CleanNameResult
import com.sambal.attendancetracker.domain.text.TextHygiene
import com.sambal.attendancetracker.domain.usecase.StartNewSemester
import com.sambal.attendancetracker.domain.usecase.StartNewSemesterResult
import com.sambal.attendancetracker.domain.usecase.suggestNextSemesterName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SemesterNameError {
    EMPTY,
    TOO_LONG,
}

data class SemesterDialogDraft(
    val showNewSemesterDialog: Boolean = false,
    val showConfirmDialog: Boolean = false,
    val nameInput: String = "",
    val nameError: SemesterNameError? = null,
    val copyTimetable: Boolean = true,
    val isStarting: Boolean = false,
)

data class SemesterUiState(
    val isLoaded: Boolean = false,
    val currentSemester: Semester? = null,
    val pastSemesters: List<Semester> = emptyList(),
    val showNewSemesterDialog: Boolean = false,
    val showConfirmDialog: Boolean = false,
    val nameInput: String = "",
    val nameError: SemesterNameError? = null,
    val copyTimetable: Boolean = true,
    val isStarting: Boolean = false,
)

sealed interface SemesterEvent {
    data class ShowStarted(
        val semesterName: String,
    ) : SemesterEvent
}

@HiltViewModel
class SemesterViewModel
    @Inject
    constructor(
        semesterRepository: SemesterRepository,
        private val startNewSemester: StartNewSemester,
    ) : ViewModel() {
        private val draftFlow = MutableStateFlow(SemesterDialogDraft())
        private val eventsChannel = Channel<SemesterEvent>(Channel.BUFFERED)
        val events: Flow<SemesterEvent> = eventsChannel.receiveAsFlow()

        private var latestSemesters: List<Semester> = emptyList()

        val uiState: StateFlow<SemesterUiState> =
            combine(
                semesterRepository.observeActiveSemesters(),
                draftFlow,
            ) { semesters, draft ->
                latestSemesters = semesters
                val current = semesters.firstOrNull { it.isCurrent }
                val past = semesters.filter { !it.isCurrent }
                SemesterUiState(
                    isLoaded = true,
                    currentSemester = current,
                    pastSemesters = past,
                    showNewSemesterDialog = draft.showNewSemesterDialog,
                    showConfirmDialog = draft.showConfirmDialog,
                    nameInput = draft.nameInput,
                    nameError = draft.nameError,
                    copyTimetable = draft.copyTimetable,
                    isStarting = draft.isStarting,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = SemesterUiState(),
            )

        fun onOpenNewSemesterDialog() {
            val suggestedName = suggestNextSemesterName(latestSemesters)
            draftFlow.value =
                SemesterDialogDraft(
                    showNewSemesterDialog = true,
                    nameInput = suggestedName,
                    copyTimetable = true,
                )
        }

        fun onDismissDialogs() {
            if (draftFlow.value.isStarting) return
            draftFlow.value = SemesterDialogDraft()
        }

        fun onNameInputChange(raw: String) {
            draftFlow.update {
                it.copy(
                    nameInput = raw,
                    nameError = null,
                )
            }
        }

        fun onCopyTimetableChange(copy: Boolean) {
            draftFlow.update { it.copy(copyTimetable = copy) }
        }

        fun onContinueToConfirm() {
            val draft = draftFlow.value
            when (val clean = TextHygiene.cleanName(draft.nameInput)) {
                CleanNameResult.Empty ->
                    draftFlow.update { it.copy(nameError = SemesterNameError.EMPTY) }
                CleanNameResult.TooLong ->
                    draftFlow.update { it.copy(nameError = SemesterNameError.TOO_LONG) }
                is CleanNameResult.Valid ->
                    draftFlow.update {
                        it.copy(
                            showNewSemesterDialog = false,
                            showConfirmDialog = true,
                            nameInput = clean.clean,
                            nameError = null,
                        )
                    }
            }
        }

        fun onConfirmStartNewSemester() {
            val draft = draftFlow.value
            if (draft.isStarting) return
            viewModelScope.launch {
                draftFlow.update { it.copy(isStarting = true) }
                when (
                    val result =
                        startNewSemester(
                            rawName = draft.nameInput,
                            copyTimetable = draft.copyTimetable,
                        )
                ) {
                    is StartNewSemesterResult.Started -> {
                        draftFlow.value = SemesterDialogDraft()
                        eventsChannel.send(SemesterEvent.ShowStarted(result.semester.name))
                    }
                    StartNewSemesterResult.EmptyName ->
                        draftFlow.update {
                            it.copy(
                                isStarting = false,
                                showConfirmDialog = false,
                                showNewSemesterDialog = true,
                                nameError = SemesterNameError.EMPTY,
                            )
                        }
                    StartNewSemesterResult.NameTooLong ->
                        draftFlow.update {
                            it.copy(
                                isStarting = false,
                                showConfirmDialog = false,
                                showNewSemesterDialog = true,
                                nameError = SemesterNameError.TOO_LONG,
                            )
                        }
                }
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
