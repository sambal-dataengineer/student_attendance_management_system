package com.sambal.attendancetracker.presentation.settings

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.presentation.theme.AttendanceTrackerTheme
import java.io.IOException

private val SCREEN_PADDING = 16.dp
private val CARD_PADDING = 16.dp
private val SECTION_GAP = 16.dp
private val ITEM_GAP = 8.dp
private val MIN_TOUCH_HEIGHT = 48.dp
private const val ZERO_INSET = 0
private const val CSV_MIME_TYPE = "text/csv"

const val TEST_TAG_EXPORT_RECORDS_BUTTON = "export_records_button"
const val TEST_TAG_EXPORT_SUMMARY_BUTTON = "export_summary_button"

@Composable
fun ExportDataRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExportDataViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current

    val createDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument(CSV_MIME_TYPE),
        ) { uri ->
            if (uri == null) {
                viewModel.onDocumentPickerCancelled()
            } else {
                viewModel.onDocumentSelected { content ->
                    val outputStream =
                        context.contentResolver.openOutputStream(uri)
                            ?: throw IOException("Could not open output stream")
                    writeCsvToOutputStream(outputStream, content)
                }
            }
        }

    LaunchedEffect(viewModel, snackbarHostState, resources) {
        viewModel.events.collect { event ->
            when (event) {
                is ExportDataEvent.LaunchDocumentPicker ->
                    createDocumentLauncher.launch(event.suggestedFileName)
                is ExportDataEvent.ShowSuccess -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.export_success, event.fileName),
                    )
                }
                ExportDataEvent.ShowError -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        resources.getString(R.string.export_error),
                    )
                }
            }
        }
    }

    ExportDataScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onExportRecords = { viewModel.onRequestExport(ExportKind.RECORDS) },
        onExportSummary = { viewModel.onRequestExport(ExportKind.SUMMARY) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDataScreen(
    state: ExportDataUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onExportRecords: () -> Unit,
    onExportSummary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(ZERO_INSET, ZERO_INSET, ZERO_INSET, ZERO_INSET),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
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
                    .verticalScroll(rememberScrollState())
                    .padding(SCREEN_PADDING),
            verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
        ) {
            Text(
                text = stringResource(R.string.export_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(CARD_PADDING),
                    verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
                ) {
                    Text(
                        text = stringResource(R.string.export_records_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.export_records_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(ITEM_GAP))
                    Button(
                        onClick = onExportRecords,
                        enabled = !state.isExporting,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = MIN_TOUCH_HEIGHT)
                                .testTag(TEST_TAG_EXPORT_RECORDS_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.export_records_button))
                    }
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(CARD_PADDING),
                    verticalArrangement = Arrangement.spacedBy(ITEM_GAP),
                ) {
                    Text(
                        text = stringResource(R.string.export_summary_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.export_summary_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(ITEM_GAP))
                    OutlinedButton(
                        onClick = onExportSummary,
                        enabled = !state.isExporting,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = MIN_TOUCH_HEIGHT)
                                .testTag(TEST_TAG_EXPORT_SUMMARY_BUTTON),
                    ) {
                        Text(text = stringResource(R.string.export_summary_button))
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ExportDataScreenPreview() {
    AttendanceTrackerTheme {
        Surface {
            ExportDataScreen(
                state = ExportDataUiState(),
                snackbarHostState = remember { SnackbarHostState() },
                onNavigateBack = {},
                onExportRecords = {},
                onExportSummary = {},
            )
        }
    }
}
