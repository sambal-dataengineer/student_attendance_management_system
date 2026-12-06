package com.sambal.attendancetracker.presentation.timetable

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.attendance.WeightSuggestion
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.schedule.TimeInputResult
import com.sambal.attendancetracker.presentation.components.OpeningBalanceFields
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalTime

private val SCREEN_PADDING = 20.dp
private val SECTION_GAP = 16.dp
private val SMALL_GAP = 8.dp
private val PREVIEW_NOTE_GAP = 6.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private val BACK_BUTTON_SIZE = 48.dp
private val CARD_PADDING = 16.dp
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2
private const val DEFAULT_PICKER_HOUR = 9
private const val DEFAULT_PICKER_MINUTE = 0

const val TEST_TAG_SUBJECT_NAME_INPUT = "add_edit_subject_name_input"
const val TEST_TAG_START_TIME_INPUT = "add_edit_start_time_input"
const val TEST_TAG_END_TIME_INPUT = "add_edit_end_time_input"
const val TEST_TAG_START_TIME_PREVIEW = "add_edit_start_time_preview"
const val TEST_TAG_END_TIME_PREVIEW = "add_edit_end_time_preview"
const val TEST_TAG_START_TIME_PICKER_BUTTON = "add_edit_start_time_picker_button"
const val TEST_TAG_END_TIME_PICKER_BUTTON = "add_edit_end_time_picker_button"
const val TEST_TAG_SAVE_CLASS_BUTTON = "add_edit_save_button"

@Composable
fun AddEditClassRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AddEditClassViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AddEditClassEvent.Saved -> onNavigateBack()
            }
        }
    }

    AddEditClassScreen(
        state = uiState,
        onNavigateBack = onNavigateBack,
        onSelectExistingSubject = { viewModel.onSelectSubject(it) },
        onSelectNewSubjectMode = { viewModel.onSelectSubject(null) },
        onNewSubjectNameChange = viewModel::onNewSubjectNameChange,
        onUseExistingDuplicate = { viewModel.onSelectSubject(it, clearDraftName = true) },
        onKeepEditingDuplicate = viewModel::onKeepEditingDuplicate,
        onToggleOpeningExpanded = viewModel::onToggleOpeningExpanded,
        onOpeningAttendedChange = { viewModel.onOpeningInputsChange(it, uiState.openingTotalInput) },
        onOpeningTotalChange = { viewModel.onOpeningInputsChange(uiState.openingAttendedInput, it) },
        onTimeTextChange = viewModel::onTimeTextChange,
        onTimeFocusLost = viewModel::onTimeFocusLost,
        onTimePicked = viewModel::onTimePicked,
        onWeightSelected = viewModel::onWeightSelected,
        onSave = viewModel::onSave,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditClassScreen(
    state: AddEditClassUiState,
    onNavigateBack: () -> Unit,
    onSelectExistingSubject: (String) -> Unit,
    onSelectNewSubjectMode: () -> Unit,
    onNewSubjectNameChange: (String) -> Unit,
    onUseExistingDuplicate: (String) -> Unit,
    onKeepEditingDuplicate: () -> Unit,
    onToggleOpeningExpanded: () -> Unit,
    onOpeningAttendedChange: (String) -> Unit,
    onOpeningTotalChange: (String) -> Unit,
    onTimeTextChange: (TimeField, String) -> Unit,
    onTimeFocusLost: (TimeField) -> Unit,
    onTimePicked: (TimeField, Int, Int) -> Unit,
    onWeightSelected: (Int) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activePickerField by remember { mutableStateOf<TimeField?>(null) }
    val timeBringIntoView = remember { BringIntoViewRequester() }
    val weightBringIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(state.isLoaded, state.focusSection) {
        if (!state.isLoaded) return@LaunchedEffect
        when (state.focusSection) {
            AddEditFocusSection.TIME -> timeBringIntoView.bringIntoView()
            AddEditFocusSection.WEIGHT -> weightBringIntoView.bringIntoView()
            AddEditFocusSection.NONE -> Unit
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text =
                            stringResource(
                                if (state.isEditing) R.string.edit_class_title else R.string.add_class_title,
                            ),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(BACK_BUTTON_SIZE),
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
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .padding(horizontal = SCREEN_PADDING, vertical = SECTION_GAP),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.add_edit_day_label,
                            stringResource(weekdayFullNameRes(state.weekday)),
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                Spacer(modifier = Modifier.height(SECTION_GAP))
                SubjectSection(
                    state = state,
                    onSelectExistingSubject = onSelectExistingSubject,
                    onSelectNewSubjectMode = onSelectNewSubjectMode,
                    onNewSubjectNameChange = onNewSubjectNameChange,
                    onUseExistingDuplicate = onUseExistingDuplicate,
                    onKeepEditingDuplicate = onKeepEditingDuplicate,
                    onToggleOpeningExpanded = onToggleOpeningExpanded,
                    onOpeningAttendedChange = onOpeningAttendedChange,
                    onOpeningTotalChange = onOpeningTotalChange,
                )

                Spacer(modifier = Modifier.height(SECTION_GAP))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(SECTION_GAP))

                TimeSection(
                    state = state,
                    onTimeTextChange = onTimeTextChange,
                    onTimeFocusLost = onTimeFocusLost,
                    onOpenPicker = { activePickerField = it },
                    modifier = Modifier.bringIntoViewRequester(timeBringIntoView),
                )

                if (state.areBothTimesValid) {
                    Spacer(modifier = Modifier.height(SECTION_GAP))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(SECTION_GAP))

                    WeightSection(
                        state = state,
                        onWeightSelected = onWeightSelected,
                        modifier = Modifier.bringIntoViewRequester(weightBringIntoView),
                    )
                }

                state.saveError?.let { error ->
                    Spacer(modifier = Modifier.height(SECTION_GAP))
                    Text(
                        text = error.toMessage(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            Button(
                onClick = onSave,
                enabled = state.isSaveEnabled,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_SAVE_CLASS_BUTTON),
            ) {
                Text(text = stringResource(R.string.add_edit_save))
            }
        }
    }

    activePickerField?.let { field ->
        val fallbackTime = LocalTime.of(DEFAULT_PICKER_HOUR, DEFAULT_PICKER_MINUTE)
        val initialTime =
            when (field) {
                TimeField.START -> state.startTime ?: fallbackTime
                TimeField.END -> state.endTime ?: fallbackTime
            }
        MaterialTimePickerDialog(
            initialTime = initialTime,
            onDismiss = { activePickerField = null },
            onConfirm = { hour, minute ->
                onTimePicked(field, hour, minute)
                activePickerField = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectSection(
    state: AddEditClassUiState,
    onSelectExistingSubject: (String) -> Unit,
    onSelectNewSubjectMode: () -> Unit,
    onNewSubjectNameChange: (String) -> Unit,
    onUseExistingDuplicate: (String) -> Unit,
    onKeepEditingDuplicate: () -> Unit,
    onToggleOpeningExpanded: () -> Unit,
    onOpeningAttendedChange: (String) -> Unit,
    onOpeningTotalChange: (String) -> Unit,
) {
    Text(
        text = stringResource(R.string.add_edit_subject_section),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(modifier = Modifier.height(SMALL_GAP))

    if (state.isEditing) {
        Text(
            text = state.editingSubjectName,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        return
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(SMALL_GAP),
        verticalArrangement = Arrangement.spacedBy(SMALL_GAP),
        modifier = Modifier.fillMaxWidth(),
    ) {
        state.activeSubjects.forEach { item ->
            FilterChip(
                selected = !state.isNewSubject && state.selectedSubjectId == item.subject.id,
                onClick = { onSelectExistingSubject(item.subject.id) },
                label = { Text(text = item.subject.name) },
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            )
        }
        FilterChip(
            selected = state.isNewSubject,
            onClick = onSelectNewSubjectMode,
            label = { Text(text = stringResource(R.string.add_edit_new_subject_chip)) },
            modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
        )
    }

    if (state.isNewSubject) {
        Spacer(modifier = Modifier.height(SMALL_GAP))
        val nameErrorText =
            when (state.subjectNameError) {
                SubjectNameError.EMPTY -> stringResource(R.string.subject_error_empty)
                SubjectNameError.TOO_LONG -> stringResource(R.string.subject_error_too_long)
                null -> null
            }
        OutlinedTextField(
            value = state.newSubjectName,
            onValueChange = onNewSubjectNameChange,
            label = { Text(text = stringResource(R.string.add_edit_subject_name_label)) },
            placeholder = { Text(text = stringResource(R.string.add_edit_subject_name_placeholder)) },
            isError = nameErrorText != null,
            supportingText =
                nameErrorText?.let { msg ->
                    { Text(text = msg, color = MaterialTheme.colorScheme.error) }
                },
            singleLine = true,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag(TEST_TAG_SUBJECT_NAME_INPUT),
        )

        state.duplicateSubjectMatch?.let { existing ->
            Spacer(modifier = Modifier.height(SMALL_GAP))
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
            ) {
                Column(modifier = Modifier.padding(CARD_PADDING)) {
                    Text(
                        text = stringResource(R.string.subject_duplicate_prompt, existing.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(modifier = Modifier.height(SMALL_GAP))
                    Row(horizontalArrangement = Arrangement.spacedBy(SMALL_GAP)) {
                        Button(
                            onClick = { onUseExistingDuplicate(existing.id) },
                            modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                        ) {
                            Text(text = stringResource(R.string.subject_duplicate_use_existing))
                        }
                        OutlinedButton(
                            onClick = onKeepEditingDuplicate,
                            modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                        ) {
                            Text(text = stringResource(R.string.subject_duplicate_keep_editing))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(SMALL_GAP))
        TextButton(
            onClick = onToggleOpeningExpanded,
            modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
        ) {
            Text(text = stringResource(R.string.add_edit_opening_toggle))
        }
        AnimatedVisibility(visible = state.isOpeningExpanded) {
            OpeningBalanceFields(
                attendedInput = state.openingAttendedInput,
                totalInput = state.openingTotalInput,
                validationError = state.openingBalanceError,
                onAttendedChange = onOpeningAttendedChange,
                onTotalChange = onOpeningTotalChange,
                modifier = Modifier.padding(top = SMALL_GAP),
            )
        }
    }
}

@Composable
private fun TimeSection(
    state: AddEditClassUiState,
    onTimeTextChange: (TimeField, String) -> Unit,
    onTimeFocusLost: (TimeField) -> Unit,
    onOpenPicker: (TimeField) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val endFocusRequester = remember { FocusRequester() }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.add_edit_time_section),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(SMALL_GAP))

        TimeInputField(
            value = state.startTimeText,
            parseResult = state.startTimeParse,
            showError = state.showStartTimeError,
            label = stringResource(R.string.add_edit_start_time_label),
            placeholder = stringResource(R.string.add_edit_start_time_placeholder),
            imeAction = ImeAction.Next,
            keyboardActions = KeyboardActions(onNext = { endFocusRequester.requestFocus() }),
            onValueChange = { onTimeTextChange(TimeField.START, it) },
            onFocusLost = { onTimeFocusLost(TimeField.START) },
            onOpenPicker = { onOpenPicker(TimeField.START) },
            inputTag = TEST_TAG_START_TIME_INPUT,
            previewTag = TEST_TAG_START_TIME_PREVIEW,
            pickerButtonTag = TEST_TAG_START_TIME_PICKER_BUTTON,
        )

        Spacer(modifier = Modifier.height(SMALL_GAP))

        TimeInputField(
            value = state.endTimeText,
            parseResult = state.endTimeParse,
            showError = state.showEndTimeError,
            label = stringResource(R.string.add_edit_end_time_label),
            placeholder = stringResource(R.string.add_edit_end_time_placeholder),
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            onValueChange = { onTimeTextChange(TimeField.END, it) },
            onFocusLost = { onTimeFocusLost(TimeField.END) },
            onOpenPicker = { onOpenPicker(TimeField.END) },
            inputTag = TEST_TAG_END_TIME_INPUT,
            previewTag = TEST_TAG_END_TIME_PREVIEW,
            pickerButtonTag = TEST_TAG_END_TIME_PICKER_BUTTON,
            modifier = Modifier.focusRequester(endFocusRequester),
        )

        if (state.isEndBeforeOrEqualStart) {
            Spacer(modifier = Modifier.height(SMALL_GAP))
            Text(
                text = stringResource(R.string.time_error_end_before_start),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        state.overlapConflict?.let { conflict ->
            Spacer(modifier = Modifier.height(SMALL_GAP))
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.slot_overlap_warning,
                            conflict.subjectName,
                            stringResource(weekdayFullNameRes(conflict.weekday)),
                            conflict.formattedRange,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(CARD_PADDING),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeInputField(
    value: String,
    parseResult: TimeInputResult,
    showError: Boolean,
    label: String,
    placeholder: String,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
    onValueChange: (String) -> Unit,
    onFocusLost: () -> Unit,
    onOpenPicker: () -> Unit,
    inputTag: String,
    previewTag: String,
    pickerButtonTag: String,
    modifier: Modifier = Modifier,
) {
    var hadFocus by remember { mutableStateOf(false) }
    val parsed = parseResult as? TimeInputResult.Parsed

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(text = label) },
        placeholder = { Text(text = placeholder) },
        singleLine = true,
        isError = showError,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = imeAction,
            ),
        keyboardActions = keyboardActions,
        trailingIcon = {
            IconButton(
                onClick = onOpenPicker,
                modifier =
                    Modifier
                        .size(MIN_TOUCH_HEIGHT)
                        .testTag(pickerButtonTag),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_schedule),
                    contentDescription = stringResource(R.string.time_picker_button_cd),
                )
            }
        },
        supportingText =
            when {
                showError -> {
                    {
                        Text(
                            text = stringResource(R.string.time_error_unreadable),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                parsed != null -> {
                    {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(PREVIEW_NOTE_GAP),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = TimeFormatter.formatTime12Hour(parsed.time),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag(previewTag),
                            )
                            if (parsed.wasInferred) {
                                Text(
                                    text = stringResource(R.string.time_inferred_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                else -> null
            },
        modifier =
            modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) {
                        hadFocus = true
                    } else if (hadFocus) {
                        hadFocus = false
                        onFocusLost()
                    }
                }.testTag(inputTag),
    )
}

@Composable
private fun WeightSection(
    state: AddEditClassUiState,
    onWeightSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.add_edit_weight_section),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(SMALL_GAP))

        Row(
            horizontalArrangement = Arrangement.spacedBy(SMALL_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = state.selectedWeight == WEIGHT_ONE,
                onClick = { onWeightSelected(WEIGHT_ONE) },
                label = { Text(text = stringResource(R.string.weight_one_period)) },
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            )
            FilterChip(
                selected = state.selectedWeight == WEIGHT_TWO,
                onClick = { onWeightSelected(WEIGHT_TWO) },
                label = { Text(text = stringResource(R.string.weight_two_periods)) },
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            )
        }

        if (state.weightSuggestion is WeightSuggestion.NeedsChoice) {
            Spacer(modifier = Modifier.height(SMALL_GAP))
            Text(
                text = stringResource(R.string.weight_needs_choice_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialTimePickerDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    val pickerState =
        rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pickerState.hour, pickerState.minute) },
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.time_picker_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.time_picker_cancel))
            }
        },
        text = {
            TimePicker(state = pickerState)
        },
    )
}

@Composable
private fun AddEditSaveError.toMessage(): String =
    when (this) {
        AddEditSaveError.SUBJECT_CAP_REACHED -> stringResource(R.string.cap_error_subjects)
        AddEditSaveError.DAILY_SLOT_CAP_REACHED -> stringResource(R.string.cap_error_slots_per_day)
        AddEditSaveError.TOTAL_SLOT_CAP_REACHED -> stringResource(R.string.cap_error_slots_total)
        AddEditSaveError.WEIGHT_REQUIRED -> stringResource(R.string.weight_needs_choice_prompt)
        AddEditSaveError.SUBJECT_REQUIRED -> stringResource(R.string.subject_error_select_or_create)
    }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AddEditClassScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            AddEditClassScreen(
                state =
                    AddEditClassUiState(
                        isLoaded = true,
                        isNewSubject = true,
                        newSubjectName = "Maths",
                        startTimeText = "9",
                        endTimeText = "950",
                        startTimeParse = TimeInputResult.Parsed(LocalTime.of(9, 0), wasInferred = true),
                        endTimeParse = TimeInputResult.Parsed(LocalTime.of(9, 50), wasInferred = true),
                        weightSuggestion = WeightSuggestion.Suggested(WEIGHT_ONE),
                        selectedWeight = WEIGHT_ONE,
                    ),
                onNavigateBack = {},
                onSelectExistingSubject = {},
                onSelectNewSubjectMode = {},
                onNewSubjectNameChange = {},
                onUseExistingDuplicate = {},
                onKeepEditingDuplicate = {},
                onToggleOpeningExpanded = {},
                onOpeningAttendedChange = {},
                onOpeningTotalChange = {},
                onTimeTextChange = { _, _ -> },
                onTimeFocusLost = {},
                onTimePicked = { _, _, _ -> },
                onWeightSelected = {},
                onSave = {},
            )
        }
    }
}
