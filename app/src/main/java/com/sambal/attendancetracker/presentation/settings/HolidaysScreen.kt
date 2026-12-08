package com.sambal.attendancetracker.presentation.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.Holiday
import com.sambal.attendancetracker.domain.schedule.appWeekday
import com.sambal.attendancetracker.presentation.components.formatFullDisplay
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val SCREEN_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val ITEM_GAP = 12.dp
private val SMALL_GAP = 4.dp
private val EMPTY_PADDING = 24.dp
private val MIN_TOUCH_HEIGHT = 48.dp

const val TEST_TAG_HOLIDAYS_ADD_BUTTON = "holidays_add_button"
const val TEST_TAG_HOLIDAYS_LIST = "holidays_list"

fun holidayRowTag(date: LocalDate): String = "holiday_row_$date"

fun holidayRemoveTag(date: LocalDate): String = "holiday_remove_$date"

@Composable
fun HolidaysRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HolidaysViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collect { event ->
            val message =
                when (event) {
                    is HolidaysEvent.ShowMarked -> {
                        val dateLabel = event.date.formatFullDisplay()
                        if (event.alreadyMarked) {
                            resources.getString(R.string.holiday_already_marked_feedback, dateLabel)
                        } else {
                            resources.getString(R.string.holiday_marked_feedback, dateLabel)
                        }
                    }
                    HolidaysEvent.ShowLockedPast ->
                        resources.getString(R.string.holiday_locked_past)
                    HolidaysEvent.ShowLockedAnswered ->
                        resources.getString(R.string.holiday_locked_answered)
                    is HolidaysEvent.ShowRemoved ->
                        resources.getString(
                            R.string.holiday_removed_feedback,
                            event.date.formatFullDisplay(),
                        )
                }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    HolidaysScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onAddHolidayDate = viewModel::onAddHolidayDate,
        onRequestRemove = viewModel::onRequestRemove,
        onDismissRemoveDialog = viewModel::onDismissRemoveDialog,
        onConfirmRemove = viewModel::onConfirmRemove,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidaysScreen(
    state: HolidaysUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onAddHolidayDate: (LocalDate) -> Unit,
    onRequestRemove: (LocalDate) -> Unit,
    onDismissRemoveDialog: () -> Unit,
    onConfirmRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.holidays_title)) },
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
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
        ) {
            Button(
                onClick = { showDatePicker = true },
                enabled = !state.isWorking,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SCREEN_PADDING, vertical = ITEM_GAP)
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_HOLIDAYS_ADD_BUTTON),
            ) {
                Text(text = stringResource(R.string.holidays_add_button))
            }

            if (state.isLoaded && state.upcomingHolidays.isEmpty() && state.pastHolidays.isEmpty()) {
                HolidaysEmptyState(modifier = Modifier.weight(1f))
            } else {
                HolidaysListContent(
                    upcomingHolidays = state.upcomingHolidays,
                    pastHolidays = state.pastHolidays,
                    onRequestRemove = onRequestRemove,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showDatePicker) {
        HolidayDatePickerDialog(
            initialDate = state.minSelectableDate,
            minDate = state.minSelectableDate,
            maxDate = state.maxSelectableDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { pickedDate ->
                showDatePicker = false
                onAddHolidayDate(pickedDate)
            },
        )
    }

    val removeDate = state.confirmRemoveDate
    if (removeDate != null) {
        AlertDialog(
            onDismissRequest = onDismissRemoveDialog,
            title = { Text(text = stringResource(R.string.holidays_remove_title)) },
            text = {
                Text(
                    text =
                        stringResource(
                            R.string.holidays_remove_body,
                            removeDate.formatFullDisplay(),
                        ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmRemove,
                    modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.holidays_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissRemoveDialog,
                    modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.time_picker_cancel))
                }
            },
        )
    }
}

@Composable
private fun HolidaysEmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(EMPTY_PADDING),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.holidays_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(ITEM_GAP))
        Text(
            text = stringResource(R.string.holidays_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HolidaysListContent(
    upcomingHolidays: List<Holiday>,
    pastHolidays: List<Holiday>,
    onRequestRemove: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(TEST_TAG_HOLIDAYS_LIST),
        contentPadding = PaddingValues(SCREEN_PADDING),
        verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
    ) {
        if (upcomingHolidays.isNotEmpty()) {
            item(key = "upcoming_header") {
                Text(
                    text = stringResource(R.string.holidays_section_upcoming),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(upcomingHolidays, key = { it.id }) { holiday ->
                HolidayCardRow(
                    holiday = holiday,
                    onRemove = { onRequestRemove(holiday.holidayDate) },
                )
            }
        }
        if (pastHolidays.isNotEmpty()) {
            item(key = "past_header") {
                Text(
                    text = stringResource(R.string.holidays_section_past),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(pastHolidays, key = { it.id }) { holiday ->
                HolidayCardRow(
                    holiday = holiday,
                    onRemove = null,
                )
            }
        }
    }
}

@Composable
private fun HolidayCardRow(
    holiday: Holiday,
    onRemove: (() -> Unit)?,
) {
    ElevatedCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(holidayRowTag(holiday.holidayDate)),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CARD_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SMALL_GAP),
            ) {
                Text(
                    text = holiday.holidayDate.formatFullDisplay(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(weekdayFullNameRes(holiday.holidayDate.appWeekday())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(holidayRemoveTag(holiday.holidayDate)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.holidays_remove_cd),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HolidayDatePickerDialog(
    initialDate: LocalDate,
    minDate: LocalDate,
    maxDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val initialMillis = initialDate.toUtcMidnightMillis()
    val minMillis = minDate.toUtcMidnightMillis()
    val maxMillis = maxDate.toUtcMidnightMillis()
    val datePickerState =
        rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            yearRange = minDate.year..maxDate.year,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis in minMillis..maxMillis

                    override fun isSelectableYear(year: Int): Boolean = year in minDate.year..maxDate.year
                },
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis ?: return@TextButton
                    onConfirm(selectedMillis.toUtcLocalDate())
                },
                enabled = datePickerState.selectedDateMillis != null,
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
    ) {
        DatePicker(state = datePickerState)
    }
}

private fun LocalDate.toUtcMidnightMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HolidaysScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            HolidaysScreen(
                state =
                    HolidaysUiState(
                        isLoaded = true,
                        today = LocalDate.of(2026, 12, 8),
                        minSelectableDate = LocalDate.of(2026, 12, 1),
                        maxSelectableDate = LocalDate.of(2027, 12, 8),
                        upcomingHolidays =
                            listOf(
                                Holiday(
                                    id = "h1",
                                    holidayDate = LocalDate.of(2026, 12, 25),
                                    createdAt = Instant.parse("2026-12-08T00:00:00Z"),
                                ),
                            ),
                        pastHolidays =
                            listOf(
                                Holiday(
                                    id = "h2",
                                    holidayDate = LocalDate.of(2026, 12, 2),
                                    createdAt = Instant.parse("2026-12-02T00:00:00Z"),
                                ),
                            ),
                    ),
                snackbarHostState = remember { SnackbarHostState() },
                onNavigateBack = {},
                onAddHolidayDate = {},
                onRequestRemove = {},
                onDismissRemoveDialog = {},
                onConfirmRemove = {},
            )
        }
    }
}
