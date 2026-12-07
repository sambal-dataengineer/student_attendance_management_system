package com.sambal.attendancetracker.presentation.stats

import android.content.res.Configuration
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.usecase.SubjectAttendanceStats
import com.sambal.attendancetracker.domain.usecase.WhatIfAction
import com.sambal.attendancetracker.domain.usecase.WhatIfResult
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val LIST_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val ITEM_SPACING = 12.dp
private val INNER_GAP = 8.dp
private val EMPTY_PADDING = 24.dp
private val EMPTY_GAP = 8.dp
private val MIN_TOUCH_SIZE = 48.dp
private val ACTION_END_PADDING = 4.dp
private const val ZERO_INSET = 0

const val TEST_TAG_STATS_UPDATE_BUTTON = "stats_update_button"

fun subjectCardTag(subjectId: String): String = "stats_subject_card_$subjectId"

fun whatIfIncreaseTag(subjectId: String): String = "what_if_inc_$subjectId"

fun whatIfDecreaseTag(subjectId: String): String = "what_if_dec_$subjectId"

fun whatIfAttendChipTag(subjectId: String): String = "what_if_attend_$subjectId"

fun whatIfSkipChipTag(subjectId: String): String = "what_if_skip_$subjectId"

@Composable
fun StatsRoute(
    modifier: Modifier = Modifier,
    onOpenUpdate: () -> Unit = {},
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    StatsScreen(
        state = uiState,
        onOpenUpdate = onOpenUpdate,
        onToggleSubject = viewModel::onToggleSubject,
        onSetWhatIfAction = viewModel::onSetWhatIfAction,
        onChangeWhatIfClasses = viewModel::onChangeWhatIfClasses,
        onSetWhatIfWeight = viewModel::onSetWhatIfWeight,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: StatsUiState,
    onToggleSubject: (String) -> Unit,
    onSetWhatIfAction: (String, WhatIfAction) -> Unit,
    onChangeWhatIfClasses: (String, Int) -> Unit,
    onSetWhatIfWeight: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenUpdate: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.tab_stats)) },
                actions = {
                    val updateCd = stringResource(R.string.stats_action_update_cd)
                    TextButton(
                        onClick = onOpenUpdate,
                        modifier =
                            Modifier
                                .padding(end = ACTION_END_PADDING)
                                .heightIn(min = MIN_TOUCH_SIZE)
                                .semantics { contentDescription = updateCd }
                                .testTag(TEST_TAG_STATS_UPDATE_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.stats_action_update))
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.isLoaded && !state.hasAnyData) {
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
                    text = stringResource(R.string.stats_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(EMPTY_GAP))
                Text(
                    text = stringResource(R.string.stats_empty_body),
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
                if (state.isLoaded) {
                    item(key = "overall") {
                        OverallStatsCard(
                            targetPercent = state.targetPercent,
                            count = state.overallCount,
                            percent = state.overallPercent,
                            targetStatus = state.overallStatus,
                        )
                    }
                }
                items(
                    items = state.subjects,
                    key = { it.stats.subjectId },
                ) { cardState ->
                    SubjectStatsCard(
                        cardState = cardState,
                        onToggle = { onToggleSubject(cardState.stats.subjectId) },
                        onSetAction = { onSetWhatIfAction(cardState.stats.subjectId, it) },
                        onChangeClasses = { onChangeWhatIfClasses(cardState.stats.subjectId, it) },
                        onSetWeight = { onSetWhatIfWeight(cardState.stats.subjectId, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OverallStatsCard(
    targetPercent: Int,
    count: AttendanceCount,
    percent: Double?,
    targetStatus: TargetStatus,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CARD_PADDING),
            horizontalArrangement = Arrangement.spacedBy(CARD_PADDING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AttendanceProgressRing(
                percent = percent,
                targetStatus = targetStatus,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.stats_overall_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.stats_target_label, targetPercent),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = stringResource(R.string.stats_periods_ratio, count.attended, count.total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TargetStatusSummaryLine(
                    targetStatus = targetStatus,
                    twoPeriodSkipAllowance = null,
                    twoPeriodClassesNeeded = null,
                )
            }
        }
    }
}

@Composable
private fun SubjectStatsCard(
    cardState: SubjectStatsCardUiState,
    onToggle: () -> Unit,
    onSetAction: (WhatIfAction) -> Unit,
    onChangeClasses: (Int) -> Unit,
    onSetWeight: (Int) -> Unit,
) {
    val stats = cardState.stats
    ElevatedCard(
        onClick = onToggle,
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(subjectCardTag(stats.subjectId)),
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
                horizontalArrangement = Arrangement.spacedBy(CARD_PADDING),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AttendanceProgressRing(
                    percent = stats.percent,
                    targetStatus = stats.targetStatus,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stats.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text =
                            stringResource(
                                R.string.stats_periods_ratio,
                                stats.count.attended,
                                stats.count.total,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TargetStatusSummaryLine(
                        targetStatus = stats.targetStatus,
                        twoPeriodSkipAllowance = stats.twoPeriodSkipAllowance,
                        twoPeriodClassesNeeded = stats.twoPeriodClassesNeeded,
                    )
                    Text(
                        text = stringResource(R.string.stats_bunk_count, stats.bunkCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!cardState.isExpanded) {
                Text(
                    text = stringResource(R.string.stats_what_if_tap_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                HorizontalDivider()
                WhatIfCalculatorSection(
                    subjectId = stats.subjectId,
                    whatIf = cardState.whatIf,
                    onSetAction = onSetAction,
                    onChangeClasses = onChangeClasses,
                    onSetWeight = onSetWeight,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StatsScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            StatsScreen(
                state =
                    StatsUiState(
                        isLoaded = true,
                        targetPercent = 75,
                        overallCount = AttendanceCount(28, 36),
                        overallPercent = 28 * 100.0 / 36,
                        overallStatus = TargetStatus.OnTrack(1),
                        hasAnyData = true,
                        subjects =
                            listOf(
                                SubjectStatsCardUiState(
                                    stats =
                                        SubjectAttendanceStats(
                                            subjectId = "s1",
                                            subjectName = "Maths",
                                            count = AttendanceCount(18, 22),
                                            percent = 18 * 100.0 / 22,
                                            targetStatus = TargetStatus.OnTrack(2),
                                            bunkCount = 1,
                                            slotWeights = setOf(1),
                                            allSlotsWeightTwo = false,
                                            twoPeriodSkipAllowance = null,
                                            twoPeriodClassesNeeded = null,
                                            defaultWhatIfWeight = 1,
                                            showWhatIfWeightToggle = false,
                                        ),
                                    isExpanded = true,
                                    whatIf =
                                        SubjectWhatIfUiState(
                                            action = WhatIfAction.SKIP,
                                            classes = 1,
                                            selectedWeight = 1,
                                            showWeightToggle = false,
                                            result =
                                                WhatIfResult(
                                                    count = AttendanceCount(18, 23),
                                                    percent = 18 * 100.0 / 23,
                                                    targetStatus = TargetStatus.OnTrack(1),
                                                ),
                                        ),
                                ),
                            ),
                    ),
                onToggleSubject = {},
                onSetWhatIfAction = { _, _ -> },
                onChangeWhatIfClasses = { _, _ -> },
                onSetWhatIfWeight = { _, _ -> },
            )
        }
    }
}
