package com.sambal.attendancetracker.presentation.onboarding

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.presentation.components.ClassSlotCard
import com.sambal.attendancetracker.presentation.components.OpeningBalanceFields
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val SCREEN_HORIZONTAL_PADDING = 24.dp
private val SCREEN_VERTICAL_PADDING = 16.dp
private val SECTION_GAP = 16.dp
private val ITEM_GAP = 12.dp
private val TITLE_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private val BACK_BUTTON_SIZE = 48.dp
private val DIALOG_ROW_PADDING = 12.dp

@Composable
fun OnboardingTimetableDayScreen(
    state: OnboardingTimetableUiState,
    onAddClass: (weekday: Int) -> Unit,
    onEditClass: (weekday: Int, slotId: String) -> Unit,
    onNoClasses: () -> Unit,
    onRestOfWeekNoClasses: () -> Unit,
    onDoneWithDay: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !state.isSaving, onBack = onBack)
    val dayName = stringResource(weekdayFullNameRes(state.currentSetupWeekday))
    val daySlots = state.currentDaySlots

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingStepTopBar(enabled = !state.isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
        ) {
            Text(
                text = stringResource(R.string.onboarding_day_prompt, dayName),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(TITLE_GAP))
            Text(
                text = stringResource(R.string.onboarding_day_subtitle, dayName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(SECTION_GAP))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
            ) {
                items(items = daySlots, key = { it.id }) { item ->
                    ClassSlotCard(
                        item = item,
                        onClick = { onEditClass(item.weekday, item.id) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            if (daySlots.isEmpty()) {
                Button(
                    onClick = { onAddClass(state.currentSetupWeekday) },
                    enabled = !state.isSaving,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.onboarding_add_class))
                }
                Spacer(modifier = Modifier.height(TITLE_GAP))
                OutlinedButton(
                    onClick = onNoClasses,
                    enabled = !state.isSaving,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.onboarding_no_classes))
                }
                if (!state.isEditingDayFromSummary) {
                    Spacer(modifier = Modifier.height(TITLE_GAP))
                    TextButton(
                        onClick = onRestOfWeekNoClasses,
                        enabled = !state.isSaving,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = MIN_TOUCH_HEIGHT),
                    ) {
                        Text(text = stringResource(R.string.onboarding_rest_of_week_no_classes))
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { onAddClass(state.currentSetupWeekday) },
                    enabled = !state.isSaving,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.onboarding_add_another_class))
                }
                Spacer(modifier = Modifier.height(TITLE_GAP))
                Button(
                    onClick = onDoneWithDay,
                    enabled = !state.isSaving,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.onboarding_done_with_day, dayName))
                }
            }
        }
    }
}

@Composable
fun OnboardingSummaryScreen(
    state: OnboardingTimetableUiState,
    onLooksGood: () -> Unit,
    onEditDay: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !state.isSaving, onBack = onBack)
    var showDayPickerDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingStepTopBar(enabled = !state.isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
        ) {
            Text(
                text = stringResource(R.string.onboarding_summary_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(TITLE_GAP))
            Text(
                text = stringResource(R.string.onboarding_summary_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(SECTION_GAP))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
            ) {
                for (day in AppTime.MONDAY..AppTime.SUNDAY) {
                    item(key = "summary_day_$day") {
                        Text(
                            text = stringResource(weekdayFullNameRes(day)),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    val slots = state.slotsByWeekday[day].orEmpty()
                    if (slots.isEmpty()) {
                        item(key = "summary_empty_$day") {
                            Text(
                                text = stringResource(R.string.onboarding_no_classes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(items = slots, key = { "summary_${it.id}" }) { slot ->
                            ClassSlotCard(item = slot)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            Button(
                onClick = onLooksGood,
                enabled = !state.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_looks_good))
            }
            Spacer(modifier = Modifier.height(TITLE_GAP))
            OutlinedButton(
                onClick = { showDayPickerDialog = true },
                enabled = !state.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_edit_day))
            }
        }
    }

    if (showDayPickerDialog) {
        AlertDialog(
            onDismissRequest = { showDayPickerDialog = false },
            title = { Text(text = stringResource(R.string.onboarding_edit_day_dialog_title)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    for (day in AppTime.MONDAY..AppTime.SUNDAY) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = MIN_TOUCH_HEIGHT)
                                    .clickable {
                                        showDayPickerDialog = false
                                        onEditDay(day)
                                    }.padding(horizontal = DIALOG_ROW_PADDING),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(weekdayFullNameRes(day)),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showDayPickerDialog = false },
                    modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.time_picker_cancel))
                }
            },
        )
    }
}

@Composable
fun OnboardingOpeningCountsScreen(
    state: OnboardingTimetableUiState,
    onAttendedChange: (String) -> Unit,
    onTotalChange: (String) -> Unit,
    onSaveNext: () -> Unit,
    onSkipSubject: () -> Unit,
    onSkipAll: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !state.isSaving, onBack = onBack)
    val currentSubject = state.currentOpeningSubject

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingStepTopBar(enabled = !state.isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.onboarding_opening_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(TITLE_GAP))
                Text(
                    text = stringResource(R.string.onboarding_opening_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (currentSubject != null) {
                    Spacer(modifier = Modifier.height(SECTION_GAP))
                    Text(
                        text =
                            stringResource(
                                R.string.onboarding_opening_subject_counter,
                                state.openingSubjectIndex + 1,
                                state.subjects.size,
                            ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(TITLE_GAP))
                    Text(
                        text = currentSubject.subject.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(SECTION_GAP))
                    OpeningBalanceFields(
                        attendedInput = state.openingAttendedInput,
                        totalInput = state.openingTotalInput,
                        validationError = state.openingError,
                        onAttendedChange = onAttendedChange,
                        onTotalChange = onTotalChange,
                    )
                }
            }

            Button(
                onClick = onSaveNext,
                enabled = !state.isSaving && currentSubject != null,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_opening_save_next))
            }
            Spacer(modifier = Modifier.height(TITLE_GAP))
            OutlinedButton(
                onClick = onSkipSubject,
                enabled = !state.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_opening_skip))
            }
            Spacer(modifier = Modifier.height(TITLE_GAP))
            TextButton(
                onClick = onSkipAll,
                enabled = !state.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_opening_skip_all))
            }
        }
    }
}

@Composable
fun OnboardingAllSetScreen(
    isSaving: Boolean,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !isSaving, onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingStepTopBar(enabled = !isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Spacer(modifier = Modifier.height(SECTION_GAP))
                Text(
                    text = stringResource(R.string.onboarding_all_set_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(SECTION_GAP))
                Text(
                    text = stringResource(R.string.onboarding_all_set_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Button(
                onClick = onFinish,
                enabled = !isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_all_set_button))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnboardingStepTopBar(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(
                onClick = onBack,
                enabled = enabled,
                modifier = Modifier.size(BACK_BUTTON_SIZE),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.onboarding_back_cd),
                )
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OnboardingTimetableDayPreview() {
    AttendanceTrackerTheme {
        Surface {
            OnboardingTimetableDayScreen(
                state = OnboardingTimetableUiState(isLoaded = true, currentSetupWeekday = 0),
                onAddClass = {},
                onEditClass = { _, _ -> },
                onNoClasses = {},
                onRestOfWeekNoClasses = {},
                onDoneWithDay = {},
                onBack = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OnboardingAllSetPreview() {
    AttendanceTrackerTheme {
        Surface {
            OnboardingAllSetScreen(isSaving = false, onFinish = {}, onBack = {})
        }
    }
}
