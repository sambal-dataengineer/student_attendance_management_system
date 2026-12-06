package com.sambal.attendancetracker.presentation.settings

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.BuildConfig
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.components.PeriodLengthSelector
import com.sambal.attendancetracker.presentation.components.TargetPercentSelector
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val SCREEN_PADDING = 20.dp
private val ITEM_GAP = 12.dp
private val SECTION_GAP = 24.dp
private const val ZERO_INSET = 0

@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.settings_saved_confirmation)

    LaunchedEffect(viewModel, savedMessage) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.Saved -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = savedMessage,
                        duration = SnackbarDuration.Short,
                    )
                }
            }
        }
    }

    SettingsScreen(
        state = uiState,
        versionName = BuildConfig.VERSION_NAME,
        snackbarHostState = snackbarHostState,
        onSelectPreset = viewModel::onSelectPreset,
        onSelectOther = viewModel::onSelectOther,
        onCustomInputChange = viewModel::onCustomPeriodInputChange,
        onTargetValueChange = { percent -> viewModel.onTargetPercentChange(percent, commit = false) },
        onTargetValueCommit = { percent -> viewModel.onTargetPercentChange(percent, commit = true) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    versionName: String,
    snackbarHostState: SnackbarHostState,
    onSelectPreset: (Int) -> Unit,
    onSelectOther: () -> Unit,
    onCustomInputChange: (String) -> Unit,
    onTargetValueChange: (Int) -> Unit,
    onTargetValueCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.settings_title)) },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
        ) {
            Text(
                text = stringResource(R.string.settings_period_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            PeriodLengthSelector(
                selectedPresetMinutes = state.selectedPresetMinutes,
                isOtherSelected = state.isOtherSelected,
                customInput = state.customPeriodInput,
                validationError = state.periodError,
                onSelectPreset = onSelectPreset,
                onSelectOther = onSelectOther,
                onCustomInputChange = onCustomInputChange,
            )

            Spacer(modifier = Modifier.height(SECTION_GAP))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_target_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(ITEM_GAP))
            TargetPercentSelector(
                targetPercent = state.targetPercent,
                validationError = state.targetError,
                onValueChange = onTargetValueChange,
                onValueCommit = onTargetValueCommit,
            )

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.height(SECTION_GAP))

            Text(
                text = stringResource(R.string.settings_app_version, versionName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            SettingsScreen(
                state = SettingsUiState(isLoaded = true),
                versionName = "1.0",
                snackbarHostState = remember { SnackbarHostState() },
                onSelectPreset = {},
                onSelectOther = {},
                onCustomInputChange = {},
                onTargetValueChange = {},
                onTargetValueCommit = {},
            )
        }
    }
}
