package com.sambal.attendancetracker.background

import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.usecase.EnsureCheckIns
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val CATCHUP_WINDOW_HOURS = 24L
private const val SECONDS_PER_HOUR = 3600L

/**
 * Shared decision logic for [ClassEndReceiver], [BootAndSystemReceiver], [CatchUpWorker],
 * and app-start catch-up. Ensures check-in rows exist, notifies un-notified unanswered check-ins
 * due within the last 24 hours, logs deliveries, and reschedules the next alarm.
 */
@Singleton
class CheckInNotificationCoordinator
    @Inject
    constructor(
        private val clock: Clock,
        private val ensureCheckIns: EnsureCheckIns,
        private val semesterRepository: SemesterRepository,
        private val subjectRepository: SubjectRepository,
        private val checkInRepository: CheckInRepository,
        private val notificationLogRepository: NotificationLogRepository,
        private val notifier: CheckInNotifier,
        private val alarmScheduler: AlarmScheduler,
    ) {
        private val mutex = Mutex()

        suspend fun processDueCheckIns(
            forceLateCopy: Boolean,
            now: Instant = clock.instant(),
        ): Int =
            mutex.withLock {
                ensureCheckIns(now)

                val cutoff = now.minusSeconds(CATCHUP_WINDOW_HOURS * SECONDS_PER_HOUR)
                val awaiting = checkInRepository.observeAwaitingAnswer(minDueAt = cutoff).first()
                val subjectNamesById = loadActiveSubjectNames()

                var notifiedCount = 0
                for (checkIn in awaiting.sortedBy { it.dueAt }) {
                    val subjectName = subjectNamesById[checkIn.subjectId]
                    val alreadyLogged = notificationLogRepository.getForCheckIn(checkIn.id).isNotEmpty()
                    if (shouldPostCheckIn(checkIn, subjectName, alreadyLogged, now)) {
                        val resolvedName = requireNotNull(subjectName)
                        val isLate = forceLateCopy || NotificationTextBuilder.isCheckInLate(checkIn.dueAt, now)
                        if (notifier.postCheckInPrompt(checkIn, resolvedName, isLate)) {
                            notificationLogRepository.insert(
                                NotificationLogEntry(
                                    id = UUID.randomUUID().toString(),
                                    checkInId = checkIn.id,
                                    scheduledFor = checkIn.dueAt,
                                    deliveredAt = now,
                                ),
                            )
                            notifiedCount++
                        }
                    }
                }

                alarmScheduler.rescheduleNextAlarm()
                notifiedCount
            }

        private fun shouldPostCheckIn(
            checkIn: com.sambal.attendancetracker.domain.model.CheckIn,
            subjectName: String?,
            alreadyLogged: Boolean,
            now: Instant,
        ): Boolean {
            val isDue = !checkIn.dueAt.isAfter(now)
            return subjectName != null && !alreadyLogged && isDue && !checkIn.notificationSuppressed
        }

        private suspend fun loadActiveSubjectNames(): Map<String, String> {
            val semester = semesterRepository.observeCurrentSemester().first() ?: return emptyMap()
            return subjectRepository
                .observeActiveSubjects(semester.id)
                .first()
                .associate { it.subject.id to it.subject.name }
        }
    }
