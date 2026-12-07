package com.sambal.attendancetracker.presentation.stats

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.usecase.PortalSubjectItem
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val ROW_HORIZONTAL_PADDING = 16.dp
private val ROW_VERTICAL_PADDING = 14.dp
private val MIN_TOUCH_SIZE = 48.dp
private val MIN_ROW_HEIGHT = 56.dp
private val EMPTY_PADDING = 24.dp
private val DIALOG_FIELD_GAP = 12.dp

const val TEST_TAG_UPDATE_LIST = "update_attendance_list"
const val TEST_TAG_UPDATE_ATTENDED_FIELD = "update_attended_field"
const val TEST_TAG_UPDATE_TOTAL_FIELD = "update_total_field"
const val TEST_TAG_UPDATE_SAVE_BUTTON = "update_save_button"
const val TEST_TAG_UPDATE_CANCEL_BUTTON = "update_cancel_button"

fun updateSubjectRowTag(subjectId: String): String = "update_subject_row_$subjectId"

@Composable
fun UpdateAttendanceRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UpdateAttendanceViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collect { event ->
            when (event) {
                UpdateAttendanceEvent.ShowUpdated -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(resources.getString(R.string.update_attendance_saved))
                }
            }
        }
    }

    UpdateAttendanceScreen(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onSubjectTapped = viewModel::onSubjectTapped,
        onAttendedInputChanged = viewModel::onAttendedInputChanged,
        onTotalInputChanged = viewModel::onTotalInputChanged,
        onDismissDialog = viewModel::onDismissDialog,
        onSave = viewModel::onSave,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateAttendanceScreen(
    state: UpdateAttendanceUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onSubjectTapped: (PortalSubjectItem) -> Unit,
    onAttendedInputChanged: (String) -> Unit,
    onTotalInputChanged: (String) -> Unit,
    onDismissDialog: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.update_attendance_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.sizeIn(minWidth = MIN_TOUCH_SIZE, minHeight = MIN_TOUCH_SIZE),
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
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
        ) {
            if (state.isLoaded && state.subjects.isEmpty()) {
                Text(
                    text = stringResource(R.string.update_attendance_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .align(Alignment.Center)
                            .padding(EMPTY_PADDING),
                )
            } else {
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .testTag(TEST_TAG_UPDATE_LIST),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(
                        items = state.subjects,
                        key = { it.subjectId },
                    ) { item ->
                        UpdateSubjectRow(
                            item = item,
                            onClick = { onSubjectTapped(item) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    state.dialog?.let { dialogState ->
        UpdateSubjectDialog(
            dialog = dialogState,
            onAttendedInputChanged = onAttendedInputChanged,
            onTotalInputChanged = onTotalInputChanged,
            onDismiss = onDismissDialog,
            onSave = onSave,
        )
    }
}

@Composable
private fun UpdateSubjectRow(
    item: PortalSubjectItem,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_ROW_HEIGHT)
                .clickable(onClick = onClick)
                .padding(horizontal = ROW_HORIZONTAL_PADDING, vertical = ROW_VERTICAL_PADDING)
                .testTag(updateSubjectRowTag(item.subjectId)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.subjectName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = ROW_HORIZONTAL_PADDING),
        )
        Text(
            text =
                stringResource(
                    R.string.update_attendance_ratio,
                    item.combinedCount.attended,
                    item.combinedCount.total,
                ),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun UpdateSubjectDialog(
    dialog: UpdateDialogUiState,
    onAttendedInputChanged: (String) -> Unit,
    onTotalInputChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val totalFocusRequester = remember { FocusRequester() }
    val attendedErrorText =
        when (dialog.validationError) {
            UpdateValidationError.ATTENDED_EXCEEDS_TOTAL ->
                stringResource(R.string.update_attendance_error_attended_exceeds_total)
            UpdateValidationError.ATTENDED_BELOW_TRACKED ->
                stringResource(
                    R.string.update_attendance_error_attended_below_tracked,
                    dialog.trackedCount.attended,
                )
            else -> null
        }
    val totalErrorText =
        when (dialog.validationError) {
            UpdateValidationError.TOTAL_BELOW_TRACKED ->
                stringResource(
                    R.string.update_attendance_error_total_below_tracked,
                    dialog.trackedCount.total,
                )
            else -> null
        }
    val generalErrorText =
        when (dialog.validationError) {
            UpdateValidationError.DONT_ADD_UP ->
                stringResource(R.string.update_attendance_error_dont_add_up)
            else -> null
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = dialog.subjectName) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DIALOG_FIELD_GAP),
            ) {
                OutlinedTextField(
                    value = dialog.attendedInput,
                    onValueChange = onAttendedInputChanged,
                    label = { Text(text = stringResource(R.string.update_attendance_attended_label)) },
                    singleLine = true,
                    isError = attendedErrorText != null || generalErrorText != null,
                    supportingText =
                        attendedErrorText?.let { message ->
                            {
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onNext = { totalFocusRequester.requestFocus() },
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(TEST_TAG_UPDATE_ATTENDED_FIELD),
                )
                OutlinedTextField(
                    value = dialog.totalInput,
                    onValueChange = onTotalInputChanged,
                    label = { Text(text = stringResource(R.string.update_attendance_total_label)) },
                    singleLine = true,
                    isError = totalErrorText != null || generalErrorText != null,
                    supportingText =
                        totalErrorText?.let { message ->
                            {
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        },
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (dialog.canSave) {
                                    onSave()
                                }
                            },
                        ),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(totalFocusRequester)
                            .testTag(TEST_TAG_UPDATE_TOTAL_FIELD),
                )
                if (generalErrorText != null) {
                    Text(
                        text = generalErrorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = dialog.canSave,
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_SIZE)
                        .testTag(TEST_TAG_UPDATE_SAVE_BUTTON),
            ) {
                Text(text = stringResource(R.string.update_attendance_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !dialog.isSaving,
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_SIZE)
                        .testTag(TEST_TAG_UPDATE_CANCEL_BUTTON),
            ) {
                Text(text = stringResource(R.string.time_picker_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun UpdateAttendanceScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            UpdateAttendanceScreen(
                state =
                    UpdateAttendanceUiState(
                        isLoaded = true,
                        subjects =
                            listOf(
                                PortalSubjectItem(
                                    subjectId = "s1",
                                    subjectName = "CN",
                                    combinedCount = AttendanceCount(48, 58),
                                    trackedCount = AttendanceCount(8, 10),
                                ),
                                PortalSubjectItem(
                                    subjectId = "s2",
                                    subjectName = "OS",
                                    combinedCount = AttendanceCount(0, 0),
                                    trackedCount = AttendanceCount.ZERO,
                                ),
                            ),
                    ),
                snackbarHostState = remember { SnackbarHostState() },
                onNavigateBack = {},
                onSubjectTapped = {},
                onAttendedInputChanged = {},
                onTotalInputChanged = {},
                onDismissDialog = {},
                onSave = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun UpdateAttendanceDialogPreview() {
    AttendanceTrackerTheme {
        Surface {
            UpdateAttendanceScreen(
                state =
                    UpdateAttendanceUiState(
                        isLoaded = true,
                        subjects =
                            listOf(
                                PortalSubjectItem(
                                    subjectId = "s1",
                                    subjectName = "CN",
                                    combinedCount = AttendanceCount(48, 58),
                                    trackedCount = AttendanceCount(8, 10),
                                ),
                            ),
                        dialog =
                            UpdateDialogUiState(
                                subjectId = "s1",
                                subjectName = "CN",
                                trackedCount = AttendanceCount(8, 10),
                                attendedInput = "48",
                                totalInput = "58",
                                validationError = null,
                                canSave = true,
                                isSaving = false,
                            ),
                    ),
                snackbarHostState = remember { SnackbarHostState() },
                onNavigateBack = {},
                onSubjectTapped = {},
                onAttendedInputChanged = {},
                onTotalInputChanged = {},
                onDismissDialog = {},
                onSave = {},
            )
        }
    }
}
