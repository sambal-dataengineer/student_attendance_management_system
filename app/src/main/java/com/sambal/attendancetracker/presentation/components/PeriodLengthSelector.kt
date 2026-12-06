package com.sambal.attendancetracker.presentation.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.PeriodValidationResult
import com.sambal.attendancetracker.domain.model.SettingsValidator
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val MIN_TOUCH_HEIGHT = 48.dp
private val CHIP_SPACING = 8.dp
private val FIELD_TOP_SPACING = 12.dp
private val PREVIEW_PADDING = 16.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodLengthSelector(
    selectedPresetMinutes: Int?,
    isOtherSelected: Boolean,
    customInput: String,
    validationError: PeriodValidationResult?,
    onSelectPreset: (Int) -> Unit,
    onSelectOther: () -> Unit,
    onCustomInputChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
            verticalArrangement = Arrangement.spacedBy(CHIP_SPACING),
            modifier = Modifier.fillMaxWidth(),
        ) {
            SettingsValidator.PERIOD_PRESETS.forEach { preset ->
                FilterChip(
                    selected = !isOtherSelected && selectedPresetMinutes == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(text = stringResource(R.string.period_chip_minutes, preset)) },
                    modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
                )
            }
            FilterChip(
                selected = isOtherSelected,
                onClick = onSelectOther,
                label = { Text(text = stringResource(R.string.period_chip_other)) },
                modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
            )
        }

        if (isOtherSelected) {
            Spacer(modifier = Modifier.height(FIELD_TOP_SPACING))
            val errorText = validationError?.toErrorMessage()
            OutlinedTextField(
                value = customInput,
                onValueChange = onCustomInputChange,
                label = { Text(text = stringResource(R.string.period_custom_label)) },
                placeholder = { Text(text = stringResource(R.string.period_custom_placeholder)) },
                isError = errorText != null,
                supportingText =
                    errorText?.let { message ->
                        {
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(TEST_TAG_CUSTOM_PERIOD_INPUT),
            )
        }
    }
}

@Composable
private fun PeriodValidationResult.toErrorMessage(): String? =
    when (this) {
        is PeriodValidationResult.Valid -> null
        PeriodValidationResult.Empty -> stringResource(R.string.period_error_empty)
        PeriodValidationResult.NotANumber -> stringResource(R.string.period_error_not_number)
        is PeriodValidationResult.OutOfRange -> stringResource(R.string.period_error_range, min, max)
    }

const val TEST_TAG_CUSTOM_PERIOD_INPUT = "custom_period_input"

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeriodLengthSelectorPreview() {
    AttendanceTrackerTheme {
        Surface {
            PeriodLengthSelector(
                selectedPresetMinutes = null,
                isOtherSelected = true,
                customInput = "15",
                validationError =
                    PeriodValidationResult.OutOfRange(
                        min = AppSettings.MIN_PERIOD_MINUTES,
                        max = AppSettings.MAX_PERIOD_MINUTES,
                    ),
                onSelectPreset = {},
                onSelectOther = {},
                onCustomInputChange = {},
                modifier = Modifier.padding(PREVIEW_PADDING),
            )
        }
    }
}
