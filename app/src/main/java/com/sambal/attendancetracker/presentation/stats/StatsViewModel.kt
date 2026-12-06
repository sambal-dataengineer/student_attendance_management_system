package com.sambal.attendancetracker.presentation.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.TargetStatus
import com.sambal.attendancetracker.domain.usecase.AttendanceStatsSummary
import com.sambal.attendancetracker.domain.usecase.CalculateWhatIf
import com.sambal.attendancetracker.domain.usecase.ObserveStats
import com.sambal.attendancetracker.domain.usecase.SubjectAttendanceStats
import com.sambal.attendancetracker.domain.usecase.WhatIfAction
import com.sambal.attendancetracker.domain.usecase.WhatIfResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

private const val DEFAULT_TARGET_PERCENT = 75
private const val DEFAULT_WHAT_IF_CLASSES = 1
private const val MAX_WHAT_IF_CLASSES = 20
private const val WEIGHT_ONE = 1
private const val WEIGHT_TWO = 2

data class WhatIfSubjectInput(
    val action: WhatIfAction = WhatIfAction.SKIP,
    val classes: Int = DEFAULT_WHAT_IF_CLASSES,
    val weightOverride: Int? = null,
)

data class SubjectWhatIfUiState(
    val action: WhatIfAction,
    val classes: Int,
    val selectedWeight: Int,
    val showWeightToggle: Boolean,
    val result: WhatIfResult,
)

data class SubjectStatsCardUiState(
    val stats: SubjectAttendanceStats,
    val isExpanded: Boolean,
    val whatIf: SubjectWhatIfUiState,
)

data class StatsUiState(
    val isLoaded: Boolean = false,
    val targetPercent: Int = DEFAULT_TARGET_PERCENT,
    val overallCount: AttendanceCount = AttendanceCount.ZERO,
    val overallPercent: Double? = null,
    val overallStatus: TargetStatus = TargetStatus.NoData,
    val hasAnyData: Boolean = false,
    val subjects: List<SubjectStatsCardUiState> = emptyList(),
)

@HiltViewModel
class StatsViewModel
    @Inject
    constructor(
        observeStats: ObserveStats,
        private val calculateWhatIf: CalculateWhatIf,
    ) : ViewModel() {
        private val expandedSubjectIdFlow = MutableStateFlow<String?>(null)
        private val whatIfInputsFlow = MutableStateFlow<Map<String, WhatIfSubjectInput>>(emptyMap())

        val uiState: StateFlow<StatsUiState> =
            combine(
                observeStats(),
                expandedSubjectIdFlow,
                whatIfInputsFlow,
            ) { summary: AttendanceStatsSummary, expandedId, inputsMap ->
                val subjectCards =
                    summary.subjects.map { subjectStats ->
                        val input = inputsMap[subjectStats.subjectId] ?: WhatIfSubjectInput()
                        val selectedWeight =
                            if (subjectStats.showWhatIfWeightToggle) {
                                input.weightOverride ?: subjectStats.defaultWhatIfWeight
                            } else {
                                subjectStats.defaultWhatIfWeight
                            }
                        val whatIfResult =
                            calculateWhatIf(
                                currentCount = subjectStats.count,
                                action = input.action,
                                classes = input.classes,
                                weight = selectedWeight,
                                targetPercent = summary.targetPercent,
                            )
                        SubjectStatsCardUiState(
                            stats = subjectStats,
                            isExpanded = expandedId == subjectStats.subjectId,
                            whatIf =
                                SubjectWhatIfUiState(
                                    action = input.action,
                                    classes = input.classes,
                                    selectedWeight = selectedWeight,
                                    showWeightToggle = subjectStats.showWhatIfWeightToggle,
                                    result = whatIfResult,
                                ),
                        )
                    }
                StatsUiState(
                    isLoaded = true,
                    targetPercent = summary.targetPercent,
                    overallCount = summary.overallCount,
                    overallPercent = summary.overallPercent,
                    overallStatus = summary.overallStatus,
                    hasAnyData = summary.hasAnyData,
                    subjects = subjectCards,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = StatsUiState(),
            )

        fun onToggleSubject(subjectId: String) {
            expandedSubjectIdFlow.update { current ->
                if (current == subjectId) null else subjectId
            }
        }

        fun onSetWhatIfAction(
            subjectId: String,
            action: WhatIfAction,
        ) {
            updateInput(subjectId) { it.copy(action = action) }
        }

        fun onChangeWhatIfClasses(
            subjectId: String,
            delta: Int,
        ) {
            updateInput(subjectId) { current ->
                current.copy(classes = (current.classes + delta).coerceIn(0, MAX_WHAT_IF_CLASSES))
            }
        }

        fun onSetWhatIfWeight(
            subjectId: String,
            weight: Int,
        ) {
            if (weight == WEIGHT_ONE || weight == WEIGHT_TWO) {
                updateInput(subjectId) { it.copy(weightOverride = weight) }
            }
        }

        private fun updateInput(
            subjectId: String,
            transform: (WhatIfSubjectInput) -> WhatIfSubjectInput,
        ) {
            whatIfInputsFlow.update { current ->
                val existing = current[subjectId] ?: WhatIfSubjectInput()
                current + (subjectId to transform(existing))
            }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
