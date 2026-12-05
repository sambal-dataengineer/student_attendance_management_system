package com.sambal.attendancetracker.domain.model

sealed interface TargetStatus {
    data object NoData : TargetStatus

    data class OnTrack(
        val skipAllowance: Int,
    ) : TargetStatus

    data class Behind(
        val classesNeeded: Int,
    ) : TargetStatus
}
