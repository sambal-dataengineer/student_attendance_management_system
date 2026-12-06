package com.sambal.attendancetracker.presentation.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val SCREEN_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val SECTION_GAP = 16.dp
private val ITEM_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val ZERO_INSET = 0

const val TEST_TAG_DELETE_DATA_INPUT = "delete_data_confirmation_input"
const val TEST_TAG_DELETE_DATA_CONFIRM_BUTTON = "delete_data_confirm_button"

@Composable
fun DeleteDataRoute(
    onNavigateBack: () -> Unit,
    onDeletedResetToOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DeleteDataViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                DeleteDataEvent.DeletedResetToOnboarding -> onDeletedResetToOnboarding()
            }
        }
    }

    DeleteDataScreen(
        state = state,
        onNavigateBack = onNavigateBack,
        onConfirmationInputChange = viewModel::onConfirmationInputChange,
        onConfirmDeleteAll = viewModel::onConfirmDeleteAll,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteDataScreen(
    state: DeleteDataUiState,
    onNavigateBack: () -> Unit,
    onConfirmationInputChange: (String) -> Unit,
    onConfirmDeleteAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.delete_data_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        enabled = !state.isDeleting,
                        modifier = Modifier.heightIn(min = MIN_TOUCH_HEIGHT),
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
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(SCREEN_PADDING),
            verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(CARD_PADDING),
                    verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
                ) {
                    Text(
                        text = stringResource(R.string.delete_data_warning_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = stringResource(R.string.delete_data_explanation),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = stringResource(R.string.delete_data_instruction),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedTextField(
                value = state.confirmationInput,
                onValueChange = onConfirmationInputChange,
                label = { Text(text = stringResource(R.string.delete_data_field_label)) },
                placeholder = { Text(text = stringResource(R.string.delete_data_field_placeholder)) },
                singleLine = true,
                enabled = !state.isDeleting,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(TEST_TAG_DELETE_DATA_INPUT),
            )

            Spacer(modifier = Modifier.height(ITEM_GAP))

            Button(
                onClick = onConfirmDeleteAll,
                enabled = state.isConfirmEnabled && !state.isDeleting,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = MIN_TOUCH_HEIGHT)
                        .testTag(TEST_TAG_DELETE_DATA_CONFIRM_BUTTON),
            ) {
                Text(text = stringResource(R.string.delete_data_confirm_button))
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DeleteDataScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            DeleteDataScreen(
                state = DeleteDataUiState(confirmationInput = "DELETE", isConfirmEnabled = true),
                onNavigateBack = {},
                onConfirmationInputChange = {},
                onConfirmDeleteAll = {},
            )
        }
    }
}
