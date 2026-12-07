package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.attendance.OpeningFromPortalResult
import com.sambal.attendancetracker.domain.attendance.openingFromPortal
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

data class PortalSubjectItem(
    val subjectId: String,
    val subjectName: String,
    val combinedCount: AttendanceCount,
    val trackedCount: AttendanceCount,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ObservePortalSubjects(
    private val semesterRepository: SemesterRepository,
    private val subjectRepository: SubjectRepository,
    private val checkInRepository: CheckInRepository,
) {
    operator fun invoke(): Flow<List<PortalSubjectItem>> =
        semesterRepository.observeCurrentSemester().flatMapLatest { semester ->
            if (semester == null) {
                flowOf(emptyList())
            } else {
                combine(
                    subjectRepository.observeActiveSubjects(semester.id),
                    checkInRepository.observeSubjectCounts(semester.id),
                    checkInRepository.observeTrackedSubjectCounts(semester.id),
                ) { subjects, combinedBySubject, trackedBySubject ->
                    subjects.map { item ->
                        val subject = item.subject
                        PortalSubjectItem(
                            subjectId = subject.id,
                            subjectName = subject.name,
                            combinedCount = combinedBySubject[subject.id] ?: AttendanceCount.ZERO,
                            trackedCount = trackedBySubject[subject.id] ?: AttendanceCount.ZERO,
                        )
                    }
                }
            }
        }
}

class UpdateSubjectFromPortal(
    private val subjectRepository: SubjectRepository,
) {
    suspend operator fun invoke(
        subjectId: String,
        portalAttended: Int,
        portalTotal: Int,
        trackedCount: AttendanceCount,
    ): OpeningFromPortalResult {
        val result =
            openingFromPortal(
                portalAttended = portalAttended,
                portalTotal = portalTotal,
                tracked = trackedCount,
            )
        if (result is OpeningFromPortalResult.Valid) {
            subjectRepository.upsertOpeningBalance(
                subjectId = subjectId,
                attendedPeriods = result.opening.attended,
                totalPeriods = result.opening.total,
            )
        }
        return result
    }
}
