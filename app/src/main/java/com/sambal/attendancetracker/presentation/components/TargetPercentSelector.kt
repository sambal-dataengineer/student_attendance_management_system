package com.sambal.attendancetracker.presentation.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.TargetValidationResult
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import kotlin.math.roundToInt

private val STEPPER_TOUCH_SIZE = 48.dp
private val SECTION_SPACING = 12.dp
private val SLIDER_STEPS = AppSettings.MAX_TARGET_PERCENT - AppSettings.MIN_TARGET_PERCENT - 1
private val PREVIEW_PADDING = 16.dp

@Composable
fun TargetPercentSelector(
    targetPercent: Int,
    validationError: TargetValidationResult?,
    onValueChange: (Int) -> Unit,
    onValueCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped =
        targetPercent.coerceIn(
            AppSettings.MIN_TARGET_PERCENT,
            AppSettings.MAX_TARGET_PERCENT,
        )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FilledTonalIconButton(
                onClick = {
                    val next = (clamped - 1).coerceAtLeast(AppSettings.MIN_TARGET_PERCENT)
                    onValueChange(next)
                    onValueCommit(next)
                },
                enabled = clamped > AppSettings.MIN_TARGET_PERCENT,
                modifier = Modifier.size(STEPPER_TOUCH_SIZE),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_remove),
                    contentDescription = stringResource(R.string.target_decrease_cd),
                )
            }

            Text(
                text = stringResource(R.string.target_percent_value, targetPercent),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            FilledTonalIconButton(
                onClick = {
                    val next = (clamped + 1).coerceAtMost(AppSettings.MAX_TARGET_PERCENT)
                    onValueChange(next)
                    onValueCommit(next)
                },
                enabled = clamped < AppSettings.MAX_TARGET_PERCENT,
                modifier = Modifier.size(STEPPER_TOUCH_SIZE),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = stringResource(R.string.target_increase_cd),
                )
            }
        }

        Spacer(modifier = Modifier.height(SECTION_SPACING))

        val sliderDescription = stringResource(R.string.target_percent_value, clamped)
        Slider(
            value = clamped.toFloat(),
            onValueChange = { raw -> onValueChange(raw.roundToInt()) },
            onValueChangeFinished = { onValueCommit(clamped) },
            valueRange = AppSettings.MIN_TARGET_PERCENT.toFloat()..AppSettings.MAX_TARGET_PERCENT.toFloat(),
            steps = SLIDER_STEPS,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = sliderDescription },
        )

        if (validationError is TargetValidationResult.OutOfRange) {
            Spacer(modifier = Modifier.height(SECTION_SPACING))
            Text(
                text =
                    stringResource(
                        R.string.target_error_range,
                        validationError.min,
                        validationError.max,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(modifier = Modifier.height(SECTION_SPACING))

        Text(
            text = stringResource(R.string.onboarding_target_explanation),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TargetPercentSelectorPreview() {
    AttendanceTrackerTheme {
        Surface {
            TargetPercentSelector(
                targetPercent = 75,
                validationError = null,
                onValueChange = {},
                onValueCommit = {},
                modifier = Modifier.padding(PREVIEW_PADDING),
            )
        }
    }
}
