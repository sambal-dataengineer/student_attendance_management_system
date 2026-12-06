package com.sambal.attendancetracker.presentation.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.usecase.WhatIfAction
import com.sambal.attendancetracker.presentation.theme.AttendanceTheme
import kotlin.math.roundToInt

private val INNER_GAP = 8.dp
private val RING_SIZE = 68.dp
private val RING_STROKE = 7.dp
private val ICON_BUTTON_SIZE = 48.dp
private val CHIP_MIN_HEIGHT = 48.dp
private const val FULL_CIRCLE_DEGREES = 360f
private const val START_ANGLE_TOP = -90f
private const val PERCENT_MAX = 100f
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2
private const val MAX_WHAT_IF_CLASSES = 20

@Composable
internal fun AttendanceProgressRing(
    percent: Double?,
    targetStatus: TargetStatus,
) {
    val activeColor = semanticColorFor(targetStatus)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val sweepFraction = ((percent ?: 0.0).toFloat() / PERCENT_MAX).coerceIn(0f, 1f)

    Box(
        modifier = Modifier.size(RING_SIZE),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = Stroke(width = RING_STROKE.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = FULL_CIRCLE_DEGREES,
                useCenter = false,
                style = stroke,
            )
            if (percent != null) {
                drawArc(
                    color = activeColor,
                    startAngle = START_ANGLE_TOP,
                    sweepAngle = FULL_CIRCLE_DEGREES * sweepFraction,
                    useCenter = false,
                    style = stroke,
                )
            }
        }
        Text(
            text =
                if (percent == null) {
                    "\u2014"
                } else {
                    stringResource(R.string.stats_percent_value, percent.roundToInt())
                },
            style = MaterialTheme.typography.labelLarge,
            color = activeColor,
        )
    }
}

@Composable
internal fun TargetStatusSummaryLine(
    targetStatus: TargetStatus,
    twoPeriodSkipAllowance: Int?,
    twoPeriodClassesNeeded: Int?,
) {
    val color = semanticColorFor(targetStatus)
    val text =
        when (targetStatus) {
            TargetStatus.NoData -> stringResource(R.string.stats_no_data_yet)
            is TargetStatus.OnTrack -> {
                val prefix = stringResource(R.string.stats_status_on_track_prefix)
                val skip = stringResource(R.string.stats_can_skip, targetStatus.skipAllowance)
                val twoPeriodNote =
                    if (twoPeriodSkipAllowance != null) {
                        stringResource(R.string.stats_two_period_classes, twoPeriodSkipAllowance)
                    } else {
                        ""
                    }
                "$prefix \u00B7 $skip$twoPeriodNote"
            }
            is TargetStatus.Behind -> {
                val prefix = stringResource(R.string.stats_status_behind_prefix)
                val need = stringResource(R.string.stats_attend_more, targetStatus.classesNeeded)
                val twoPeriodNote =
                    if (twoPeriodClassesNeeded != null) {
                        stringResource(R.string.stats_two_period_classes, twoPeriodClassesNeeded)
                    } else {
                        ""
                    }
                "$prefix \u00B7 $need$twoPeriodNote"
            }
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
    )
}

@Composable
internal fun WhatIfCalculatorSection(
    subjectId: String,
    whatIf: SubjectWhatIfUiState,
    onSetAction: (WhatIfAction) -> Unit,
    onChangeClasses: (Int) -> Unit,
    onSetWeight: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(INNER_GAP)) {
        Text(
            text = stringResource(R.string.stats_what_if_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(INNER_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = whatIf.action == WhatIfAction.SKIP,
                onClick = { onSetAction(WhatIfAction.SKIP) },
                label = { Text(stringResource(R.string.stats_what_if_skip)) },
                modifier =
                    Modifier
                        .heightIn(min = CHIP_MIN_HEIGHT)
                        .testTag(whatIfSkipChipTag(subjectId)),
            )
            FilterChip(
                selected = whatIf.action == WhatIfAction.ATTEND,
                onClick = { onSetAction(WhatIfAction.ATTEND) },
                label = { Text(stringResource(R.string.stats_what_if_attend)) },
                modifier =
                    Modifier
                        .heightIn(min = CHIP_MIN_HEIGHT)
                        .testTag(whatIfAttendChipTag(subjectId)),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(INNER_GAP),
        ) {
            IconButton(
                onClick = { onChangeClasses(-1) },
                enabled = whatIf.classes > 0,
                modifier =
                    Modifier
                        .sizeIn(minWidth = ICON_BUTTON_SIZE, minHeight = ICON_BUTTON_SIZE)
                        .testTag(whatIfDecreaseTag(subjectId)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_remove),
                    contentDescription = stringResource(R.string.stats_what_if_decrease_cd),
                )
            }
            Text(
                text = stringResource(R.string.stats_what_if_classes_count, whatIf.classes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            IconButton(
                onClick = { onChangeClasses(1) },
                enabled = whatIf.classes < MAX_WHAT_IF_CLASSES,
                modifier =
                    Modifier
                        .sizeIn(minWidth = ICON_BUTTON_SIZE, minHeight = ICON_BUTTON_SIZE)
                        .testTag(whatIfIncreaseTag(subjectId)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.stats_what_if_increase_cd),
                )
            }
        }
        if (whatIf.showWeightToggle) {
            Row(horizontalArrangement = Arrangement.spacedBy(INNER_GAP)) {
                FilterChip(
                    selected = whatIf.selectedWeight == WEIGHT_ONE,
                    onClick = { onSetWeight(WEIGHT_ONE) },
                    label = { Text(stringResource(R.string.stats_what_if_weight_one)) },
                    modifier = Modifier.heightIn(min = CHIP_MIN_HEIGHT),
                )
                FilterChip(
                    selected = whatIf.selectedWeight == WEIGHT_TWO,
                    onClick = { onSetWeight(WEIGHT_TWO) },
                    label = { Text(stringResource(R.string.stats_what_if_weight_two)) },
                    modifier = Modifier.heightIn(min = CHIP_MIN_HEIGHT),
                )
            }
        }
        val resultText =
            if (whatIf.result.percent == null) {
                stringResource(
                    R.string.stats_what_if_result_no_data,
                    whatIf.result.count.attended,
                    whatIf.result.count.total,
                )
            } else {
                stringResource(
                    R.string.stats_what_if_result,
                    whatIf.result.percent.roundToInt(),
                    whatIf.result.count.attended,
                    whatIf.result.count.total,
                )
            }
        Text(
            text = resultText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TargetStatusSummaryLine(
            targetStatus = whatIf.result.targetStatus,
            twoPeriodSkipAllowance = null,
            twoPeriodClassesNeeded = null,
        )
    }
}

@Composable
internal fun semanticColorFor(targetStatus: TargetStatus): Color =
    when (targetStatus) {
        is TargetStatus.OnTrack -> AttendanceTheme.colors.onTrack
        is TargetStatus.Behind -> AttendanceTheme.colors.behind
        TargetStatus.NoData -> MaterialTheme.colorScheme.onSurfaceVariant
    }
