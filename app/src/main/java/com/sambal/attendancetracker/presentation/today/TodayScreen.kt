package com.sambal.attendancetracker.presentation.today

import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.emoji
import com.sambal.attendancetracker.presentation.components.AnswerButtonsFlow
import com.sambal.attendancetracker.presentation.components.StatusEmojiIcon
import com.sambal.attendancetracker.presentation.components.checkInConfirmationText
import com.sambal.attendancetracker.presentation.components.checkInPromptText
import com.sambal.attendancetracker.presentation.components.formatShortDisplay
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.notifications.areAppNotificationsEnabled
import com.sambal.attendancetracker.presentation.notifications.openAppNotificationSettings
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalTime
import kotlin.time.Duration.Companion.seconds

private val LIST_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private val CARD_INNER_GAP = 8.dp
private val EMPTY_PADDING = 24.dp
private val EMPTY_TEXT_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private val BADGE_LABEL_PADDING = 12.dp
private val ICON_GAP = 12.dp
private val BANNER_BUTTON_BORDER_WIDTH = 1.dp
private val TOP_BAR_TEXT_HORIZONTAL_PADDING = 8.dp
private val TOP_BAR_TEXT_VERTICAL_PADDING = 4.dp
private val CALENDAR_BUTTON_SIZE = 48.dp
private const val ZERO_INSET = 0
private const val WEIGHT_TWO = 2
private const val CHECK_IN_TICK_SECONDS = 30

const val TEST_TAG_TODAY_PENDING_BUTTON = "today_pending_button"
const val TEST_TAG_TODAY_PENDING_BADGE = "today_pending_badge"
const val TEST_TAG_TODAY_HISTORY_BUTTON = "today_history_button"
const val TEST_TAG_TODAY_CALENDAR_BUTTON = "today_calendar_button"
const val TEST_TAG_TODAY_HOLIDAY_BUTTON = "today_holiday_button"
const val TEST_TAG_TODAY_HOLIDAY_TODAY = "today_holiday_mark_today"
const val TEST_TAG_TODAY_HOLIDAY_TOMORROW = "today_holiday_mark_tomorrow"
const val TEST_TAG_TODAY_HOLIDAY_BANNER = "today_holiday_banner"
const val TEST_TAG_TODAY_BANNER_REMOVE_HOLIDAY = "today_banner_remove_holiday"
const val TEST_TAG_TODAY_REMOVE_HOLIDAY_CONFIRM = "today_remove_holiday_confirm"
const val TEST_TAG_TODAY_REMOVE_HOLIDAY_CANCEL = "today_remove_holiday_cancel"
const val TEST_TAG_NOTIFICATIONS_OFF_BANNER = "notifications_off_banner"
const val TEST_TAG_DISMISS_NOTIFICATIONS_BANNER = "dismiss_notifications_banner"

@Composable
fun TodayRoute(
    modifier: Modifier = Modifier,
    onOpenPending: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    areNotificationsEnabled: (() -> Boolean)? = null,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resolvedNotificationsEnabled = areNotificationsEnabled ?: { areAppNotificationsEnabled(context) }
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var notificationsEnabled by remember { mutableStateOf(resolvedNotificationsEnabled()) }

    LifecycleResumeEffect(viewModel, context, areNotificationsEnabled) {
        viewModel.refreshToday()
        val nowEnabled = resolvedNotificationsEnabled()
        if (!notificationsEnabled && nowEnabled) {
            viewModel.onNotificationPermissionGranted()
        }
        notificationsEnabled = nowEnabled
        onPauseOrDispose {}
    }

    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(CHECK_IN_TICK_SECONDS.seconds)
                viewModel.refreshToday()
            }
        }
    }

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collectLatest { event ->
            handleTodayEvent(
                event = event,
                snackbarHostState = snackbarHostState,
                resources = resources,
                viewModel = viewModel,
            )
        }
    }

    TodayScreen(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onOpenPending = onOpenPending,
        onOpenHistory = onOpenHistory,
        onOpenCalendar = onOpenCalendar,
        onAnswerCheckIn = viewModel::onAnswerCheckIn,
        onMarkTodayHoliday = { viewModel.onMarkHoliday(TodayViewModel.TODAY_OFFSET_DAYS) },
        onMarkTomorrowHoliday = { viewModel.onMarkHoliday(TodayViewModel.TOMORROW_OFFSET_DAYS) },
        onRequestRemoveTodayHoliday = { viewModel.onRequestRemoveHoliday(TodayViewModel.TODAY_OFFSET_DAYS) },
        onRequestRemoveTomorrowHoliday = { viewModel.onRequestRemoveHoliday(TodayViewModel.TOMORROW_OFFSET_DAYS) },
        onDismissRemoveHolidayDialog = viewModel::onDismissRemoveHolidayDialog,
        onConfirmRemoveHoliday = viewModel::onConfirmRemoveHoliday,
        showNotificationsOffBanner = !notificationsEnabled && !uiState.isNotificationBannerDismissed,
        onDismissNotificationsBanner = viewModel::onDismissNotificationBanner,
        onOpenNotificationSettings = { openAppNotificationSettings(context) },
        modifier = modifier,
    )
}

private suspend fun handleTodayEvent(
    event: TodayEvent,
    snackbarHostState: SnackbarHostState,
    resources: Resources,
    viewModel: TodayViewModel,
) {
    when (event) {
        TodayEvent.ShowUndoSnackbar -> {
            val result =
                snackbarHostState.showSnackbar(
                    message = resources.getString(R.string.settings_saved_confirmation),
                    actionLabel = resources.getString(R.string.action_undo_label),
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.onUndoLastAnswer()
            }
        }
        is TodayEvent.ShowAlreadyAnswered ->
            snackbarHostState.showSnackbar(
                resources.getString(R.string.checkin_already_answered, event.existingAnswer.emoji()),
            )
        TodayEvent.ShowHolidayRejected ->
            snackbarHostState.showSnackbar(resources.getString(R.string.checkin_rejected_holiday))
        TodayEvent.ShowNothingToUndo ->
            snackbarHostState.showSnackbar(resources.getString(R.string.undo_nothing_left))
        is TodayEvent.ShowHolidayMarked ->
            showHolidayMarkedSnackbar(event, snackbarHostState, resources, viewModel)
        TodayEvent.ShowHolidayOutOfRange ->
            snackbarHostState.showSnackbar(resources.getString(R.string.holiday_out_of_range))
        TodayEvent.ShowHolidayRemoved ->
            snackbarHostState.showSnackbar(resources.getString(R.string.today_holiday_removed_feedback))
    }
}

private suspend fun showHolidayMarkedSnackbar(
    event: TodayEvent.ShowHolidayMarked,
    snackbarHostState: SnackbarHostState,
    resources: Resources,
    viewModel: TodayViewModel,
) {
    val dateLabel = event.date.formatShortDisplay()
    val msg =
        if (event.alreadyMarked) {
            resources.getString(R.string.holiday_already_marked_feedback, dateLabel)
        } else {
            resources.getString(R.string.holiday_marked_feedback, dateLabel)
        }
    val actionLabel = if (!event.alreadyMarked) resources.getString(R.string.action_undo_label) else null
    val result =
        snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Short,
        )
    if (result == SnackbarResult.ActionPerformed) {
        viewModel.onUndoMarkHoliday(event.date)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayUiState,
    snackbarHostState: SnackbarHostState,
    onOpenPending: () -> Unit,
    onOpenHistory: () -> Unit,
    onAnswerCheckIn: (checkInId: String, answer: Answer) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCalendar: () -> Unit = {},
    onMarkTodayHoliday: () -> Unit = {},
    onMarkTomorrowHoliday: () -> Unit = {},
    onRequestRemoveTodayHoliday: () -> Unit = {},
    onRequestRemoveTomorrowHoliday: () -> Unit = {},
    onDismissRemoveHolidayDialog: () -> Unit = {},
    onConfirmRemoveHoliday: () -> Unit = {},
    showNotificationsOffBanner: Boolean = false,
    onDismissNotificationsBanner: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TodayTopBar(
                pendingCount = state.pendingCount,
                isHolidayToday = state.isHolidayToday,
                isHolidayTomorrow = state.isHolidayTomorrow,
                onOpenPending = onOpenPending,
                onOpenHistory = onOpenHistory,
                onOpenCalendar = onOpenCalendar,
                onMarkTodayHoliday = onMarkTodayHoliday,
                onMarkTomorrowHoliday = onMarkTomorrowHoliday,
                onRequestRemoveTodayHoliday = onRequestRemoveTodayHoliday,
                onRequestRemoveTomorrowHoliday = onRequestRemoveTomorrowHoliday,
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            if (showNotificationsOffBanner) {
                NotificationsOffBanner(
                    onOpenSettings = onOpenNotificationSettings,
                    onDismiss = onDismissNotificationsBanner,
                    modifier = Modifier.padding(horizontal = LIST_PADDING, vertical = CARD_INNER_GAP),
                )
            }
            if (state.isLoaded && state.classes.isEmpty()) {
                TodayEmptyState(
                    isHolidayToday = state.isHolidayToday,
                    onRemoveHoliday = onRequestRemoveTodayHoliday,
                    modifier = Modifier.weight(1f),
                )
            } else {
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    contentPadding = PaddingValues(LIST_PADDING),
                    verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
                ) {
                    if (state.isHolidayToday) {
                        item(key = "holiday_banner") {
                            HolidayBannerCard(onRemoveHoliday = onRequestRemoveTodayHoliday)
                        }
                    }
                    item(key = "header") {
                        Text(
                            text = stringResource(weekdayFullNameRes(state.weekday)),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(
                        items = state.classes,
                        key = { it.key },
                    ) { item ->
                        TodayClassCard(
                            item = item,
                            onAnswer = { answer ->
                                val id = item.checkInId ?: return@TodayClassCard
                                onAnswerCheckIn(id, answer)
                            },
                        )
                    }
                }
            }
        }
    }

    if (state.confirmRemoveHolidayDate != null) {
        AlertDialog(
            onDismissRequest = onDismissRemoveHolidayDialog,
            title = { Text(text = stringResource(R.string.holidays_remove_title)) },
            text = { Text(text = stringResource(R.string.today_holiday_remove_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = onConfirmRemoveHoliday,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_TODAY_REMOVE_HOLIDAY_CONFIRM),
                ) {
                    Text(text = stringResource(R.string.holidays_remove_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissRemoveHolidayDialog,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_TODAY_REMOVE_HOLIDAY_CANCEL),
                ) {
                    Text(text = stringResource(R.string.time_picker_cancel))
                }
            },
        )
    }
}

@Composable
private fun NotificationsOffBanner(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag(TEST_TAG_NOTIFICATIONS_OFF_BANNER),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(CARD_INNER_GAP),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.notifications_off_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_DISMISS_NOTIFICATIONS_BANNER),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.notifications_off_banner_dismiss_cd),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Text(
                text = stringResource(R.string.notifications_off_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            ) {
                Text(text = stringResource(R.string.notifications_off_banner_action))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayTopBar(
    pendingCount: Int,
    isHolidayToday: Boolean,
    isHolidayTomorrow: Boolean,
    onOpenPending: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenCalendar: () -> Unit,
    onMarkTodayHoliday: () -> Unit,
    onMarkTomorrowHoliday: () -> Unit,
    onRequestRemoveTodayHoliday: () -> Unit,
    onRequestRemoveTomorrowHoliday: () -> Unit,
) {
    var holidayMenuExpanded by remember { mutableStateOf(false) }
    val actionPadding =
        PaddingValues(
            horizontal = TOP_BAR_TEXT_HORIZONTAL_PADDING,
            vertical = TOP_BAR_TEXT_VERTICAL_PADDING,
        )

    TopAppBar(
        title = { Text(text = stringResource(R.string.tab_today)) },
        actions = {
            androidx.compose.foundation.layout.Box {
                TextButton(
                    onClick = { holidayMenuExpanded = true },
                    contentPadding = actionPadding,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_TODAY_HOLIDAY_BUTTON),
                ) {
                    Text(text = stringResource(R.string.today_action_holiday))
                }
                DropdownMenu(
                    expanded = holidayMenuExpanded,
                    onDismissRequest = { holidayMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text =
                                    stringResource(
                                        if (isHolidayToday) {
                                            R.string.today_holiday_remove_today
                                        } else {
                                            R.string.today_holiday_mark_today
                                        },
                                    ),
                            )
                        },
                        onClick = {
                            holidayMenuExpanded = false
                            if (isHolidayToday) {
                                onRequestRemoveTodayHoliday()
                            } else {
                                onMarkTodayHoliday()
                            }
                        },
                        modifier = Modifier.testTag(TEST_TAG_TODAY_HOLIDAY_TODAY),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text =
                                    stringResource(
                                        if (isHolidayTomorrow) {
                                            R.string.today_holiday_remove_tomorrow
                                        } else {
                                            R.string.today_holiday_mark_tomorrow
                                        },
                                    ),
                            )
                        },
                        onClick = {
                            holidayMenuExpanded = false
                            if (isHolidayTomorrow) {
                                onRequestRemoveTomorrowHoliday()
                            } else {
                                onMarkTomorrowHoliday()
                            }
                        },
                        modifier = Modifier.testTag(TEST_TAG_TODAY_HOLIDAY_TOMORROW),
                    )
                }
            }
            val badgeDescription =
                if (pendingCount > 0) {
                    stringResource(R.string.today_pending_badge_cd, pendingCount)
                } else {
                    stringResource(R.string.today_action_pending)
                }
            TextButton(
                onClick = onOpenPending,
                contentPadding = actionPadding,
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_TODAY_PENDING_BUTTON)
                        .semantics { contentDescription = badgeDescription },
            ) {
                BadgedBox(
                    badge = {
                        if (pendingCount > 0) {
                            Badge(
                                modifier = Modifier.testTag(TEST_TAG_TODAY_PENDING_BADGE),
                            ) {
                                Text(text = pendingCount.toString())
                            }
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.today_action_pending),
                        modifier = Modifier.padding(end = if (pendingCount > 0) BADGE_LABEL_PADDING else 0.dp),
                    )
                }
            }
            TextButton(
                onClick = onOpenHistory,
                contentPadding = actionPadding,
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_TODAY_HISTORY_BUTTON),
            ) {
                Text(text = stringResource(R.string.today_action_history))
            }
            IconButton(
                onClick = onOpenCalendar,
                modifier =
                    Modifier
                        .heightIn(min = CALENDAR_BUTTON_SIZE)
                        .testTag(TEST_TAG_TODAY_CALENDAR_BUTTON),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calendar_month),
                    contentDescription = stringResource(R.string.today_action_calendar_cd),
                )
            }
        },
    )
}

@Composable
private fun TodayEmptyState(
    isHolidayToday: Boolean,
    onRemoveHoliday: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(EMPTY_PADDING),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isHolidayToday) {
            HolidayBannerCard(onRemoveHoliday = onRemoveHoliday)
            Spacer(modifier = Modifier.height(ITEM_SPACING))
        }
        Text(
            text = stringResource(R.string.today_empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(EMPTY_TEXT_GAP))
        Text(
            text = stringResource(R.string.today_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HolidayBannerCard(onRemoveHoliday: () -> Unit) {
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(TEST_TAG_TODAY_HOLIDAY_BANNER),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CARD_PADDING, vertical = CARD_INNER_GAP),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CARD_INNER_GAP),
        ) {
            Text(
                text = stringResource(R.string.today_holiday_banner),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = onRemoveHoliday,
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ),
                border = BorderStroke(BANNER_BUTTON_BORDER_WIDTH, MaterialTheme.colorScheme.onTertiaryContainer),
                modifier =
                    Modifier
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_TODAY_BANNER_REMOVE_HOLIDAY),
            ) {
                Text(text = stringResource(R.string.today_holiday_remove_button))
            }
        }
    }
}

@Composable
private fun TodayClassCard(
    item: TodayClassItem,
    onAnswer: (Answer) -> Unit,
) {
    val (statusEmoji, statusCdRes) = todayStatusVisual(item.statusKind, item.answer)
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(CARD_INNER_GAP),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
            ) {
                StatusEmojiIcon(
                    emoji = statusEmoji,
                    description = stringResource(statusCdRes),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = item.formattedTimeRange,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.weight == WEIGHT_TWO) {
                    Text(
                        text = stringResource(R.string.slot_two_periods_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            when (item.statusKind) {
                TodayClassStatus.AWAITING_ANSWER -> {
                    Text(
                        text =
                            checkInPromptText(
                                subjectName = item.subjectName,
                                formattedTimeRange = item.formattedTimeRange,
                                formattedEndTime = item.formattedEndTime,
                                weight = item.weight,
                                isLate = item.isLate,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (item.checkInId != null) {
                        AnswerButtonsFlow(
                            checkInId = item.checkInId,
                            weight = item.weight,
                            onAnswer = onAnswer,
                        )
                    }
                }
                TodayClassStatus.ANSWERED -> {
                    val answer = item.answer
                    if (answer != null) {
                        Text(
                            text =
                                checkInConfirmationText(
                                    subjectName = item.subjectName,
                                    answer = answer,
                                    count = item.subjectCount,
                                    percent = item.subjectPercent,
                                    targetStatus = item.subjectTargetStatus,
                                    targetPercent = item.targetPercent,
                                ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                TodayClassStatus.UPCOMING,
                TodayClassStatus.ENDED_NO_CHECKIN,
                TodayClassStatus.HOLIDAY,
                -> Unit
            }
        }
    }
}

private fun todayStatusVisual(
    statusKind: TodayClassStatus,
    answer: Answer?,
): Pair<String, Int> =
    when (statusKind) {
        TodayClassStatus.UPCOMING,
        TodayClassStatus.ENDED_NO_CHECKIN,
        -> "\u23F3" to R.string.checkin_status_upcoming_cd
        TodayClassStatus.HOLIDAY -> "\uD83C\uDFD6" to R.string.checkin_status_holiday_cd
        TodayClassStatus.AWAITING_ANSWER -> "\u2754" to R.string.checkin_status_awaiting_cd
        TodayClassStatus.ANSWERED ->
            when (answer) {
                Answer.ATTENDED -> "\u2705" to R.string.checkin_status_attended_cd
                Answer.PARTIAL -> "\u25D0" to R.string.checkin_status_partial_cd
                Answer.ABSENT -> "\u274C" to R.string.checkin_status_absent_cd
                Answer.BUNKED -> "\uD83C\uDFD6" to R.string.checkin_status_bunked_cd
                Answer.CANCELLED -> "\uD83D\uDEAB" to R.string.checkin_status_cancelled_cd
                Answer.HOLIDAY -> "\uD83C\uDFD6" to R.string.checkin_status_holiday_cd
                null -> "\u2754" to R.string.checkin_status_awaiting_cd
            }
    }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TodayScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            TodayScreen(
                state =
                    TodayUiState(
                        isLoaded = true,
                        weekday = 0,
                        pendingCount = 2,
                        classes =
                            listOf(
                                TodayClassItem(
                                    key = "1",
                                    slotId = "slot-1",
                                    checkInId = "ci-1",
                                    subjectId = "s1",
                                    subjectName = "Maths",
                                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                                    formattedTimeRange = "9:00 AM \u2013 9:50 AM",
                                    formattedEndTime = "9:50 AM",
                                    weight = 1,
                                    isLate = false,
                                    statusKind = TodayClassStatus.ANSWERED,
                                    answer = Answer.ATTENDED,
                                    subjectCount = AttendanceCount(18, 22),
                                    subjectPercent = 18 * 100.0 / 22,
                                    subjectTargetStatus = TargetStatus.OnTrack(2),
                                    targetPercent = 75,
                                ),
                                TodayClassItem(
                                    key = "2",
                                    slotId = "slot-2",
                                    checkInId = "ci-2",
                                    subjectId = "s2",
                                    subjectName = "Physics Lab",
                                    timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                                    formattedTimeRange = "2:00 PM \u2013 3:40 PM",
                                    formattedEndTime = "3:40 PM",
                                    weight = 2,
                                    isLate = false,
                                    statusKind = TodayClassStatus.AWAITING_ANSWER,
                                    answer = null,
                                    subjectCount = AttendanceCount(6, 10),
                                    subjectPercent = 60.0,
                                    subjectTargetStatus = TargetStatus.Behind(6),
                                    targetPercent = 75,
                                ),
                            ),
                    ),
                snackbarHostState = SnackbarHostState(),
                onOpenPending = {},
                onOpenHistory = {},
                onAnswerCheckIn = { _, _ -> },
            )
        }
    }
}
