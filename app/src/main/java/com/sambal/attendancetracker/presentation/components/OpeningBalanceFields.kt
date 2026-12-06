package com.sambal.attendancetracker.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.OpeningBalanceValidationResult

private val FIELD_SPACING = 12.dp
private val ERROR_TOP_SPACING = 8.dp

const val TEST_TAG_OPENING_ATTENDED = "opening_attended_input"
const val TEST_TAG_OPENING_TOTAL = "opening_total_input"

@Composable
fun OpeningBalanceFields(
    attendedInput: String,
    totalInput: String,
    validationError: OpeningBalanceValidationResult?,
    onAttendedChange: (String) -> Unit,
    onTotalChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val errorText = validationError?.toErrorMessage()
    val isError = errorText != null

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FIELD_SPACING),
        ) {
            OutlinedTextField(
                value = attendedInput,
                onValueChange = onAttendedChange,
                label = { Text(text = stringResource(R.string.onboarding_opening_attended_label)) },
                singleLine = true,
                isError = isError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag(TEST_TAG_OPENING_ATTENDED),
            )
            OutlinedTextField(
                value = totalInput,
                onValueChange = onTotalChange,
                label = { Text(text = stringResource(R.string.onboarding_opening_total_label)) },
                singleLine = true,
                isError = isError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag(TEST_TAG_OPENING_TOTAL),
            )
        }
        if (errorText != null) {
            Spacer(modifier = Modifier.height(ERROR_TOP_SPACING))
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun OpeningBalanceValidationResult.toErrorMessage(): String? =
    when (this) {
        is OpeningBalanceValidationResult.Valid -> null
        OpeningBalanceValidationResult.Incomplete ->
            stringResource(R.string.opening_balance_error_incomplete)
        OpeningBalanceValidationResult.InvalidNumbers ->
            stringResource(R.string.opening_balance_error_invalid_numbers)
        OpeningBalanceValidationResult.AttendedExceedsTotal ->
            stringResource(R.string.opening_balance_error_attended_exceeds_total)
    }
