package com.sambal.attendancetracker.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val BUTTON_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private val BUTTON_HORIZONTAL_PADDING = 12.dp
private val BUTTON_VERTICAL_PADDING = 8.dp
private const val WEIGHT_TWO = 2

private val DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

private val FULL_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

fun LocalDate.formatShortDisplay(): String = format(DATE_FORMATTER)

fun LocalDate.formatFullDisplay(): String = format(FULL_DATE_FORMATTER)

fun answerButtonTag(
    checkInId: String,
    answer: Answer,
): String = "answer_btn_${checkInId}_${answer.name}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnswerButtonsFlow(
    checkInId: String,
    weight: Int,
    onAnswer: (Answer) -> Unit,
    modifier: Modifier = Modifier,
    selectedAnswer: Answer? = null,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BUTTON_GAP),
        verticalArrangement = Arrangement.spacedBy(BUTTON_GAP),
    ) {
        AnswerButton(
            label = stringResource(R.string.answer_button_attended),
            primary = selectedAnswer == null,
            selected = selectedAnswer == Answer.ATTENDED,
            onClick = { onAnswer(Answer.ATTENDED) },
            modifier = Modifier.testTag(answerButtonTag(checkInId, Answer.ATTENDED)),
        )
        if (weight == WEIGHT_TWO) {
            AnswerButton(
                label = stringResource(R.string.answer_button_partial),
                primary = false,
                selected = selectedAnswer == Answer.PARTIAL,
                onClick = { onAnswer(Answer.PARTIAL) },
                modifier = Modifier.testTag(answerButtonTag(checkInId, Answer.PARTIAL)),
            )
        }
        AnswerButton(
            label = stringResource(R.string.answer_button_absent),
            primary = false,
            selected = selectedAnswer == Answer.ABSENT,
            onClick = { onAnswer(Answer.ABSENT) },
            modifier = Modifier.testTag(answerButtonTag(checkInId, Answer.ABSENT)),
        )
        AnswerButton(
            label = stringResource(R.string.answer_button_bunked),
            primary = false,
            selected = selectedAnswer == Answer.BUNKED,
            onClick = { onAnswer(Answer.BUNKED) },
            modifier = Modifier.testTag(answerButtonTag(checkInId, Answer.BUNKED)),
        )
        AnswerButton(
            label = stringResource(R.string.answer_button_cancelled),
            primary = false,
            selected = selectedAnswer == Answer.CANCELLED,
            onClick = { onAnswer(Answer.CANCELLED) },
            modifier = Modifier.testTag(answerButtonTag(checkInId, Answer.CANCELLED)),
        )
    }
}

@Composable
private fun AnswerButton(
    label: String,
    primary: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val padding =
        PaddingValues(
            horizontal = BUTTON_HORIZONTAL_PADDING,
            vertical = BUTTON_VERTICAL_PADDING,
        )
    val buttonModifier =
        modifier
            .heightIn(min = MIN_TOUCH_HEIGHT)
            .semantics { this.selected = selected }
    when {
        selected -> {
            Button(
                onClick = onClick,
                modifier = buttonModifier,
                contentPadding = padding,
            ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
            }
        }
        primary -> {
            FilledTonalButton(
                onClick = onClick,
                modifier = buttonModifier,
                contentPadding = padding,
            ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
            }
        }
        else -> {
            OutlinedButton(
                onClick = onClick,
                modifier = buttonModifier,
                contentPadding = padding,
            ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun StatusEmojiIcon(
    emoji: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = emoji,
        style = MaterialTheme.typography.titleLarge,
        modifier =
            modifier.semantics {
                contentDescription = description
            },
    )
}

@Composable
fun checkInPromptText(
    subjectName: String,
    formattedTimeRange: String,
    formattedEndTime: String,
    weight: Int,
    isLate: Boolean,
): String =
    when {
        isLate -> stringResource(R.string.checkin_prompt_late, subjectName, formattedEndTime)
        weight == WEIGHT_TWO ->
            stringResource(R.string.checkin_prompt_weight_two, subjectName, formattedTimeRange)
        else -> stringResource(R.string.checkin_prompt_regular, subjectName, formattedTimeRange)
    }

@Composable
fun checkInConfirmationText(
    subjectName: String,
    answer: Answer,
    count: AttendanceCount,
    percent: Double?,
    targetStatus: TargetStatus,
    targetPercent: Int,
): String =
    when (answer) {
        Answer.CANCELLED -> stringResource(R.string.confirmation_cancelled)
        Answer.HOLIDAY -> stringResource(R.string.confirmation_holiday)
        Answer.ATTENDED, Answer.PARTIAL, Answer.ABSENT, Answer.BUNKED -> {
            val recorded = recordedHeaderText(subjectName = subjectName, answer = answer)
            val statsPart =
                if (percent == null || targetStatus is TargetStatus.NoData) {
                    stringResource(R.string.confirmation_stats_no_data)
                } else {
                    val nowPart =
                        stringResource(
                            R.string.confirmation_stats_now,
                            percent.roundToInt(),
                            count.attended,
                            count.total,
                        )
                    val targetPart =
                        when (targetStatus) {
                            is TargetStatus.OnTrack ->
                                stringResource(
                                    R.string.confirmation_can_skip,
                                    targetStatus.skipAllowance,
                                )
                            is TargetStatus.Behind ->
                                stringResource(
                                    R.string.confirmation_need_attend,
                                    targetStatus.classesNeeded,
                                    targetPercent,
                                )
                            TargetStatus.NoData -> ""
                        }
                    "$nowPart $targetPart"
                }
            "$recorded $statsPart"
        }
    }

@Composable
private fun recordedHeaderText(
    subjectName: String,
    answer: Answer,
): String =
    when (answer) {
        Answer.ATTENDED -> stringResource(R.string.confirmation_recorded_attended, subjectName)
        Answer.PARTIAL -> stringResource(R.string.confirmation_recorded_partial, subjectName)
        Answer.ABSENT -> stringResource(R.string.confirmation_recorded_absent, subjectName)
        Answer.BUNKED -> stringResource(R.string.confirmation_recorded_bunked, subjectName)
        Answer.CANCELLED -> stringResource(R.string.confirmation_cancelled)
        Answer.HOLIDAY -> stringResource(R.string.confirmation_holiday)
    }
