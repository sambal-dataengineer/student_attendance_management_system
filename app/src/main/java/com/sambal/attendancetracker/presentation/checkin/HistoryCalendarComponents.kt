package com.sambal.attendancetracker.presentation.checkin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.calendar.CalendarClassRecord
import com.sambal.attendancetracker.domain.calendar.DayStatus
import com.sambal.attendancetracker.domain.calendar.HolidayEditability
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.usecase.CalendarDayData
import com.sambal.attendancetracker.presentation.components.AnswerButtonsFlow
import com.sambal.attendancetracker.presentation.theme.AttendanceTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CELL_CORNER_RADIUS = 10.dp
private val CELL_MIN_HEIGHT = 52.dp
private val TODAY_BORDER_WIDTH = 2.dp
private val SYMBOL_SIZE = 12.dp
private val UNANSWERED_DOT_SIZE = 5.dp
private val SYMBOL_ROW_GAP = 4.dp
private val LEGEND_SWATCH_SIZE = 20.dp
private val LEGEND_SWATCH_CORNER = 6.dp
private val LEGEND_ITEM_GAP = 6.dp
private val LEGEND_FLOW_HORIZONTAL_GAP = 14.dp
private val LEGEND_FLOW_VERTICAL_GAP = 8.dp
private val SHEET_HORIZONTAL_PADDING = 24.dp
private val SHEET_BOTTOM_PADDING = 24.dp
private val SHEET_ITEM_GAP = 12.dp
private val CLASS_CARD_PADDING = 12.dp
private val CLASS_CARD_INNER_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val WEIGHT_TWO = 2
private const val SYMBOL_STROKE_DP = 1.8f
private const val HALF_CIRCLE_START_ANGLE = 90f
private const val HALF_CIRCLE_SWEEP = 180f

private val ACCESSIBILITY_DAY_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM", Locale.US)

private val SHEET_HEADER_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.US)

@Composable
internal fun CalendarDayCell(
    day: CalendarDayData,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (containerColor, contentColor) = dayCellColors(day.evaluation.status)
    val todayRing =
        if (day.isToday) {
            BorderStroke(TODAY_BORDER_WIDTH, MaterialTheme.colorScheme.primary)
        } else {
            null
        }
    val cellDescription = dayAccessibilityDescription(day = day, today = today)

    Surface(
        modifier =
            modifier
                .heightIn(min = CELL_MIN_HEIGHT)
                .semantics(mergeDescendants = true) {
                    contentDescription = cellDescription
                }.testTag(calendarDayCellTag(day.date))
                .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(CELL_CORNER_RADIUS),
        color = containerColor,
        border = todayRing,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = SYMBOL_ROW_GAP),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
            )
            Spacer(modifier = Modifier.height(SYMBOL_ROW_GAP))
            Row(
                modifier = Modifier.height(SYMBOL_SIZE),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SYMBOL_ROW_GAP),
            ) {
                if (day.evaluation.status != DayStatus.GREY) {
                    DayStatusSymbol(
                        status = day.evaluation.status,
                        tint = contentColor,
                        modifier = Modifier.size(SYMBOL_SIZE),
                    )
                }
                if (day.evaluation.hasUnanswered) {
                    UnansweredDot(
                        tint = contentColor,
                        modifier = Modifier.size(UNANSWERED_DOT_SIZE),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayStatusSymbol(
    status: DayStatus,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokePx = SYMBOL_STROKE_DP.dp.toPx()
        when (status) {
            DayStatus.GREEN -> {
                val path =
                    Path().apply {
                        moveTo(size.width * 0.16f, size.height * 0.54f)
                        lineTo(size.width * 0.42f, size.height * 0.80f)
                        lineTo(size.width * 0.86f, size.height * 0.22f)
                    }
                drawPath(
                    path = path,
                    color = tint,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            DayStatus.RED -> {
                val inset = size.minDimension * 0.20f
                drawLine(
                    color = tint,
                    start = Offset(inset, inset),
                    end = Offset(size.width - inset, size.height - inset),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width - inset, inset),
                    end = Offset(inset, size.height - inset),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round,
                )
            }
            DayStatus.BLUE -> {
                val diameter = size.minDimension - strokePx
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                drawArc(
                    color = tint,
                    startAngle = HALF_CIRCLE_START_ANGLE,
                    sweepAngle = HALF_CIRCLE_SWEEP,
                    useCenter = true,
                    topLeft = topLeft,
                    size = arcSize,
                )
                drawCircle(
                    color = tint,
                    radius = diameter / 2f,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = strokePx),
                )
            }
            DayStatus.HOLIDAY -> {
                // Four-point diamond marker so holiday cells stay distinguishable without color.
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val radius = size.minDimension * 0.36f
                val diamond =
                    Path().apply {
                        moveTo(centerX, centerY - radius)
                        lineTo(centerX + radius, centerY)
                        lineTo(centerX, centerY + radius)
                        lineTo(centerX - radius, centerY)
                        close()
                    }
                drawPath(path = diamond, color = tint)
            }
            DayStatus.GREY -> Unit
        }
    }
}

@Composable
private fun UnansweredDot(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        drawCircle(color = tint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalendarLegend() {
    val semanticColors = AttendanceTheme.colors
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(LEGEND_FLOW_HORIZONTAL_GAP),
        verticalArrangement = Arrangement.spacedBy(LEGEND_FLOW_VERTICAL_GAP),
    ) {
        LegendStatusItem(
            containerColor = semanticColors.onTrackContainer,
            contentColor = semanticColors.onOnTrackContainer,
            status = DayStatus.GREEN,
            label = stringResource(R.string.calendar_legend_attended),
        )
        LegendStatusItem(
            containerColor = semanticColors.behindContainer,
            contentColor = semanticColors.onBehindContainer,
            status = DayStatus.RED,
            label = stringResource(R.string.calendar_legend_absent),
        )
        LegendStatusItem(
            containerColor = semanticColors.mixedContainer,
            contentColor = semanticColors.onMixedContainer,
            status = DayStatus.BLUE,
            label = stringResource(R.string.calendar_legend_mixed),
        )
        LegendStatusItem(
            containerColor = semanticColors.holidayContainer,
            contentColor = semanticColors.onHolidayContainer,
            status = DayStatus.HOLIDAY,
            label = stringResource(R.string.calendar_legend_holiday),
        )
        LegendStatusItem(
            containerColor = semanticColors.calendarGreyContainer,
            contentColor = semanticColors.onCalendarGreyContainer,
            status = DayStatus.GREY,
            label = stringResource(R.string.calendar_legend_grey),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LEGEND_ITEM_GAP),
        ) {
            Surface(
                modifier = Modifier.size(LEGEND_SWATCH_SIZE),
                shape = RoundedCornerShape(LEGEND_SWATCH_CORNER),
                color = semanticColors.calendarGreyContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    UnansweredDot(
                        tint = semanticColors.onCalendarGreyContainer,
                        modifier = Modifier.size(UNANSWERED_DOT_SIZE),
                    )
                }
            }
            Text(
                text = stringResource(R.string.calendar_legend_unanswered),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LegendStatusItem(
    containerColor: Color,
    contentColor: Color,
    status: DayStatus,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LEGEND_ITEM_GAP),
    ) {
        Surface(
            modifier = Modifier.size(LEGEND_SWATCH_SIZE),
            shape = RoundedCornerShape(LEGEND_SWATCH_CORNER),
            color = containerColor,
        ) {
            if (status != DayStatus.GREY) {
                Box(contentAlignment = Alignment.Center) {
                    DayStatusSymbol(
                        status = status,
                        tint = contentColor,
                        modifier = Modifier.size(SYMBOL_SIZE),
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CalendarDayBottomSheetContent(
    day: CalendarDayData,
    onAnswerClass: (CalendarClassRecord, Answer) -> Unit,
    onMarkHoliday: () -> Unit,
    onRemoveHoliday: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SHEET_HORIZONTAL_PADDING)
                .padding(bottom = SHEET_BOTTOM_PADDING)
                .testTag(TEST_TAG_CALENDAR_DAY_SHEET),
        verticalArrangement = Arrangement.spacedBy(SHEET_ITEM_GAP),
    ) {
        Text(
            text = day.date.format(SHEET_HEADER_FORMATTER),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        HolidayControlsSection(
            isHoliday = day.isHoliday,
            editability = day.holidayEditability,
            onMarkHoliday = onMarkHoliday,
            onRemoveHoliday = onRemoveHoliday,
        )

        if (!day.isHoliday && day.isBeforeAnswerWindow && day.classes.isNotEmpty()) {
            Text(
                text = stringResource(R.string.calendar_sheet_locked_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(TEST_TAG_CALENDAR_SHEET_LOCKED_NOTE),
            )
        }

        when {
            day.isHoliday -> {
                Text(
                    text = stringResource(R.string.calendar_sheet_holiday),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            day.classes.isEmpty() -> {
                Text(
                    text = stringResource(R.string.calendar_sheet_no_classes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                LazyColumn(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(SHEET_ITEM_GAP),
                ) {
                    items(
                        items = day.classes,
                        key = { "${it.subjectName}_${it.timeRange.start}_${it.checkInId ?: "slot"}" },
                    ) { record ->
                        CalendarSheetClassRow(
                            record = record,
                            isInAnswerWindow = day.isInAnswerWindow,
                            onAnswer = { answer -> onAnswerClass(record, answer) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HolidayControlsSection(
    isHoliday: Boolean,
    editability: HolidayEditability,
    onMarkHoliday: () -> Unit,
    onRemoveHoliday: () -> Unit,
) {
    when (editability) {
        HolidayEditability.ALLOWED -> {
            if (isHoliday) {
                OutlinedButton(
                    onClick = onRemoveHoliday,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_CALENDAR_REMOVE_HOLIDAY_BUTTON),
                ) {
                    Text(text = stringResource(R.string.calendar_remove_holiday_button))
                }
            } else {
                OutlinedButton(
                    onClick = onMarkHoliday,
                    modifier =
                        Modifier
                            .heightIn(min = MIN_TOUCH_HEIGHT)
                            .testTag(TEST_TAG_CALENDAR_MARK_HOLIDAY_BUTTON),
                ) {
                    Text(text = stringResource(R.string.calendar_mark_holiday_button))
                }
            }
        }
        HolidayEditability.LOCKED_ANSWERED -> {
            Text(
                text = stringResource(R.string.calendar_holiday_locked_answered),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(TEST_TAG_CALENDAR_HOLIDAY_LOCKED_MESSAGE),
            )
        }
        HolidayEditability.LOCKED_PAST -> Unit
    }
}

@Composable
private fun CalendarSheetClassRow(
    record: CalendarClassRecord,
    isInAnswerWindow: Boolean,
    onAnswer: (Answer) -> Unit,
) {
    val canEdit = isInAnswerWindow && record.hasEnded && record.checkInId != null
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(CLASS_CARD_PADDING),
            verticalArrangement = Arrangement.spacedBy(CLASS_CARD_INNER_GAP),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = TimeFormatter.formatRange12Hour(record.timeRange),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!canEdit) {
                    Text(
                        text =
                            if (!record.hasEnded) {
                                stringResource(R.string.calendar_result_not_started)
                            } else {
                                calendarResultLabel(record.answer)
                            },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (record.weight == WEIGHT_TWO) {
                    Text(
                        text = stringResource(R.string.slot_two_periods_badge),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (canEdit) {
                AnswerButtonsFlow(
                    checkInId = requireNotNull(record.checkInId),
                    weight = record.weight,
                    onAnswer = onAnswer,
                    selectedAnswer = record.answer,
                )
            }
        }
    }
}

@Composable
private fun calendarResultLabel(answer: Answer?): String =
    when (answer) {
        Answer.ATTENDED -> stringResource(R.string.calendar_result_attended)
        Answer.ABSENT -> stringResource(R.string.calendar_result_absent)
        Answer.PARTIAL -> stringResource(R.string.calendar_result_partial)
        Answer.BUNKED -> stringResource(R.string.calendar_result_bunked)
        Answer.CANCELLED -> stringResource(R.string.calendar_result_cancelled)
        Answer.HOLIDAY -> stringResource(R.string.calendar_result_holiday)
        null -> stringResource(R.string.calendar_result_not_answered)
    }

@Composable
private fun dayCellColors(status: DayStatus): Pair<Color, Color> {
    val semantic = AttendanceTheme.colors
    return when (status) {
        DayStatus.GREEN -> semantic.onTrackContainer to semantic.onOnTrackContainer
        DayStatus.RED -> semantic.behindContainer to semantic.onBehindContainer
        DayStatus.BLUE -> semantic.mixedContainer to semantic.onMixedContainer
        DayStatus.HOLIDAY -> semantic.holidayContainer to semantic.onHolidayContainer
        DayStatus.GREY -> semantic.calendarGreyContainer to semantic.onCalendarGreyContainer
    }
}

@Composable
private fun dayAccessibilityDescription(
    day: CalendarDayData,
    today: LocalDate,
): String {
    val dateLabel = day.date.format(ACCESSIBILITY_DAY_FORMATTER)
    val base =
        when (day.evaluation.status) {
            DayStatus.HOLIDAY -> stringResource(R.string.calendar_day_cd_holiday, dateLabel)
            DayStatus.GREEN ->
                stringResource(
                    if (day.evaluation.hasUnanswered) {
                        R.string.calendar_day_cd_attended_unanswered
                    } else {
                        R.string.calendar_day_cd_attended
                    },
                    dateLabel,
                )
            DayStatus.RED ->
                stringResource(
                    if (day.evaluation.hasUnanswered) {
                        R.string.calendar_day_cd_absent_unanswered
                    } else {
                        R.string.calendar_day_cd_absent
                    },
                    dateLabel,
                )
            DayStatus.BLUE ->
                stringResource(
                    if (day.evaluation.hasUnanswered) {
                        R.string.calendar_day_cd_mixed_unanswered
                    } else {
                        R.string.calendar_day_cd_mixed
                    },
                    dateLabel,
                )
            DayStatus.GREY ->
                when {
                    day.date.isAfter(today) -> stringResource(R.string.calendar_day_cd_future, dateLabel)
                    day.evaluation.hasUnanswered -> stringResource(R.string.calendar_day_cd_unanswered, dateLabel)
                    else -> stringResource(R.string.calendar_day_cd_no_classes, dateLabel)
                }
        }
    return if (day.isToday) {
        stringResource(R.string.calendar_day_cd_today_suffix, base)
    } else {
        base
    }
}
