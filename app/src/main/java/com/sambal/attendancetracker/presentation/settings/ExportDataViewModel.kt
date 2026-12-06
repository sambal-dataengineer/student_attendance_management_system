package com.sambal.attendancetracker.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import com.sambal.attendancetracker.domain.usecase.BuildAttendanceRecordsCsv
import com.sambal.attendancetracker.domain.usecase.BuildSubjectSummaryCsv
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Clock
import javax.inject.Inject

enum class ExportKind {
    RECORDS,
    SUMMARY,
}

data class ExportDataUiState(
    val isExporting: Boolean = false,
)

sealed interface ExportDataEvent {
    data class LaunchDocumentPicker(
        val kind: ExportKind,
        val suggestedFileName: String,
    ) : ExportDataEvent

    data class ShowSuccess(
        val fileName: String,
    ) : ExportDataEvent

    data object ShowError : ExportDataEvent
}

fun writeCsvToOutputStream(
    outputStream: OutputStream,
    content: String,
) {
    outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
        writer.write(content)
    }
}

@HiltViewModel
class ExportDataViewModel(
    private val clock: Clock,
    private val buildAttendanceRecordsCsv: BuildAttendanceRecordsCsv,
    private val buildSubjectSummaryCsv: BuildSubjectSummaryCsv,
    private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(
        clock: Clock,
        buildAttendanceRecordsCsv: BuildAttendanceRecordsCsv,
        buildSubjectSummaryCsv: BuildSubjectSummaryCsv,
    ) : this(
        clock = clock,
        buildAttendanceRecordsCsv = buildAttendanceRecordsCsv,
        buildSubjectSummaryCsv = buildSubjectSummaryCsv,
        ioDispatcher = Dispatchers.IO,
    )

    private val _uiState = MutableStateFlow(ExportDataUiState())
    val uiState: StateFlow<ExportDataUiState> = _uiState.asStateFlow()

    private val eventsChannel = Channel<ExportDataEvent>(Channel.BUFFERED)
    val events: Flow<ExportDataEvent> = eventsChannel.receiveAsFlow()

    private var pendingKind: ExportKind? = null

    fun onRequestExport(kind: ExportKind) {
        if (_uiState.value.isExporting) return
        val today = clock.currentAppDate()
        val fileName =
            when (kind) {
                ExportKind.RECORDS -> "attendance_records_$today.csv"
                ExportKind.SUMMARY -> "subject_summary_$today.csv"
            }
        pendingKind = kind
        viewModelScope.launch {
            eventsChannel.send(
                ExportDataEvent.LaunchDocumentPicker(
                    kind = kind,
                    suggestedFileName = fileName,
                ),
            )
        }
    }

    fun onDocumentPickerCancelled() {
        pendingKind = null
    }

    fun onDocumentSelected(writeContent: suspend (content: String) -> Unit) {
        val kind = pendingKind ?: return
        pendingKind = null
        if (_uiState.value.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val payload =
                    withContext(ioDispatcher) {
                        when (kind) {
                            ExportKind.RECORDS -> buildAttendanceRecordsCsv()
                            ExportKind.SUMMARY -> buildSubjectSummaryCsv()
                        }.also { built ->
                            writeContent(built.content)
                        }
                    }
                eventsChannel.send(ExportDataEvent.ShowSuccess(payload.suggestedFileName))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                eventsChannel.send(ExportDataEvent.ShowError)
            } finally {
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }
}
