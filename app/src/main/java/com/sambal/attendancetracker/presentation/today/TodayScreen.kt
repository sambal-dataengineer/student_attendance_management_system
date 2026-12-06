package com.sambal.attendancetracker.presentation.today

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.presentation.components.ClassSlotCard
import com.sambal.attendancetracker.presentation.components.SlotDisplayItem
import com.sambal.attendancetracker.presentation.components.weekdayFullNameRes
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.time.LocalTime

private val LIST_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private val EMPTY_PADDING = 24.dp
private val EMPTY_TEXT_GAP = 8.dp
private const val ZERO_INSET = 0

@Composable
fun TodayRoute(
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshToday()
        onPauseOrDispose {}
    }

    TodayScreen(
        state = uiState,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayUiState,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.tab_today)) },
            )
        },
    ) { innerPadding ->
        if (state.isLoaded && state.classes.isEmpty()) {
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
        } else {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                contentPadding = PaddingValues(LIST_PADDING),
                verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
            ) {
                item(key = "header") {
                    Text(
                        text = stringResource(weekdayFullNameRes(state.weekday)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(
                    items = state.classes,
                    key = { it.id },
                ) { item ->
                    ClassSlotCard(item = item)
                }
            }
        }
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
                        classes =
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
                                SlotDisplayItem(
                                    id = "2",
                                    subjectId = "s2",
                                    subjectName = "Physics Lab",
                                    weekday = 0,
                                    timeRange = TimeRange(LocalTime.of(14, 0), LocalTime.of(15, 40)),
                                    formattedTimeRange = "2:00 PM \u2013 3:40 PM",
                                    weight = 2,
                                ),
                            ),
                    ),
            )
        }
    }
}
