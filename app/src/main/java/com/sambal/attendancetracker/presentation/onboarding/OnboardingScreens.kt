package com.sambal.attendancetracker.presentation.onboarding

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.components.PeriodLengthSelector
import com.sambal.attendancetracker.presentation.components.TargetPercentSelector
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme

private val SCREEN_HORIZONTAL_PADDING = 24.dp
private val SCREEN_VERTICAL_PADDING = 16.dp
private val SECTION_GAP = 16.dp
private val TITLE_GAP = 8.dp
private val BUTTON_MIN_HEIGHT = 48.dp
private val BACK_BUTTON_SIZE = 48.dp

private const val STEP_WELCOME = 1
private const val STEP_PERIOD = 2
private const val STEP_TARGET = 3
private const val STEP_DONE = 4
private const val TOTAL_STEPS = 4

const val TEST_TAG_WELCOME_CONTINUE = "onboarding_welcome_continue"

@Composable
fun WelcomeScreen(
    isSaving: Boolean,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                Spacer(modifier = Modifier.height(SECTION_GAP))
                StepHeader(
                    stepNumber = STEP_WELCOME,
                    title = stringResource(R.string.onboarding_welcome_title),
                )
                Spacer(modifier = Modifier.height(SECTION_GAP))
                Text(
                    text = stringResource(R.string.onboarding_welcome_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Button(
                onClick = onContinue,
                enabled = !isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = BUTTON_MIN_HEIGHT)
                        .testTag(TEST_TAG_WELCOME_CONTINUE),
            ) {
                Text(text = stringResource(R.string.onboarding_continue))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeriodLengthScreen(
    state: OnboardingUiState,
    onSelectPreset: (Int) -> Unit,
    onSelectOther: () -> Unit,
    onCustomInputChange: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !state.isSaving, onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingTopBar(enabled = !state.isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                StepHeader(
                    stepNumber = STEP_PERIOD,
                    title = stringResource(R.string.onboarding_period_title),
                )
                Spacer(modifier = Modifier.height(TITLE_GAP))
                Text(
                    text = stringResource(R.string.onboarding_period_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(SECTION_GAP))
                PeriodLengthSelector(
                    selectedPresetMinutes = state.selectedPresetMinutes,
                    isOtherSelected = state.isOtherSelected,
                    customInput = state.customPeriodInput,
                    validationError = state.periodError,
                    onSelectPreset = onSelectPreset,
                    onSelectOther = onSelectOther,
                    onCustomInputChange = onCustomInputChange,
                )
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            Button(
                onClick = onNext,
                enabled = !state.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = BUTTON_MIN_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_next))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetPercentScreen(
    state: OnboardingUiState,
    onTargetChange: (Int) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !state.isSaving, onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingTopBar(enabled = !state.isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                StepHeader(
                    stepNumber = STEP_TARGET,
                    title = stringResource(R.string.onboarding_target_title),
                )
                Spacer(modifier = Modifier.height(SECTION_GAP))
                TargetPercentSelector(
                    targetPercent = state.targetPercent,
                    validationError = state.targetError,
                    onValueChange = onTargetChange,
                    onValueCommit = onTargetChange,
                )
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            Button(
                onClick = onNext,
                enabled = !state.isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = BUTTON_MIN_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_next))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasicsDoneScreen(
    isSaving: Boolean,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = !isSaving, onBack = onBack)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            OnboardingTopBar(enabled = !isSaving, onBack = onBack)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .padding(horizontal = SCREEN_HORIZONTAL_PADDING, vertical = SCREEN_VERTICAL_PADDING),
        ) {
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                StepHeader(
                    stepNumber = STEP_DONE,
                    title = stringResource(R.string.onboarding_done_title),
                )
                Spacer(modifier = Modifier.height(SECTION_GAP))
                Text(
                    text = stringResource(R.string.onboarding_done_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(SECTION_GAP))
            Button(
                onClick = onContinue,
                enabled = !isSaving,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = BUTTON_MIN_HEIGHT),
            ) {
                Text(text = stringResource(R.string.onboarding_done_button))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnboardingTopBar(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(
                onClick = onBack,
                enabled = enabled,
                modifier = Modifier.size(BACK_BUTTON_SIZE),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.onboarding_back_cd),
                )
            }
        },
    )
}

@Composable
private fun StepHeader(
    stepNumber: Int,
    title: String,
) {
    Text(
        text = stringResource(R.string.onboarding_step_label, stepNumber, TOTAL_STEPS),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    Spacer(modifier = Modifier.height(TITLE_GAP))
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WelcomeScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            WelcomeScreen(isSaving = false, onContinue = {})
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PeriodLengthScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            PeriodLengthScreen(
                state = OnboardingUiState(isLoaded = true),
                onSelectPreset = {},
                onSelectOther = {},
                onCustomInputChange = {},
                onNext = {},
                onBack = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TargetPercentScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            TargetPercentScreen(
                state = OnboardingUiState(isLoaded = true),
                onTargetChange = {},
                onNext = {},
                onBack = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BasicsDoneScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            BasicsDoneScreen(isSaving = false, onContinue = {}, onBack = {})
        }
    }
}
