package com.sambal.attendancetracker.presentation.checkin

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.presentation.components.AnswerButtonsFlow
import com.sambal.attendancetracker.presentation.components.answerLabel
import com.sambal.attendancetracker.presentation.components.formatShortDisplay
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalDate

private val LIST_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private val SHEET_PADDING = 24.dp
private val SHEET_GAP = 12.dp
private val EMPTY_PADDING = 24.dp
private val EMPTY_GAP = 8.dp
private val BACK_BUTTON_SIZE = 48.dp
private val MIN_TOUCH_HEIGHT = 48.dp

const val TEST_TAG_HISTORY_UNDO_LAST = "history_undo_last"

@Composable
fun HistoryRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collect { event ->
            when (event) {
                is HistoryEvent.ShowAnswerChanged -> {
                    val answerText = answerTextForEvent(resources, event.newAnswer)
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.history_answer_updated, event.subjectName, answerText),
                    )
                }
                is HistoryEvent.ShowUndone -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(
                            R.string.undo_reverted_feedback,
                            event.subjectName,
                            event.localDate.formatShortDisplay(),
                        ),
                    )
                }
                HistoryEvent.ShowNothingToUndo -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.undo_nothing_left),
                    )
                }
                HistoryEvent.ShowHolidayRejected -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.checkin_rejected_holiday),
                    )
                }
            }
        }
    }

    HistoryScreen(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onUndoLastAnswer = viewModel::onUndoLastAnswer,
        onItemTapped = viewModel::onItemTapped,
        onDismissCorrection = viewModel::onDismissCorrection,
        onChangeAnswer = viewModel::onChangeAnswer,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onUndoLastAnswer: () -> Unit,
    onItemTapped: (HistoryCheckInItem) -> Unit,
    onDismissCorrection: () -> Unit,
    onChangeAnswer: (checkInId: String, newAnswer: Answer) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.history_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.sizeIn(minWidth = BACK_BUTTON_SIZE, minHeight = BACK_BUTTON_SIZE),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.onboarding_back_cd),
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = onUndoLastAnswer,
                        modifier =
                            Modifier
                                .heightIn(min = MIN_TOUCH_HEIGHT)
                                .testTag(TEST_TAG_HISTORY_UNDO_LAST),
                    ) {
                        Text(text = stringResource(R.string.action_undo_last_answer))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.isLoaded && state.items.isEmpty()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(EMPTY_PADDING),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.history_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(EMPTY_GAP))
                Text(
                    text = stringResource(R.string.history_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentPadding = PaddingValues(LIST_PADDING),
                verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
            ) {
                items(
                    items = state.items,
                    key = { it.id },
                ) { item ->
                    HistoryItemCard(
                        item = item,
                        onClick = { onItemTapped(item) },
                    )
                }
            }
        }
    }

    val editing = state.editingItem
    if (editing != null) {
        ModalBottomSheet(onDismissRequest = onDismissCorrection) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SHEET_PADDING)
                        .padding(bottom = SHEET_PADDING),
                verticalArrangement = Arrangement.spacedBy(SHEET_GAP),
            ) {
                Text(
                    text = stringResource(R.string.history_change_answer_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        stringResource(
                            R.string.history_change_answer_subtitle,
                            editing.subjectName,
                            editing.localDate.formatShortDisplay(),
                            editing.formattedTimeRange,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AnswerButtonsFlow(
                    checkInId = editing.id,
                    weight = editing.weight,
                    onAnswer = { newAnswer -> onChangeAnswer(editing.id, newAnswer) },
                )
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: HistoryCheckInItem,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CARD_PADDING),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.subjectName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text =
                        stringResource(
                            R.string.pending_date_time,
                            item.localDate.formatShortDisplay(),
                            item.formattedTimeRange,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = answerLabel(item.answer),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun answerTextForEvent(
    resources: android.content.res.Resources,
    answer: Answer,
): String =
    when (answer) {
        Answer.ATTENDED -> resources.getString(R.string.history_answer_attended)
        Answer.PARTIAL -> resources.getString(R.string.history_answer_partial)
        Answer.ABSENT -> resources.getString(R.string.history_answer_absent)
        Answer.BUNKED -> resources.getString(R.string.history_answer_bunked)
        Answer.CANCELLED -> resources.getString(R.string.history_answer_cancelled)
        Answer.HOLIDAY -> resources.getString(R.string.history_answer_holiday)
    }

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HistoryScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            HistoryScreen(
                state =
                    HistoryUiState(
                        isLoaded = true,
                        items =
                            listOf(
                                HistoryCheckInItem(
                                    id = "h1",
                                    subjectName = "Maths",
                                    localDate = LocalDate.of(2026, 12, 7),
                                    formattedTimeRange = "9:00 AM \u2013 9:50 AM",
                                    weight = 1,
                                    answer = Answer.ATTENDED,
                                ),
                            ),
                    ),
                snackbarHostState = SnackbarHostState(),
                onNavigateBack = {},
                onUndoLastAnswer = {},
                onItemTapped = {},
                onDismissCorrection = {},
                onChangeAnswer = { _, _ -> },
            )
        }
    }
}
