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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.usecase.emoji
import com.sambal.attendancetracker.presentation.components.AnswerButtonsFlow
import com.sambal.attendancetracker.presentation.components.checkInPromptText
import com.sambal.attendancetracker.presentation.components.formatShortDisplay
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalDate

private val LIST_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private val INNER_GAP = 8.dp
private val EMPTY_PADDING = 24.dp
private val EMPTY_GAP = 8.dp
private val BACK_BUTTON_SIZE = 48.dp
private const val WEIGHT_TWO = 2

@Composable
fun PendingRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PendingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collect { event ->
            when (event) {
                PendingEvent.ShowUndoSnackbar -> {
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
                is PendingEvent.ShowAlreadyAnswered -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.checkin_already_answered, event.existingAnswer.emoji()),
                    )
                }
                PendingEvent.ShowHolidayRejected -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.checkin_rejected_holiday),
                    )
                }
                PendingEvent.ShowNothingToUndo -> {
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.undo_nothing_left),
                    )
                }
            }
        }
    }

    PendingScreen(
        state = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onAnswerCheckIn = viewModel::onAnswerCheckIn,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingScreen(
    state: PendingUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onAnswerCheckIn: (checkInId: String, answer: Answer) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.pending_title)) },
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
                    text = stringResource(R.string.pending_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(EMPTY_GAP))
                Text(
                    text = stringResource(R.string.pending_empty_body),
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
                    PendingCheckInCard(
                        item = item,
                        onAnswer = { answer -> onAnswerCheckIn(item.id, answer) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingCheckInCard(
    item: PendingCheckInItem,
    onAnswer: (Answer) -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(INNER_GAP),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                if (item.weight == WEIGHT_TWO) {
                    Text(
                        text = stringResource(R.string.slot_two_periods_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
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
            AnswerButtonsFlow(
                checkInId = item.id,
                weight = item.weight,
                onAnswer = onAnswer,
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PendingScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            PendingScreen(
                state =
                    PendingUiState(
                        isLoaded = true,
                        items =
                            listOf(
                                PendingCheckInItem(
                                    id = "p1",
                                    subjectName = "Operating Systems",
                                    localDate = LocalDate.of(2026, 12, 7),
                                    formattedTimeRange = "10:00 AM \u2013 10:50 AM",
                                    formattedEndTime = "10:50 AM",
                                    weight = 1,
                                    isLate = true,
                                ),
                            ),
                    ),
                snackbarHostState = SnackbarHostState(),
                onNavigateBack = {},
                onAnswerCheckIn = { _, _ -> },
            )
        }
    }
}
