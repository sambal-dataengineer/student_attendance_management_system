package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.schedule.TimeFormatter
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import com.sambal.attendancetracker.domain.usecase.emoji
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt

private const val WEIGHT_TWO = 2
private const val SECONDS_PER_MINUTE = 60L

data class NotificationCopyTemplates(
    val regularPrompt: String = "\uD83D\uDCDA %1\$s just ended (%2\$s). Did you attend?",
    val weightTwoPrompt: String = "\uD83E\uDDEA %1\$s just ended (%2\$s, counts as 2 periods). Did you attend?",
    val latePrompt: String = "\u23F0 Late check-in: %1\$s ended at %2\$s. Did you attend?",
    val recordedAttended: String = "\u2705 Recorded: %1\$s attended.",
    val recordedPartial: String = "\u25D0 Recorded: %1\$s attended 1 of 2.",
    val recordedAbsent: String = "\u274C Recorded: %1\$s absent.",
    val recordedBunked: String = "\uD83C\uDFD6 Recorded: %1\$s bunked.",
    val cancelled: String = "\uD83D\uDEAB Cancelled: it won't count.",
    val holiday: String = "\uD83C\uDF89 Holiday: it won't count.",
    val statsNow: String = "Now %1\$d%% (%2\$d/%3\$d periods).",
    val statsNoData: String = "No data yet.",
    val canSkip: String = "You can skip %1\$d more.",
    val needAttend: String = "You need to attend %1\$d more to reach %2\$d%%.",
    val alreadyAnswered: String = "That check-in was already answered as %1\$s. Use Undo to change it.",
    val holidayRejected: String = "That day is marked as a holiday, so there's nothing to record.",
)

/**
 * Pure Kotlin formatter for check-in notification prompts, confirmations, and rejection copy.
 */
object NotificationTextBuilder {
    fun isCheckInLate(
        dueAt: Instant,
        now: Instant,
    ): Boolean = now.isAfter(dueAt.plusSeconds(EnsureCheckIns.LATE_THRESHOLD_MINUTES * SECONDS_PER_MINUTE))

    fun buildPromptText(
        subjectName: String,
        timeRange: TimeRange,
        weight: Int,
        isLate: Boolean,
        templates: NotificationCopyTemplates = NotificationCopyTemplates(),
    ): String =
        when {
            isLate ->
                String.format(
                    Locale.US,
                    templates.latePrompt,
                    subjectName,
                    TimeFormatter.formatTime12Hour(timeRange.end),
                )
            weight == WEIGHT_TWO ->
                String.format(
                    Locale.US,
                    templates.weightTwoPrompt,
                    subjectName,
                    TimeFormatter.formatRange12Hour(timeRange),
                )
            else ->
                String.format(
                    Locale.US,
                    templates.regularPrompt,
                    subjectName,
                    TimeFormatter.formatRange12Hour(timeRange),
                )
        }

    fun buildConfirmationText(
        subjectName: String,
        answer: Answer,
        count: AttendanceCount,
        targetPercent: Int,
        templates: NotificationCopyTemplates = NotificationCopyTemplates(),
    ): String =
        when (answer) {
            Answer.CANCELLED -> templates.cancelled
            Answer.HOLIDAY -> templates.holiday
            Answer.ATTENDED ->
                formatCountedConfirmation(templates.recordedAttended, subjectName, count, targetPercent, templates)
            Answer.PARTIAL ->
                formatCountedConfirmation(templates.recordedPartial, subjectName, count, targetPercent, templates)
            Answer.ABSENT ->
                formatCountedConfirmation(templates.recordedAbsent, subjectName, count, targetPercent, templates)
            Answer.BUNKED ->
                formatCountedConfirmation(templates.recordedBunked, subjectName, count, targetPercent, templates)
        }

    private fun formatCountedConfirmation(
        headerTemplate: String,
        subjectName: String,
        count: AttendanceCount,
        targetPercent: Int,
        templates: NotificationCopyTemplates,
    ): String {
        val header = String.format(Locale.US, headerTemplate, subjectName)
        val statsPart = formatStatsPart(count, targetPercent, templates)
        return "$header $statsPart".trim()
    }

    private fun formatStatsPart(
        count: AttendanceCount,
        targetPercent: Int,
        templates: NotificationCopyTemplates,
    ): String {
        val percent = AttendanceMath.percent(count)
        val status = AttendanceMath.targetStatus(count, targetPercent)
        return if (percent == null || status is TargetStatus.NoData) {
            templates.statsNoData
        } else {
            val nowPart =
                String.format(
                    Locale.US,
                    templates.statsNow,
                    percent.roundToInt(),
                    count.attended,
                    count.total,
                )
            val targetPart =
                when (status) {
                    is TargetStatus.OnTrack ->
                        String.format(Locale.US, templates.canSkip, status.skipAllowance)
                    is TargetStatus.Behind ->
                        String.format(
                            Locale.US,
                            templates.needAttend,
                            status.classesNeeded,
                            targetPercent,
                        )
                    TargetStatus.NoData -> ""
                }
            "$nowPart $targetPart".trim()
        }
    }

    fun buildAlreadyAnsweredText(
        existingAnswer: Answer,
        templates: NotificationCopyTemplates = NotificationCopyTemplates(),
    ): String = String.format(Locale.US, templates.alreadyAnswered, existingAnswer.emoji())

    fun buildHolidayRejectedText(templates: NotificationCopyTemplates = NotificationCopyTemplates()): String =
        templates.holidayRejected
}
