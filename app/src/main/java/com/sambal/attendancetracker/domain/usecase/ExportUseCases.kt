package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.export.CsvCell
import com.sambal.attendancetracker.domain.export.CsvWriter
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.format.TextStyle
import java.util.Locale

data class CsvExportPayload(
    val suggestedFileName: String,
    val content: String,
)

/**
 * Builds the "Attendance records" CSV for the current semester ordered by date and start time.
 */
class BuildAttendanceRecordsCsv(
    private val clock: Clock,
    private val semesterRepository: SemesterRepository,
    private val subjectRepository: SubjectRepository,
    private val checkInRepository: CheckInRepository,
) {
    suspend operator fun invoke(): CsvExportPayload {
        val today = clock.currentAppDate()
        val semester = semesterRepository.observeCurrentSemester().first()
        val subjectNames =
            if (semester == null) {
                emptyMap()
            } else {
                subjectRepository
                    .observeAllSubjects(semester.id)
                    .first()
                    .associate { it.subject.id to it.subject.name }
            }
        val checkIns =
            if (semester == null) {
                emptyList()
            } else {
                checkInRepository.observeForSemester(semester.id).first()
            }

        val headers =
            listOf(
                "date",
                "weekday",
                "subject",
                "start",
                "end",
                "periods",
                "answer",
                "attended_periods",
                "was_late",
            )
        val rows =
            checkIns.map { checkIn ->
                val weekday =
                    checkIn.localDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
                val subjectName = subjectNames[checkIn.subjectId].orEmpty()
                listOf(
                    CsvCell.Text(checkIn.localDate.toString()),
                    CsvCell.Text(weekday),
                    CsvCell.Text(subjectName),
                    CsvCell.Text(TimeFormatter.formatTime12Hour(checkIn.timeRange.start)),
                    CsvCell.Text(TimeFormatter.formatTime12Hour(checkIn.timeRange.end)),
                    CsvCell.Numeric(checkIn.weight.toString()),
                    CsvCell.Text(checkIn.answer.toCsvLabel()),
                    CsvCell.Numeric(checkIn.attendedPeriods.toString()),
                    CsvCell.Text(if (checkIn.isLate) "true" else "false"),
                )
            }

        return CsvExportPayload(
            suggestedFileName = "attendance_records_$today.csv",
            content = CsvWriter.write(headers = headers, rows = rows),
        )
    }
}

/**
 * Builds the "Subject summary" CSV using [ObserveStats] for active subjects of the current
 * semester plus a final Overall row.
 */
class BuildSubjectSummaryCsv(
    private val clock: Clock,
    private val observeStats: ObserveStats,
) {
    suspend operator fun invoke(): CsvExportPayload {
        val today = clock.currentAppDate()
        val summary = observeStats().first()
        val headers =
            listOf(
                "subject",
                "attended_periods",
                "total_periods",
                "percent",
                "status",
                "skip_allowance",
                "classes_needed",
                "bunks",
            )
        val subjectRows =
            summary.subjects.map { subject ->
                summaryRow(
                    label = subject.subjectName,
                    count = subject.count,
                    percent = subject.percent,
                    status = subject.targetStatus,
                    bunks = subject.bunkCount,
                )
            }
        val overallBunks = summary.subjects.sumOf { it.bunkCount }
        val overallRow =
            summaryRow(
                label = OVERALL_ROW_LABEL,
                count = summary.overallCount,
                percent = summary.overallPercent,
                status = summary.overallStatus,
                bunks = overallBunks,
            )

        return CsvExportPayload(
            suggestedFileName = "subject_summary_$today.csv",
            content = CsvWriter.write(headers = headers, rows = subjectRows + listOf(overallRow)),
        )
    }

    private fun summaryRow(
        label: String,
        count: AttendanceCount,
        percent: Double?,
        status: TargetStatus,
        bunks: Int,
    ): List<CsvCell> {
        val percentText = percent?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
        val statusText =
            when (status) {
                is TargetStatus.OnTrack -> "on track"
                is TargetStatus.Behind -> "behind"
                TargetStatus.NoData -> "no data"
            }
        val skipText = if (status is TargetStatus.OnTrack) status.skipAllowance.toString() else ""
        val needText = if (status is TargetStatus.Behind) status.classesNeeded.toString() else ""
        return listOf(
            CsvCell.Text(label),
            CsvCell.Numeric(count.attended.toString()),
            CsvCell.Numeric(count.total.toString()),
            CsvCell.Numeric(percentText),
            CsvCell.Text(statusText),
            CsvCell.Numeric(skipText),
            CsvCell.Numeric(needText),
            CsvCell.Numeric(bunks.toString()),
        )
    }

    private companion object {
        const val OVERALL_ROW_LABEL = "Overall"
    }
}

private fun Answer?.toCsvLabel(): String =
    when (this) {
        Answer.ATTENDED -> "attended"
        Answer.PARTIAL -> "attended 1 of 2"
        Answer.ABSENT -> "absent"
        Answer.BUNKED -> "bunked"
        Answer.CANCELLED -> "cancelled"
        Answer.HOLIDAY -> "holiday"
        null -> "unanswered"
    }
