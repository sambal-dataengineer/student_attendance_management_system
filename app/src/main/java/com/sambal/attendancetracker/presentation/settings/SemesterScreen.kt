package com.sambal.attendancetracker.presentation.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.presentation.components.formatFullDisplay
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.Instant
import java.time.LocalDate

private val SCREEN_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val ITEM_GAP = 12.dp
private val SMALL_GAP = 4.dp
private val CHECKBOX_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val ZERO_INSET = 0

const val TEST_TAG_SEMESTER_START_NEW_BUTTON = "semester_start_new_button"
const val TEST_TAG_SEMESTER_NAME_INPUT = "semester_name_input"
const val TEST_TAG_SEMESTER_COPY_CHECKBOX = "semester_copy_checkbox"
const val TEST_TAG_SEMESTER_NEXT_BUTTON = "semester_next_button"
const val TEST_TAG_SEMESTER_CONFIRM_BUTTON = "semester_confirm_button"

@Composable
fun SemesterRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SemesterViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collect { event ->
            when (event) {
                is SemesterEvent.ShowStarted -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.semester_started_feedback, event.semesterName),
                    )
                }
            }
        }
    }

    SemesterScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onOpenNewSemesterDialog = viewModel::onOpenNewSemesterDialog,
        onDismissDialogs = viewModel::onDismissDialogs,
        onNameInputChange = viewModel::onNameInputChange,
        onCopyTimetableChange = viewModel::onCopyTimetableChange,
        onContinueToConfirm = viewModel::onContinueToConfirm,
        onConfirmStartNewSemester = viewModel::onConfirmStartNewSemester,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemesterScreen(
    state: SemesterUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onOpenNewSemesterDialog: () -> Unit,
    onDismissDialogs: () -> Unit,
    onNameInputChange: (String) -> Unit,
    onCopyTimetableChange: (Boolean) -> Unit,
    onContinueToConfirm: () -> Unit,
    onConfirmStartNewSemester: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.semester_title)) },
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
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding(),
            contentPadding = PaddingValues(SCREEN_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
        ) {
            item(key = "current_semester") {
                CurrentSemesterCard(
                    currentSemester = state.currentSemester,
                    isStarting = state.isStarting,
                    onStartNew = onOpenNewSemesterDialog,
                )
            }

            item(key = "past_header") {
                Text(
                    text = stringResource(R.string.semester_past_header),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (state.isLoaded && state.pastSemesters.isEmpty()) {
                item(key = "past_empty") {
                    Text(
                        text = stringResource(R.string.semester_past_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.pastSemesters, key = { it.id }) { semester ->
                    PastSemesterCard(semester = semester)
                }
            }
        }
    }

    if (state.showNewSemesterDialog) {
        NewSemesterInputDialog(
            nameInput = state.nameInput,
            nameError = state.nameError,
            copyTimetable = state.copyTimetable,
            onNameChange = onNameInputChange,
            onCopyChange = onCopyTimetableChange,
            onDismiss = onDismissDialogs,
            onContinue = onContinueToConfirm,
        )
    }

    if (state.showConfirmDialog) {
        ConfirmNewSemesterDialog(
            previousName = state.currentSemester?.name ?: "Semester 1",
            newName = state.nameInput,
            isStarting = state.isStarting,
            onDismiss = onDismissDialogs,
            onConfirm = onConfirmStartNewSemester,
        )
    }
}

@Composable
private fun CurrentSemesterCard(
    currentSemester: Semester?,
    isStarting: Boolean,
    onStartNew: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
        ) {
            Text(
                text = stringResource(R.string.semester_current_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (currentSemester != null) {
                Text(
                    text = currentSemester.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        stringResource(
                            R.string.semester_started_on,
                            currentSemester.startedOn.formatFullDisplay(),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(SMALL_GAP))
            Button(
                onClick = onStartNew,
                enabled = !isStarting,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_SEMESTER_START_NEW_BUTTON),
            ) {
                Text(text = stringResource(R.string.semester_start_new_button))
            }
        }
    }
}

@Composable
private fun PastSemesterCard(semester: Semester) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(SMALL_GAP),
        ) {
            Text(
                text = semester.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val endLabel = semester.endedOn?.formatFullDisplay()
            val subtitle =
                if (endLabel != null) {
                    stringResource(
                        R.string.semester_date_range,
                        semester.startedOn.formatFullDisplay(),
                        endLabel,
                    )
                } else {
                    stringResource(
                        R.string.semester_started_on,
                        semester.startedOn.formatFullDisplay(),
                    )
                }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NewSemesterInputDialog(
    nameInput: String,
    nameError: SemesterNameError?,
    copyTimetable: Boolean,
    onNameChange: (String) -> Unit,
    onCopyChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onContinue: () -> Unit,
) {
    val errorText =
        when (nameError) {
            SemesterNameError.EMPTY -> stringResource(R.string.semester_name_error_empty)
            SemesterNameError.TOO_LONG -> stringResource(R.string.semester_name_error_too_long)
            null -> null
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.semester_new_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ITEM_GAP)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = onNameChange,
                    label = { Text(text = stringResource(R.string.semester_name_label)) },
                    placeholder = { Text(text = stringResource(R.string.semester_name_placeholder)) },
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(text = it) } },
                    singleLine = true,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag(TEST_TAG_SEMESTER_NAME_INPUT),
                )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .toggleable(
                                value = copyTimetable,
                                role = Role.Checkbox,
                                onValueChange = onCopyChange,
                            ).testTag(TEST_TAG_SEMESTER_COPY_CHECKBOX),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CHECKBOX_GAP),
                ) {
                    Checkbox(
                        checked = copyTimetable,
                        onCheckedChange = null,
                    )
                    Text(
                        text = stringResource(R.string.semester_copy_timetable),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onContinue,
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_SEMESTER_NEXT_BUTTON),
            ) {
                Text(text = stringResource(R.string.onboarding_next))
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
    )
}

@Composable
private fun ConfirmNewSemesterDialog(
    previousName: String,
    newName: String,
    isStarting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.semester_confirm_title)) },
        text = {
            Text(
                text = stringResource(R.string.semester_confirm_body, previousName),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isStarting,
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_SEMESTER_CONFIRM_BUTTON),
            ) {
                Text(text = stringResource(R.string.semester_confirm_action, newName))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isStarting,
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.time_picker_cancel))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SemesterScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            SemesterScreen(
                state =
                    SemesterUiState(
                        isLoaded = true,
                        currentSemester =
                            Semester(
                                id = "s2",
                                name = "Semester 2",
                                startedOn = LocalDate.of(2026, 12, 8),
                                isCurrent = true,
                                updatedAt = Instant.parse("2026-12-08T00:00:00Z"),
                            ),
                        pastSemesters =
                            listOf(
                                Semester(
                                    id = "s1",
                                    name = "Semester 1",
                                    startedOn = LocalDate.of(2026, 8, 1),
                                    endedOn = LocalDate.of(2026, 12, 8),
                                    isCurrent = false,
                                    updatedAt = Instant.parse("2026-12-08T00:00:00Z"),
                                ),
                            ),
                    ),
                snackbarHostState = remember { SnackbarHostState() },
                onNavigateBack = {},
                onOpenNewSemesterDialog = {},
                onDismissDialogs = {},
                onNameInputChange = {},
                onCopyTimetableChange = {},
                onContinueToConfirm = {},
                onConfirmStartNewSemester = {},
            )
        }
    }
}
