package com.sambal.attendancetracker.presentation.timetable

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.presentation.components.ClassSlotCard
import com.sambal.attendancetracker.presentation.components.SlotDisplayItem
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.components.weekdayShortNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalTime

private val LIST_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private val FAB_BOTTOM_CLEARANCE = 88.dp
private val EMPTY_PADDING = 24.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private val SHEET_HORIZONTAL_PADDING = 24.dp
private val SHEET_BOTTOM_PADDING = 24.dp
private val ICON_TEXT_GAP = 16.dp
private val TAB_EDGE_PADDING = 8.dp
private val ACTION_CHIP_END_PADDING = 12.dp
private const val ZERO_INSET = 0

@Composable
fun TimetableRoute(
    onAddClass: (weekday: Int) -> Unit,
    onEditClass: (weekday: Int, slotId: String, focus: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TimetableViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    TimetableScreen(
        state = uiState,
        onSelectWeekday = viewModel::onSelectWeekday,
        onToggleFullWeek = viewModel::onToggleFullWeek,
        onAddClass = { onAddClass(uiState.selectedWeekday) },
        onSlotTapped = viewModel::onSlotTapped,
        onDismissActionSheet = viewModel::onDismissActionSheet,
        onChangeTime = { slot ->
            viewModel.onDismissActionSheet()
            onEditClass(slot.weekday, slot.id, AddEditClassViewModel.FOCUS_TIME)
        },
        onChangeWeight = { slot ->
            viewModel.onDismissActionSheet()
            onEditClass(slot.weekday, slot.id, AddEditClassViewModel.FOCUS_WEIGHT)
        },
        onRequestDelete = viewModel::onRequestDelete,
        onDismissDeleteDialog = viewModel::onDismissDeleteDialog,
        onConfirmDelete = viewModel::onConfirmDelete,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    state: TimetableUiState,
    onSelectWeekday: (Int) -> Unit,
    onToggleFullWeek: (Boolean) -> Unit,
    onAddClass: () -> Unit,
    onSlotTapped: (SlotDisplayItem) -> Unit,
    onDismissActionSheet: () -> Unit,
    onChangeTime: (SlotDisplayItem) -> Unit,
    onChangeWeight: (SlotDisplayItem) -> Unit,
    onRequestDelete: (SlotDisplayItem) -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.tab_timetable)) },
                actions = {
                    FilterChip(
                        selected = state.isFullWeek,
                        onClick = { onToggleFullWeek(!state.isFullWeek) },
                        label = { Text(text = stringResource(R.string.timetable_full_week_toggle)) },
                        modifier =
                            Modifier
                                .padding(end = ACTION_CHIP_END_PADDING)
                                .heightIn(min = MIN_TOUCH_HEIGHT),
                    )
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClass) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.timetable_add_class_cd),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            if (!state.isFullWeek) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = state.selectedWeekday,
                    edgePadding = TAB_EDGE_PADDING,
                ) {
                    for (day in AppTime.MONDAY..AppTime.SUNDAY) {
                        Tab(
                            selected = state.selectedWeekday == day,
                            onClick = { onSelectWeekday(day) },
                            text = { Text(text = stringResource(weekdayShortNameRes(day))) },
                        )
                    }
                }
            }

            when {
                state.isFullWeek -> {
                    FullWeekList(
                        slotsByWeekday = state.slotsByWeekday,
                        onSlotTapped = onSlotTapped,
                    )
                }
                state.isLoaded && !state.hasAnyClasses -> {
                    TimetableEmptyState(
                        title = stringResource(R.string.timetable_empty_title),
                        body = stringResource(R.string.timetable_empty_body),
                    )
                }
                else -> {
                    val daySlots = state.slotsByWeekday[state.selectedWeekday].orEmpty()
                    if (state.isLoaded && daySlots.isEmpty()) {
                        TimetableEmptyState(
                            title =
                                stringResource(
                                    R.string.timetable_day_empty,
                                    stringResource(weekdayFullNameRes(state.selectedWeekday)),
                                ),
                            body = stringResource(R.string.timetable_empty_body),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding =
                                PaddingValues(
                                    start = LIST_PADDING,
                                    top = LIST_PADDING,
                                    end = LIST_PADDING,
                                    bottom = FAB_BOTTOM_CLEARANCE,
                                ),
                            verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
                        ) {
                            items(items = daySlots, key = { it.id }) { item ->
                                ClassSlotCard(
                                    item = item,
                                    onClick = { onSlotTapped(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedSlotForActions?.let { slot ->
        ModalBottomSheet(onDismissRequest = onDismissActionSheet) {
            SlotActionsSheetContent(
                slot = slot,
                onChangeTime = { onChangeTime(slot) },
                onChangeWeight = { onChangeWeight(slot) },
                onDelete = { onRequestDelete(slot) },
            )
        }
    }

    state.slotPendingDelete?.let { slot ->
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            title = { Text(text = stringResource(R.string.slot_delete_title)) },
            text = {
                val bodyText =
                    "${slot.subjectName} (${slot.formattedTimeRange})\n\n" +
                        stringResource(R.string.slot_delete_body)
                Text(text = bodyText)
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDelete,
                    modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(
                        text = stringResource(R.string.slot_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDeleteDialog,
                    modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                ) {
                    Text(text = stringResource(R.string.time_picker_cancel))
                }
            },
        )
    }
}

@Composable
private fun FullWeekList(
    slotsByWeekday: Map<Int, List<SlotDisplayItem>>,
    onSlotTapped: (SlotDisplayItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = LIST_PADDING,
                top = LIST_PADDING,
                end = LIST_PADDING,
                bottom = FAB_BOTTOM_CLEARANCE,
            ),
        verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
    ) {
        for (day in AppTime.MONDAY..AppTime.SUNDAY) {
            item(key = "day_header_$day") {
                Text(
                    text = stringResource(weekdayFullNameRes(day)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val daySlots = slotsByWeekday[day].orEmpty()
            if (daySlots.isEmpty()) {
                item(key = "day_empty_$day") {
                    Text(
                        text = stringResource(R.string.onboarding_no_classes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(items = daySlots, key = { it.id }) { item ->
                    ClassSlotCard(
                        item = item,
                        onClick = { onSlotTapped(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TimetableEmptyState(
    title: String,
    body: String,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(EMPTY_PADDING),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SlotActionsSheetContent(
    slot: SlotDisplayItem,
    onChangeTime: () -> Unit,
    onChangeWeight: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = SHEET_BOTTOM_PADDING),
    ) {
        Text(
            text = "${slot.subjectName} \u2022 ${slot.formattedTimeRange}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = SHEET_HORIZONTAL_PADDING, vertical = 8.dp),
        )
        SheetActionRow(
            iconRes = R.drawable.ic_edit,
            label = stringResource(R.string.slot_action_change_time),
            onClick = onChangeTime,
        )
        SheetActionRow(
            iconRes = R.drawable.ic_edit,
            label = stringResource(R.string.slot_action_change_weight),
            onClick = onChangeWeight,
        )
        SheetActionRow(
            iconRes = R.drawable.ic_delete,
            label = stringResource(R.string.slot_action_delete),
            isDestructive = true,
            onClick = onDelete,
        )
    }
}

@Composable
private fun SheetActionRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
) {
    val contentColor =
        if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_TOUCH_HEIGHT)
                .clickable(onClick = onClick)
                .padding(horizontal = SHEET_HORIZONTAL_PADDING, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
        )
        Spacer(modifier = Modifier.width(ICON_TEXT_GAP))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TimetableScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            TimetableScreen(
                state =
                    TimetableUiState(
                        isLoaded = true,
                        selectedWeekday = 0,
                        hasAnyClasses = true,
                        slotsByWeekday =
                            mapOf(
                                0 to
                                    listOf(
                                        SlotDisplayItem(
                                            id = "1",
                                            subjectId = "s1",
                                            subjectName = "Maths",
                                            weekday = 0,
                                            timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                                            formattedTimeRange = "9:00 AM \u2013 9:50 AM",
                                            weight = 1,
                                        ),
                                    ),
                            ),
                    ),
                onSelectWeekday = {},
                onToggleFullWeek = {},
                onAddClass = {},
                onSlotTapped = {},
                onDismissActionSheet = {},
                onChangeTime = {},
                onChangeWeight = {},
                onRequestDelete = {},
                onDismissDeleteDialog = {},
                onConfirmDelete = {},
            )
        }
    }
}
