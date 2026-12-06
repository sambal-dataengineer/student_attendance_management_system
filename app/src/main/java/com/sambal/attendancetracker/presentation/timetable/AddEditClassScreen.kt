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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.attendance.WeightSuggestion
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.presentation.components.OpeningBalanceFields
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalTime

private val SCREEN_PADDING = 20.dp
private val SECTION_GAP = 16.dp
private val SMALL_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private val BACK_BUTTON_SIZE = 48.dp
private val CARD_PADDING = 16.dp
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2

const val TEST_TAG_SUBJECT_NAME_INPUT = "add_edit_subject_name_input"
const val TEST_TAG_START_TIME_BUTTON = "add_edit_start_time_button"
const val TEST_TAG_END_TIME_BUTTON = "add_edit_end_time_button"
const val TEST_TAG_SAVE_CLASS_BUTTON = "add_edit_save_button"

private enum class ActiveTimePicker {
    NONE,
    START,
    END,
}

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
        onSelectExistingSubject = { viewModel.onSelectExistingSubject(it) },
        onSelectNewSubjectMode = viewModel::onSelectNewSubjectMode,
        onNewSubjectNameChange = viewModel::onNewSubjectNameChange,
        onUseExistingDuplicate = { viewModel.onSelectExistingSubject(it, clearDraftName = true) },
        onKeepEditingDuplicate = viewModel::onKeepEditingDuplicate,
        onToggleOpeningExpanded = viewModel::onToggleOpeningExpanded,
        onOpeningAttendedChange = { viewModel.onOpeningInputsChange(it, uiState.openingTotalInput) },
        onOpeningTotalChange = { viewModel.onOpeningInputsChange(uiState.openingAttendedInput, it) },
        onStartTimeSelected = viewModel::onStartTimeSelected,
        onEndTimeSelected = viewModel::onEndTimeSelected,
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
    onStartTimeSelected: (Int, Int) -> Unit,
    onEndTimeSelected: (Int, Int) -> Unit,
    onWeightSelected: (Int) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activePicker by remember { mutableStateOf(ActiveTimePicker.NONE) }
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
                    onOpenStartPicker = { activePicker = ActiveTimePicker.START },
                    onOpenEndPicker = { activePicker = ActiveTimePicker.END },
                    modifier = Modifier.bringIntoViewRequester(timeBringIntoView),
                )

                Spacer(modifier = Modifier.height(SECTION_GAP))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(SECTION_GAP))

                WeightSection(
                    state = state,
                    onWeightSelected = onWeightSelected,
                    modifier = Modifier.bringIntoViewRequester(weightBringIntoView),
                )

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

    if (activePicker != ActiveTimePicker.NONE) {
        val initialTime =
            if (activePicker == ActiveTimePicker.START) state.startTime else state.endTime
        MaterialTimePickerDialog(
            initialTime = initialTime,
            onDismiss = { activePicker = ActiveTimePicker.NONE },
            onConfirm = { hour, minute ->
                if (activePicker == ActiveTimePicker.START) {
                    onStartTimeSelected(hour, minute)
                } else {
                    onEndTimeSelected(hour, minute)
                }
                activePicker = ActiveTimePicker.NONE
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
    onOpenStartPicker: () -> Unit,
    onOpenEndPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.add_edit_time_section),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(SMALL_GAP))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SMALL_GAP),
        ) {
            TimeValueCard(
                label = stringResource(R.string.add_edit_start_time_label),
                value = TimeFormatter.formatTime12Hour(state.startTime),
                onClick = onOpenStartPicker,
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag(TEST_TAG_START_TIME_BUTTON),
            )
            TimeValueCard(
                label = stringResource(R.string.add_edit_end_time_label),
                value = TimeFormatter.formatTime12Hour(state.endTime),
                onClick = onOpenEndPicker,
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag(TEST_TAG_END_TIME_BUTTON),
            )
        }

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

@Composable
private fun TimeValueCard(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier.heightIn(min = MIN_TOUCH_HEIGHT),
    ) {
        Column(modifier = Modifier.padding(CARD_PADDING)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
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
            is24Hour = false,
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
                onStartTimeSelected = { _, _ -> },
                onEndTimeSelected = { _, _ -> },
                onWeightSelected = {},
                onSave = {},
            )
        }
    }
}
