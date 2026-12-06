package com.sambal.attendancetracker.presentation.timetable

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.attendance.WeightSuggestion
import com.sambal.attendancetracker.domain.attendance.suggestWeight
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.DuplicateSubjectException
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidationResult
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidator
import com.sambal.attendancetracker.domain.model.SlotLimitExceededException
import com.sambal.attendancetracker.domain.model.SlotOverlapException
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectLimitExceededException
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.SlotRange
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.schedule.TimeInputParser
import com.sambal.attendancetracker.domain.schedule.TimeInputResult
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.schedule.findOverlap
import com.sambal.attendancetracker.domain.text.CleanNameResult
import com.sambal.attendancetracker.domain.text.TextHygiene
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

private const val UNSELECTED_WEIGHT = -1
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2
private const val STOP_TIMEOUT_MS = 5_000L

enum class AddEditFocusSection {
    NONE,
    TIME,
    WEIGHT,
}

enum class TimeField {
    START,
    END,
}

enum class SubjectNameError {
    EMPTY,
    TOO_LONG,
}

enum class AddEditSaveError {
    SUBJECT_CAP_REACHED,
    DAILY_SLOT_CAP_REACHED,
    TOTAL_SLOT_CAP_REACHED,
    WEIGHT_REQUIRED,
    SUBJECT_REQUIRED,
}

data class OverlapConflictUi(
    val subjectName: String,
    val weekday: Int,
    val formattedRange: String,
)

data class AddEditClassUiState(
    val isLoaded: Boolean = false,
    val isEditing: Boolean = false,
    val focusSection: AddEditFocusSection = AddEditFocusSection.NONE,
    val weekday: Int = AppTime.MONDAY,
    val activeSubjects: List<SubjectWithBalance> = emptyList(),
    val editingSubjectName: String = "",
    val isNewSubject: Boolean = false,
    val selectedSubjectId: String? = null,
    val newSubjectName: String = "",
    val subjectNameError: SubjectNameError? = null,
    val duplicateSubjectMatch: Subject? = null,
    val isOpeningExpanded: Boolean = false,
    val openingAttendedInput: String = "",
    val openingTotalInput: String = "",
    val openingBalanceError: OpeningBalanceValidationResult? = null,
    val startTimeText: String = "",
    val endTimeText: String = "",
    val startTimeParse: TimeInputResult = TimeInputResult.Empty,
    val endTimeParse: TimeInputResult = TimeInputResult.Empty,
    val showStartTimeError: Boolean = false,
    val showEndTimeError: Boolean = false,
    val isEndBeforeOrEqualStart: Boolean = false,
    val overlapConflict: OverlapConflictUi? = null,
    val weightSuggestion: WeightSuggestion? = null,
    val selectedWeight: Int? = null,
    val saveError: AddEditSaveError? = null,
    val isSaving: Boolean = false,
) {
    val startTime: LocalTime?
        get() = (startTimeParse as? TimeInputResult.Parsed)?.time

    val endTime: LocalTime?
        get() = (endTimeParse as? TimeInputResult.Parsed)?.time

    val areBothTimesValid: Boolean
        get() = startTime != null && endTime != null && !isEndBeforeOrEqualStart

    val isSubjectReady: Boolean
        get() =
            when {
                isEditing -> selectedSubjectId != null
                !isNewSubject -> selectedSubjectId != null
                else ->
                    TextHygiene.cleanName(newSubjectName) is CleanNameResult.Valid &&
                        duplicateSubjectMatch == null
            }

    val isSaveEnabled: Boolean
        get() =
            isLoaded &&
                !isSaving &&
                areBothTimesValid &&
                overlapConflict == null &&
                isSubjectReady &&
                selectedWeight != null
}

sealed interface AddEditClassEvent {
    data object Saved : AddEditClassEvent
}

private data class FormInputSnapshot(
    val isNewSubject: Boolean,
    val selectedSubjectId: String?,
    val newSubjectName: String,
    val duplicateDismissed: Boolean,
    val isOpeningExpanded: Boolean,
    val openingAttended: String,
    val openingTotal: String,
    val startTimeText: String,
    val endTimeText: String,
    val startLeftAfterEdit: Boolean,
    val endLeftAfterEdit: Boolean,
    val selectedWeightRaw: Int,
    val userOverrodeWeight: Boolean,
)

private data class EphemeralValidationState(
    val isLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val subjectNameError: SubjectNameError? = null,
    val openingBalanceError: OpeningBalanceValidationResult? = null,
    val saveError: AddEditSaveError? = null,
    val explicitOverlap: OverlapConflictUi? = null,
    val startSaveAttempted: Boolean = false,
    val endSaveAttempted: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddEditClassViewModel
    @Inject
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val semesterRepository: SemesterRepository,
        private val subjectRepository: SubjectRepository,
        private val slotRepository: SlotRepository,
        settingsRepository: SettingsRepository,
        private val alarmScheduler: AlarmScheduler,
    ) : ViewModel() {
        val weekday: Int =
            (savedStateHandle.get<Int>(ARG_WEEKDAY) ?: AppTime.MONDAY)
                .coerceIn(AppTime.MONDAY, AppTime.SUNDAY)

        private val editingSlotId: String? = savedStateHandle.get<String>(ARG_SLOT_ID)

        private val focusSection: AddEditFocusSection =
            when (savedStateHandle.get<String>(ARG_FOCUS)) {
                FOCUS_TIME -> AddEditFocusSection.TIME
                FOCUS_WEIGHT -> AddEditFocusSection.WEIGHT
                else -> AddEditFocusSection.NONE
            }

        private val isNewSubjectFlow = savedStateHandle.getStateFlow(KEY_IS_NEW_SUBJECT, false)
        private val selectedSubjectIdFlow = savedStateHandle.getStateFlow<String?>(KEY_SELECTED_SUBJECT_ID, null)
        private val newSubjectNameFlow = savedStateHandle.getStateFlow(KEY_NEW_SUBJECT_NAME, "")
        private val duplicateDismissedFlow = savedStateHandle.getStateFlow(KEY_DUPLICATE_DISMISSED, false)
        private val openingExpandedFlow = savedStateHandle.getStateFlow(KEY_OPENING_EXPANDED, false)
        private val openingAttendedFlow = savedStateHandle.getStateFlow(KEY_OPENING_ATTENDED, "")
        private val openingTotalFlow = savedStateHandle.getStateFlow(KEY_OPENING_TOTAL, "")
        private val startTimeTextFlow = savedStateHandle.getStateFlow(KEY_START_TIME_TEXT, "")
        private val endTimeTextFlow = savedStateHandle.getStateFlow(KEY_END_TIME_TEXT, "")
        private val startLeftFlow = savedStateHandle.getStateFlow(KEY_START_LEFT_AFTER_EDIT, false)
        private val endLeftFlow = savedStateHandle.getStateFlow(KEY_END_LEFT_AFTER_EDIT, false)
        private val selectedWeightFlow = savedStateHandle.getStateFlow(KEY_SELECTED_WEIGHT, UNSELECTED_WEIGHT)
        private val userOverrodeWeightFlow = savedStateHandle.getStateFlow(KEY_USER_OVERRODE_WEIGHT, false)

        private val ephemeralState = MutableStateFlow(EphemeralValidationState())

        private val _events = MutableSharedFlow<AddEditClassEvent>()
        val events: SharedFlow<AddEditClassEvent> = _events.asSharedFlow()

        private val activeSubjectsFlow =
            semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
                if (semester == null) {
                    flowOf(emptyList())
                } else {
                    subjectRepository.observeActiveSubjects(semester.id)
                }
            }

        private val formSnapshotFlow =
            combine(
                combine(
                    isNewSubjectFlow,
                    selectedSubjectIdFlow,
                    newSubjectNameFlow,
                    duplicateDismissedFlow,
                ) { isNew, subjectId, name, dismissed ->
                    Quad(isNew, subjectId, name, dismissed)
                },
                combine(
                    openingExpandedFlow,
                    openingAttendedFlow,
                    openingTotalFlow,
                ) { expanded, attended, total ->
                    Triple(expanded, attended, total)
                },
                combine(
                    startTimeTextFlow,
                    endTimeTextFlow,
                    startLeftFlow,
                    endLeftFlow,
                ) { startText, endText, startLeft, endLeft ->
                    Quad(startText, endText, startLeft, endLeft)
                },
                combine(
                    selectedWeightFlow,
                    userOverrodeWeightFlow,
                ) { weight, overrode ->
                    weight to overrode
                },
            ) { subjectPart, openingPart, timePart, weightPart ->
                FormInputSnapshot(
                    isNewSubject = subjectPart.first,
                    selectedSubjectId = subjectPart.second,
                    newSubjectName = subjectPart.third,
                    duplicateDismissed = subjectPart.fourth,
                    isOpeningExpanded = openingPart.first,
                    openingAttended = openingPart.second,
                    openingTotal = openingPart.third,
                    startTimeText = timePart.first,
                    endTimeText = timePart.second,
                    startLeftAfterEdit = timePart.third,
                    endLeftAfterEdit = timePart.fourth,
                    selectedWeightRaw = weightPart.first,
                    userOverrodeWeight = weightPart.second,
                )
            }

        val uiState: StateFlow<AddEditClassUiState> =
            combine(
                formSnapshotFlow,
                activeSubjectsFlow,
                slotRepository.observeSlotsForWeekday(weekday),
                settingsRepository.observeSettings(),
                ephemeralState,
            ) { form, subjects, weekdaySlots, settings, ephemeral ->
                buildUiState(
                    form = form,
                    weekday = weekday,
                    editingSlotId = editingSlotId,
                    focusSection = focusSection,
                    subjects = subjects,
                    weekdaySlots = weekdaySlots,
                    periodMinutes = settings.periodMinutes,
                    ephemeral = ephemeral,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue =
                    AddEditClassUiState(
                        isEditing = editingSlotId != null,
                        focusSection = focusSection,
                        weekday = weekday,
                    ),
            )

        init {
            viewModelScope.launch {
                val semester = semesterRepository.getOrCreateCurrentSemester()
                val subjects = subjectRepository.observeActiveSubjects(semester.id).first()
                val weekdaySlots = slotRepository.getSlotsForWeekday(weekday)

                if (savedStateHandle.get<Boolean>(KEY_INITIALIZED) != true) {
                    initializeFormDefaults(
                        savedStateHandle = savedStateHandle,
                        editingSlotId = editingSlotId,
                        subjects = subjects,
                        weekdaySlots = weekdaySlots,
                    )
                    savedStateHandle[KEY_INITIALIZED] = true
                }
                ephemeralState.update { it.copy(isLoaded = true) }
            }
        }

        fun onSelectSubject(
            subjectId: String?,
            clearDraftName: Boolean = false,
        ) {
            if (editingSlotId != null) return
            savedStateHandle[KEY_IS_NEW_SUBJECT] = subjectId == null
            savedStateHandle[KEY_SELECTED_SUBJECT_ID] = subjectId
            if (clearDraftName) {
                savedStateHandle[KEY_NEW_SUBJECT_NAME] = ""
            }
            savedStateHandle[KEY_DUPLICATE_DISMISSED] = false
            ephemeralState.update { it.copy(subjectNameError = null, saveError = null) }
        }

        fun onNewSubjectNameChange(raw: String) {
            savedStateHandle[KEY_NEW_SUBJECT_NAME] = raw
            savedStateHandle[KEY_DUPLICATE_DISMISSED] = false
            val error =
                if (raw.isNotEmpty() && TextHygiene.cleanName(raw) == CleanNameResult.TooLong) {
                    SubjectNameError.TOO_LONG
                } else {
                    null
                }
            ephemeralState.update { it.copy(subjectNameError = error, saveError = null) }
        }

        fun onKeepEditingDuplicate() {
            savedStateHandle[KEY_DUPLICATE_DISMISSED] = true
        }

        fun onToggleOpeningExpanded() {
            savedStateHandle[KEY_OPENING_EXPANDED] = !openingExpandedFlow.value
            ephemeralState.update { it.copy(openingBalanceError = null) }
        }

        fun onOpeningInputsChange(
            attended: String,
            total: String,
        ) {
            savedStateHandle[KEY_OPENING_ATTENDED] = attended
            savedStateHandle[KEY_OPENING_TOTAL] = total
            ephemeralState.update { it.copy(openingBalanceError = null, saveError = null) }
        }

        fun onTimeTextChange(
            field: TimeField,
            raw: String,
        ) {
            val textKey = if (field == TimeField.START) KEY_START_TIME_TEXT else KEY_END_TIME_TEXT
            val leftKey = if (field == TimeField.START) KEY_START_LEFT_AFTER_EDIT else KEY_END_LEFT_AFTER_EDIT
            savedStateHandle[textKey] = raw
            savedStateHandle[leftKey] = false
            savedStateHandle[KEY_USER_OVERRODE_WEIGHT] = false
            savedStateHandle[KEY_SELECTED_WEIGHT] = UNSELECTED_WEIGHT
            ephemeralState.update {
                it.copy(
                    saveError = null,
                    explicitOverlap = null,
                    startSaveAttempted = if (field == TimeField.START) false else it.startSaveAttempted,
                    endSaveAttempted = if (field == TimeField.END) false else it.endSaveAttempted,
                )
            }
        }

        fun onTimeFocusLost(field: TimeField) {
            val leftKey = if (field == TimeField.START) KEY_START_LEFT_AFTER_EDIT else KEY_END_LEFT_AFTER_EDIT
            savedStateHandle[leftKey] = true
        }

        fun onTimePicked(
            field: TimeField,
            hour: Int,
            minute: Int,
        ) {
            val formatted = TimeFormatter.formatTime12Hour(LocalTime.of(hour, minute))
            onTimeTextChange(field, formatted)
        }

        fun onWeightSelected(weight: Int) {
            if (weight != WEIGHT_ONE && weight != WEIGHT_TWO) return
            savedStateHandle[KEY_SELECTED_WEIGHT] = weight
            savedStateHandle[KEY_USER_OVERRODE_WEIGHT] = true
            ephemeralState.update { it.copy(saveError = null) }
        }

        fun onSave() {
            ephemeralState.update { it.copy(startSaveAttempted = true, endSaveAttempted = true) }
            val current = uiState.value
            val start = current.startTime
            val end = current.endTime
            val chosenWeight = current.selectedWeight
            val timesReady =
                current.isLoaded &&
                    !current.isSaving &&
                    start != null &&
                    end != null &&
                    !current.isEndBeforeOrEqualStart &&
                    current.overlapConflict == null
            if (!timesReady) return

            if (chosenWeight == null) {
                ephemeralState.update { it.copy(saveError = AddEditSaveError.WEIGHT_REQUIRED) }
                return
            }

            val subjectValid =
                editingSlotId != null ||
                    validateSubjectBeforeSave(current, savedStateHandle, ephemeralState)
            val opening =
                if (subjectValid) {
                    validateOpeningForSave(current, editingSlotId, ephemeralState)
                } else {
                    null
                }
            if (opening != null) {
                persistClassSlot(
                    scope = viewModelScope,
                    weekday = weekday,
                    editingSlotId = editingSlotId,
                    state = current,
                    timeRange = TimeRange(requireNotNull(start), requireNotNull(end)),
                    weight = chosenWeight,
                    opening = opening,
                    semesterRepository = semesterRepository,
                    subjectRepository = subjectRepository,
                    slotRepository = slotRepository,
                    alarmScheduler = alarmScheduler,
                    savedStateHandle = savedStateHandle,
                    ephemeralState = ephemeralState,
                    onSaved = { _events.emit(AddEditClassEvent.Saved) },
                )
            }
        }

        private data class Quad<A, B, C, D>(
            val first: A,
            val second: B,
            val third: C,
            val fourth: D,
        )

        companion object {
            const val ARG_WEEKDAY = "weekday"
            const val ARG_SLOT_ID = "slotId"
            const val ARG_FOCUS = "focus"
            const val FOCUS_TIME = "time"
            const val FOCUS_WEIGHT = "weight"

            internal const val KEY_INITIALIZED = "form_initialized"
            internal const val KEY_IS_NEW_SUBJECT = "form_is_new_subject"
            internal const val KEY_SELECTED_SUBJECT_ID = "form_selected_subject_id"
            internal const val KEY_NEW_SUBJECT_NAME = "form_new_subject_name"
            internal const val KEY_DUPLICATE_DISMISSED = "form_duplicate_dismissed"
            internal const val KEY_OPENING_EXPANDED = "form_opening_expanded"
            internal const val KEY_OPENING_ATTENDED = "form_opening_attended"
            internal const val KEY_OPENING_TOTAL = "form_opening_total"
            internal const val KEY_START_TIME_TEXT = "form_start_time_text"
            internal const val KEY_END_TIME_TEXT = "form_end_time_text"
            internal const val KEY_START_LEFT_AFTER_EDIT = "form_start_left_after_edit"
            internal const val KEY_END_LEFT_AFTER_EDIT = "form_end_left_after_edit"
            internal const val KEY_SELECTED_WEIGHT = "form_selected_weight"
            internal const val KEY_USER_OVERRODE_WEIGHT = "form_user_overrode_weight"
        }
    }

private fun initializeFormDefaults(
    savedStateHandle: SavedStateHandle,
    editingSlotId: String?,
    subjects: List<SubjectWithBalance>,
    weekdaySlots: List<ClassSlot>,
) {
    val existingSlot = editingSlotId?.let { id -> weekdaySlots.firstOrNull { it.id == id } }
    if (existingSlot != null) {
        savedStateHandle[AddEditClassViewModel.KEY_IS_NEW_SUBJECT] = false
        savedStateHandle[AddEditClassViewModel.KEY_SELECTED_SUBJECT_ID] = existingSlot.subjectId
        savedStateHandle[AddEditClassViewModel.KEY_START_TIME_TEXT] =
            TimeFormatter.formatTime12Hour(existingSlot.timeRange.start)
        savedStateHandle[AddEditClassViewModel.KEY_END_TIME_TEXT] =
            TimeFormatter.formatTime12Hour(existingSlot.timeRange.end)
        savedStateHandle[AddEditClassViewModel.KEY_SELECTED_WEIGHT] = existingSlot.weight
        savedStateHandle[AddEditClassViewModel.KEY_USER_OVERRODE_WEIGHT] = true
    } else {
        savedStateHandle[AddEditClassViewModel.KEY_IS_NEW_SUBJECT] = subjects.isEmpty()
        savedStateHandle[AddEditClassViewModel.KEY_SELECTED_SUBJECT_ID] = null
        savedStateHandle[AddEditClassViewModel.KEY_START_TIME_TEXT] = ""
        savedStateHandle[AddEditClassViewModel.KEY_END_TIME_TEXT] = ""
        savedStateHandle[AddEditClassViewModel.KEY_SELECTED_WEIGHT] = UNSELECTED_WEIGHT
        savedStateHandle[AddEditClassViewModel.KEY_USER_OVERRODE_WEIGHT] = false
    }
    savedStateHandle[AddEditClassViewModel.KEY_START_LEFT_AFTER_EDIT] = false
    savedStateHandle[AddEditClassViewModel.KEY_END_LEFT_AFTER_EDIT] = false
}

private fun buildUiState(
    form: FormInputSnapshot,
    weekday: Int,
    editingSlotId: String?,
    focusSection: AddEditFocusSection,
    subjects: List<SubjectWithBalance>,
    weekdaySlots: List<ClassSlot>,
    periodMinutes: Int,
    ephemeral: EphemeralValidationState,
): AddEditClassUiState {
    val startParse = TimeInputParser.parse(form.startTimeText)
    val endParse = TimeInputParser.parse(form.endTimeText)
    val startTime = (startParse as? TimeInputResult.Parsed)?.time
    val endTime = (endParse as? TimeInputResult.Parsed)?.time
    val isEndBeforeOrEqualStart = startTime != null && endTime != null && !endTime.isAfter(startTime)
    val subjectsById = subjects.associate { it.subject.id to it.subject.name }

    val overlapConflict =
        if (startTime == null || endTime == null || isEndBeforeOrEqualStart) {
            null
        } else {
            val slotRanges =
                weekdaySlots.mapNotNull { slot ->
                    val label = subjectsById[slot.subjectId] ?: return@mapNotNull null
                    SlotRange(id = slot.id, subjectLabel = label, range = slot.timeRange)
                }
            findOverlap(TimeRange(startTime, endTime), slotRanges, ignoreId = editingSlotId)?.let { conflict ->
                OverlapConflictUi(
                    subjectName = conflict.subjectLabel,
                    weekday = weekday,
                    formattedRange = TimeFormatter.formatRange12Hour(conflict.range),
                )
            } ?: ephemeral.explicitOverlap
        }

    val weightSuggestion =
        if (startTime == null || endTime == null || isEndBeforeOrEqualStart) {
            null
        } else {
            suggestWeight(TimeRange(startTime, endTime).durationMinutes, periodMinutes)
        }

    return AddEditClassUiState(
        isLoaded = ephemeral.isLoaded,
        isEditing = editingSlotId != null,
        focusSection = focusSection,
        weekday = weekday,
        activeSubjects = subjects,
        editingSubjectName = form.selectedSubjectId?.let { subjectsById[it] }.orEmpty(),
        isNewSubject = form.isNewSubject,
        selectedSubjectId = form.selectedSubjectId,
        newSubjectName = form.newSubjectName,
        subjectNameError = ephemeral.subjectNameError,
        duplicateSubjectMatch = findDuplicateMatch(editingSlotId, form, subjects),
        isOpeningExpanded = form.isOpeningExpanded,
        openingAttendedInput = form.openingAttended,
        openingTotalInput = form.openingTotal,
        openingBalanceError = ephemeral.openingBalanceError,
        startTimeText = form.startTimeText,
        endTimeText = form.endTimeText,
        startTimeParse = startParse,
        endTimeParse = endParse,
        showStartTimeError = shouldShowTimeError(startParse, form.startLeftAfterEdit, ephemeral.startSaveAttempted),
        showEndTimeError = shouldShowTimeError(endParse, form.endLeftAfterEdit, ephemeral.endSaveAttempted),
        isEndBeforeOrEqualStart = isEndBeforeOrEqualStart,
        overlapConflict = overlapConflict,
        weightSuggestion = weightSuggestion,
        selectedWeight = resolveEffectiveWeight(form, weightSuggestion),
        saveError = ephemeral.saveError,
        isSaving = ephemeral.isSaving,
    )
}

private fun shouldShowTimeError(
    parseResult: TimeInputResult,
    leftAfterEdit: Boolean,
    saveAttempted: Boolean,
): Boolean =
    when (parseResult) {
        is TimeInputResult.Parsed -> false
        TimeInputResult.Invalid -> leftAfterEdit || saveAttempted
        TimeInputResult.Empty -> saveAttempted
    }

private fun resolveEffectiveWeight(
    form: FormInputSnapshot,
    suggestion: WeightSuggestion?,
): Int? =
    if (form.userOverrodeWeight) {
        form.selectedWeightRaw.takeIf { it == WEIGHT_ONE || it == WEIGHT_TWO }
    } else {
        when (suggestion) {
            is WeightSuggestion.Suggested -> suggestion.weight
            WeightSuggestion.NeedsChoice ->
                form.selectedWeightRaw.takeIf { it == WEIGHT_ONE || it == WEIGHT_TWO }
            null -> null
        }
    }

private fun findDuplicateMatch(
    editingSlotId: String?,
    form: FormInputSnapshot,
    subjects: List<SubjectWithBalance>,
): Subject? {
    val cleaned =
        if (editingSlotId == null && form.isNewSubject && !form.duplicateDismissed) {
            TextHygiene.cleanName(form.newSubjectName) as? CleanNameResult.Valid
        } else {
            null
        }
    return cleaned?.let { valid ->
        subjects.firstOrNull { it.subject.nameKey == valid.nameKey }?.subject
    }
}

private fun validateSubjectBeforeSave(
    current: AddEditClassUiState,
    savedStateHandle: SavedStateHandle,
    ephemeralState: MutableStateFlow<EphemeralValidationState>,
): Boolean {
    if (!current.isNewSubject) {
        val hasSelection = current.selectedSubjectId != null
        if (!hasSelection) {
            ephemeralState.update { it.copy(saveError = AddEditSaveError.SUBJECT_REQUIRED) }
        }
        return hasSelection
    }

    return when (val cleaned = TextHygiene.cleanName(current.newSubjectName)) {
        CleanNameResult.Empty -> {
            ephemeralState.update { it.copy(subjectNameError = SubjectNameError.EMPTY) }
            false
        }
        CleanNameResult.TooLong -> {
            ephemeralState.update { it.copy(subjectNameError = SubjectNameError.TOO_LONG) }
            false
        }
        is CleanNameResult.Valid -> {
            val hasDuplicate = current.activeSubjects.any { it.subject.nameKey == cleaned.nameKey }
            if (hasDuplicate) {
                savedStateHandle[AddEditClassViewModel.KEY_DUPLICATE_DISMISSED] = false
            }
            !hasDuplicate
        }
    }
}

private fun validateOpeningForSave(
    current: AddEditClassUiState,
    editingSlotId: String?,
    ephemeralState: MutableStateFlow<EphemeralValidationState>,
): OpeningBalanceValidationResult.Valid? {
    if (editingSlotId != null || !current.isNewSubject || !current.isOpeningExpanded) {
        return OpeningBalanceValidationResult.Valid(attended = 0, total = 0, isProvided = false)
    }
    val result =
        OpeningBalanceValidator.validate(
            rawAttended = current.openingAttendedInput,
            rawTotal = current.openingTotalInput,
            allowBothBlank = true,
        )
    return if (result is OpeningBalanceValidationResult.Valid) {
        result
    } else {
        ephemeralState.update { it.copy(openingBalanceError = result) }
        null
    }
}

private fun persistClassSlot(
    scope: kotlinx.coroutines.CoroutineScope,
    weekday: Int,
    editingSlotId: String?,
    state: AddEditClassUiState,
    timeRange: TimeRange,
    weight: Int,
    opening: OpeningBalanceValidationResult.Valid,
    semesterRepository: SemesterRepository,
    subjectRepository: SubjectRepository,
    slotRepository: SlotRepository,
    alarmScheduler: AlarmScheduler,
    savedStateHandle: SavedStateHandle,
    ephemeralState: MutableStateFlow<EphemeralValidationState>,
    onSaved: suspend () -> Unit,
) {
    scope.launch {
        ephemeralState.update { it.copy(isSaving = true, saveError = null, explicitOverlap = null) }
        try {
            if (editingSlotId != null) {
                slotRepository.updateSlot(editingSlotId, weekday, timeRange, weight)
            } else {
                val subjectId =
                    if (state.isNewSubject) {
                        val semester = semesterRepository.getOrCreateCurrentSemester()
                        subjectRepository
                            .createSubject(semester.id, state.newSubjectName, opening.attended, opening.total)
                            .subject.id
                    } else {
                        requireNotNull(state.selectedSubjectId)
                    }
                slotRepository.createSlot(subjectId, weekday, timeRange, weight)
            }
            alarmScheduler.rescheduleNextAlarm()
            onSaved()
        } catch (_: DuplicateSubjectException) {
            savedStateHandle[AddEditClassViewModel.KEY_DUPLICATE_DISMISSED] = false
        } catch (_: SubjectLimitExceededException) {
            ephemeralState.update { it.copy(saveError = AddEditSaveError.SUBJECT_CAP_REACHED) }
        } catch (error: SlotLimitExceededException) {
            ephemeralState.update { it.copy(saveError = mapSlotCapError(error)) }
        } catch (error: SlotOverlapException) {
            ephemeralState.update { it.copy(explicitOverlap = error.toOverlapConflictUi(weekday)) }
        } finally {
            ephemeralState.update { it.copy(isSaving = false) }
        }
    }
}

private fun mapSlotCapError(error: SlotLimitExceededException): AddEditSaveError =
    if (error.message?.contains("single day", ignoreCase = true) == true ||
        error.message?.contains("12") == true
    ) {
        AddEditSaveError.DAILY_SLOT_CAP_REACHED
    } else {
        AddEditSaveError.TOTAL_SLOT_CAP_REACHED
    }

private fun SlotOverlapException.toOverlapConflictUi(weekday: Int): OverlapConflictUi =
    OverlapConflictUi(
        subjectName = conflictingSlot.subjectLabel,
        weekday = weekday,
        formattedRange = TimeFormatter.formatRange12Hour(conflictingSlot.range),
    )
