package com.sambal.attendancetracker.domain.usecase

import com.sambal.attendancetracker.domain.calendar.answerWindow
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

class ObservePendingCheckIns(
    private val checkInRepository: CheckInRepository,
) {
    /**
     * Unanswered NOTIFIED/MISSED check-ins inside [answerWindow] (Monday of last week through
     * today IST) whose class end time has passed.
     */
    operator fun invoke(now: Instant): Flow<List<CheckIn>> {
        val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
        val window = answerWindow(today)
        val minDueAt = window.start.atStartOfDay(AppTime.ZONE_ID).toInstant()
        return checkInRepository.observeAwaitingAnswer(minDueAt).map { checkIns ->
            checkIns.filter { checkIn ->
                checkIn.localDate in window && !checkIn.dueAt.isAfter(now)
            }
        }
    }
}
