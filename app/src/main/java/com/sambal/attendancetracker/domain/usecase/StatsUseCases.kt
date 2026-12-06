package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.attendance.AttendanceMath
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2
private const val MAX_WHAT_IF_CLASSES = 20

data class SubjectAttendanceStats(
    val subjectId: String,
    val subjectName: String,
    val count: AttendanceCount,
    val percent: Double?,
    val targetStatus: TargetStatus,
    val bunkCount: Int,
    val slotWeights: Set<Int>,
    val allSlotsWeightTwo: Boolean,
    val twoPeriodSkipAllowance: Int?,
    val twoPeriodClassesNeeded: Int?,
    val defaultWhatIfWeight: Int,
    val showWhatIfWeightToggle: Boolean,
)

data class AttendanceStatsSummary(
    val targetPercent: Int,
    val overallCount: AttendanceCount,
    val overallPercent: Double?,
    val overallStatus: TargetStatus,
    val subjects: List<SubjectAttendanceStats>,
    val hasAnyData: Boolean,
)

enum class WhatIfAction {
    SKIP,
    ATTEND,
}

data class WhatIfResult(
    val count: AttendanceCount,
    val percent: Double?,
    val targetStatus: TargetStatus,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveStats(
    private val settingsRepository: SettingsRepository,
    private val semesterRepository: SemesterRepository,
    private val subjectRepository: SubjectRepository,
    private val slotRepository: SlotRepository,
    private val checkInRepository: CheckInRepository,
) {
    operator fun invoke(): Flow<AttendanceStatsSummary> =
        combine(
            settingsRepository.observeSettings(),
            semesterRepository.observeCurrentSemester(),
        ) { settings, semester ->
            settings to semester
        }.flatMapLatest { (settings, semester) ->
            if (semester == null) {
                flowOf(
                    AttendanceStatsSummary(
                        targetPercent = settings.targetPercent,
                        overallCount = AttendanceCount.ZERO,
                        overallPercent = null,
                        overallStatus = TargetStatus.NoData,
                        subjects = emptyList(),
                        hasAnyData = false,
                    ),
                )
            } else {
                combine(
                    subjectRepository.observeActiveSubjects(semester.id),
                    checkInRepository.observeSubjectCounts(semester.id),
                    checkInRepository.observeAnswered(),
                    slotRepository.observeActiveSlots(),
                ) { subjects, countsBySubject, answeredCheckIns, activeSlots ->
                    buildSummary(
                        targetPercent = settings.targetPercent,
                        subjects = subjects,
                        countsBySubject = countsBySubject,
                        answeredCheckIns = answeredCheckIns,
                        activeSlots = activeSlots,
                    )
                }
            }
        }

    private fun buildSummary(
        targetPercent: Int,
        subjects: List<SubjectWithBalance>,
        countsBySubject: Map<String, AttendanceCount>,
        answeredCheckIns: List<CheckIn>,
        activeSlots: List<ClassSlot>,
    ): AttendanceStatsSummary {
        val answersBySubject = answeredCheckIns.groupBy { it.subjectId }
        val slotsBySubject = activeSlots.groupBy { it.subjectId }

        val subjectStats =
            subjects.map { item ->
                val subject = item.subject
                val count = countsBySubject[subject.id] ?: AttendanceCount.ZERO
                val percent = AttendanceMath.percent(count)
                val targetStatus = AttendanceMath.targetStatus(count = count, targetPercent = targetPercent)
                val bunkCount =
                    AttendanceMath.bunkCount(
                        answersBySubject[subject.id].orEmpty().mapNotNull { it.answer },
                    )
                val slotWeights = slotsBySubject[subject.id].orEmpty().map { it.weight }.toSet()
                val allSlotsWeightTwo = slotWeights == setOf(WEIGHT_TWO)
                val twoPeriodSkip =
                    if (allSlotsWeightTwo && targetStatus is TargetStatus.OnTrack) {
                        targetStatus.skipAllowance / WEIGHT_TWO
                    } else {
                        null
                    }
                val twoPeriodNeeded =
                    if (allSlotsWeightTwo && targetStatus is TargetStatus.Behind) {
                        (targetStatus.classesNeeded + 1) / WEIGHT_TWO
                    } else {
                        null
                    }
                val defaultWeight = if (slotWeights.size == 1) slotWeights.first() else WEIGHT_ONE
                val showWeightToggle = slotWeights.size != 1

                SubjectAttendanceStats(
                    subjectId = subject.id,
                    subjectName = subject.name,
                    count = count,
                    percent = percent,
                    targetStatus = targetStatus,
                    bunkCount = bunkCount,
                    slotWeights = slotWeights,
                    allSlotsWeightTwo = allSlotsWeightTwo,
                    twoPeriodSkipAllowance = twoPeriodSkip,
                    twoPeriodClassesNeeded = twoPeriodNeeded,
                    defaultWhatIfWeight = defaultWeight,
                    showWhatIfWeightToggle = showWeightToggle,
                )
            }

        val overallCount = AttendanceMath.overall(subjectStats.map { it.count })
        return AttendanceStatsSummary(
            targetPercent = targetPercent,
            overallCount = overallCount,
            overallPercent = AttendanceMath.percent(overallCount),
            overallStatus = AttendanceMath.targetStatus(count = overallCount, targetPercent = targetPercent),
            subjects = subjectStats,
            hasAnyData = subjectStats.isNotEmpty() && overallCount.total > 0,
        )
    }
}

class CalculateWhatIf {
    operator fun invoke(
        currentCount: AttendanceCount,
        action: WhatIfAction,
        classes: Int,
        weight: Int,
        targetPercent: Int,
    ): WhatIfResult {
        require(classes in 0..MAX_WHAT_IF_CLASSES) {
            "What-if classes must be within 0..$MAX_WHAT_IF_CLASSES, got $classes."
        }
        val projected =
            when (action) {
                WhatIfAction.SKIP ->
                    AttendanceMath.whatIfSkip(
                        count = currentCount,
                        classes = classes,
                        weight = weight,
                    )
                WhatIfAction.ATTEND ->
                    AttendanceMath.whatIfAttend(
                        count = currentCount,
                        classes = classes,
                        weight = weight,
                    )
            }
        return WhatIfResult(
            count = projected,
            percent = AttendanceMath.percent(projected),
            targetStatus = AttendanceMath.targetStatus(count = projected, targetPercent = targetPercent),
        )
    }
}
