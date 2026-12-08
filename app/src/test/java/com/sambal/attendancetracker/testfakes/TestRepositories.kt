package com.sambal.attendancetracker.testfakes

import com.sambal.attendancetracker.domain.attendance.Contribution
import com.sambal.attendancetracker.domain.calendar.HolidayEditability
import com.sambal.attendancetracker.domain.calendar.canEditHoliday
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.AppSettings
import com.sambal.attendancetracker.domain.model.AttendanceCount
import com.sambal.attendancetracker.domain.model.AttendanceEvent
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.ClassSlot
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.model.EventType
import com.sambal.attendancetracker.domain.model.Holiday
import com.sambal.attendancetracker.domain.model.NotificationLogEntry
import com.sambal.attendancetracker.domain.model.OpeningBalance
import com.sambal.attendancetracker.domain.model.Semester
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.model.Subject
import com.sambal.attendancetracker.domain.model.SubjectWithBalance
import com.sambal.attendancetracker.domain.repository.AttendanceEventRepository
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.HolidayRepository
import com.sambal.attendancetracker.domain.repository.MarkHolidayPersistenceResult
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import com.sambal.attendancetracker.domain.repository.RemoveHolidayPersistenceResult
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

internal class MutableClock(
    var currentInstant: Instant,
    private val zoneId: ZoneId = ZoneOffset.UTC,
) : Clock() {
    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = MutableClock(currentInstant, zone)

    override fun instant(): Instant = currentInstant
}

internal class FakeSettingsRepository(
    initial: AppSettings = AppSettings(setupState = SetupState.ACTIVE),
) : SettingsRepository {
    val flow = MutableStateFlow(initial)

    override fun observeSettings(): Flow<AppSettings> = flow

    override suspend fun getSettings(): AppSettings = flow.value

    override suspend fun updatePreferences(
        periodMinutes: Int,
        targetPercent: Int,
    ): AppSettings {
        val updated = flow.value.copy(periodMinutes = periodMinutes, targetPercent = targetPercent)
        flow.value = updated
        return updated
    }

    override suspend fun updateSetupProgress(
        setupState: SetupState,
        setupNextWeekday: Int,
    ): AppSettings {
        val updated = flow.value.copy(setupState = setupState, setupNextWeekday = setupNextWeekday)
        flow.value = updated
        return updated
    }

    override suspend fun clearAllData() {
        flow.value = AppSettings()
    }
}

internal class FakeSemesterRepository(
    initial: Semester? =
        Semester(
            id = "sem-1",
            name = "Semester 1",
            startedOn = LocalDate.of(2026, 8, 1),
            endedOn = null,
            isCurrent = true,
            updatedAt = Instant.EPOCH,
        ),
    private val subjectRepository: FakeSubjectRepository? = null,
    private val slotRepository: FakeSlotRepository? = null,
) : SemesterRepository {
    val flow = MutableStateFlow(initial)
    val allFlow = MutableStateFlow(listOfNotNull(initial))

    override fun observeCurrentSemester(): Flow<Semester?> = flow

    override fun observeActiveSemesters(): Flow<List<Semester>> =
        allFlow.map { list ->
            list
                .filter { it.archivedAt == null }
                .sortedWith(compareByDescending<Semester> { it.startedOn }.thenByDescending { it.updatedAt })
        }

    override suspend fun getOrCreateCurrentSemester(): Semester = flow.value!!

    override suspend fun startNewSemester(
        name: String,
        startedOn: LocalDate,
    ): Semester =
        startNewSemester(
            name = name,
            startedOn = startedOn,
            copyTimetable = false,
            createdAt = Instant.now(),
        )

    override suspend fun startNewSemester(
        name: String,
        startedOn: LocalDate,
        copyTimetable: Boolean,
        createdAt: Instant,
    ): Semester {
        val previous = flow.value
        val updatedOld =
            previous?.let {
                it.copy(
                    endedOn = it.endedOn ?: startedOn,
                    isCurrent = false,
                    updatedAt = createdAt,
                    version = it.version + 1,
                )
            }
        val created =
            Semester(
                id = UUID.randomUUID().toString(),
                name = name,
                startedOn = startedOn,
                endedOn = null,
                isCurrent = true,
                updatedAt = createdAt,
                version = 1,
            )
        allFlow.value =
            allFlow.value.map { existing ->
                if (existing.id == updatedOld?.id) updatedOld else existing.copy(isCurrent = false)
            } + created
        flow.value = created

        if (copyTimetable && previous != null && subjectRepository != null) {
            copyTimetableIntoSemester(
                previousSemesterId = previous.id,
                newSemesterId = created.id,
                createdAt = createdAt,
                subjectRepository = subjectRepository,
            )
        }
        return created
    }

    private fun copyTimetableIntoSemester(
        previousSemesterId: String,
        newSemesterId: String,
        createdAt: Instant,
        subjectRepository: FakeSubjectRepository,
    ) {
        val oldSubjects =
            subjectRepository.flow.value.filter {
                it.subject.semesterId == previousSemesterId && it.subject.archivedAt == null
            }
        val copiedSubjects = mutableListOf<SubjectWithBalance>()
        val copiedSlots = mutableListOf<ClassSlot>()
        for (item in oldSubjects) {
            val newSubId = UUID.randomUUID().toString()
            copiedSubjects.add(
                SubjectWithBalance(
                    subject =
                        item.subject.copy(
                            id = newSubId,
                            semesterId = newSemesterId,
                            updatedAt = createdAt,
                            version = 1,
                        ),
                    openingBalance = null,
                ),
            )
            slotRepository
                ?.flow
                ?.value
                ?.filter { it.subjectId == item.subject.id && it.archivedAt == null }
                ?.forEach { slot ->
                    copiedSlots.add(
                        slot.copy(
                            id = UUID.randomUUID().toString(),
                            subjectId = newSubId,
                            createdAt = createdAt,
                            updatedAt = createdAt,
                            version = 1,
                        ),
                    )
                }
        }
        subjectRepository.flow.value += copiedSubjects
        slotRepository?.let { it.flow.value += copiedSlots }
    }

    override suspend fun archiveSemester(semesterId: String) = Unit
}

internal class FakeSubjectRepository : SubjectRepository {
    val flow = MutableStateFlow<List<SubjectWithBalance>>(emptyList())

    override fun observeActiveSubjects(semesterId: String): Flow<List<SubjectWithBalance>> =
        flow.map { list ->
            list.filter { it.subject.semesterId == semesterId && it.subject.archivedAt == null }
        }

    override fun observeAllSubjects(semesterId: String): Flow<List<SubjectWithBalance>> =
        flow.map { list -> list.filter { it.subject.semesterId == semesterId } }

    override fun observeAllSubjectsAcrossSemesters(): Flow<List<SubjectWithBalance>> = flow

    override fun observeSubject(subjectId: String): Flow<SubjectWithBalance?> =
        flow.map { list -> list.firstOrNull { it.subject.id == subjectId } }

    override suspend fun createSubject(
        semesterId: String,
        rawName: String,
        openingAttended: Int,
        openingTotal: Int,
    ): SubjectWithBalance = error("Not used")

    override suspend fun renameSubject(
        subjectId: String,
        rawName: String,
    ): Subject = error("Not used")

    override suspend fun upsertOpeningBalance(
        subjectId: String,
        attendedPeriods: Int,
        totalPeriods: Int,
    ): OpeningBalance {
        val balance =
            OpeningBalance(
                subjectId = subjectId,
                attendedPeriods = attendedPeriods,
                totalPeriods = totalPeriods,
            )
        flow.value =
            flow.value.map { item ->
                if (item.subject.id == subjectId) item.copy(openingBalance = balance) else item
            }
        return balance
    }

    override suspend fun archiveSubject(subjectId: String) = Unit
}

internal class FakeSlotRepository : SlotRepository {
    val flow = MutableStateFlow<List<ClassSlot>>(emptyList())
    val archivedIds = mutableListOf<String>()

    override fun observeActiveSlots(): Flow<List<ClassSlot>> =
        flow.map { list -> list.filter { it.archivedAt == null } }

    override fun observeSlotsForWeekday(weekday: Int): Flow<List<ClassSlot>> =
        flow.map { list -> list.filter { it.archivedAt == null && it.weekday == weekday } }

    override suspend fun getSlotsForWeekday(weekday: Int): List<ClassSlot> =
        flow.value.filter { it.archivedAt == null && it.weekday == weekday }

    override suspend fun createSlot(
        subjectId: String,
        weekday: Int,
        timeRange: TimeRange,
        weight: Int,
    ): ClassSlot = error("Not used")

    override suspend fun updateSlot(
        slotId: String,
        weekday: Int,
        timeRange: TimeRange,
        weight: Int,
    ): ClassSlot = error("Not used")

    override suspend fun archiveSlot(slotId: String) {
        archivedIds.add(slotId)
        flow.value = flow.value.filterNot { it.id == slotId }
    }
}

internal class FakeHolidayRepository(
    private val checkInRepository: FakeCheckInRepository? = null,
) : HolidayRepository {
    val flow = MutableStateFlow<List<Holiday>>(emptyList())

    override fun observeAll(): Flow<List<Holiday>> = flow

    override suspend fun isHoliday(date: LocalDate): Boolean = flow.value.any { it.holidayDate == date }

    override suspend fun addHoliday(date: LocalDate): Holiday {
        val existing = flow.value.firstOrNull { it.holidayDate == date }
        if (existing != null) return existing
        val created = Holiday(UUID.randomUUID().toString(), date, Instant.EPOCH)
        flow.value = (flow.value + created).sortedBy { it.holidayDate }
        return created
    }

    override suspend fun removeHoliday(date: LocalDate) {
        flow.value = flow.value.filterNot { it.holidayDate == date }
    }

    override suspend fun markHolidayDate(
        date: LocalDate,
        now: Instant,
    ): MarkHolidayPersistenceResult {
        val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
        val hasAnswerOnDate =
            checkInRepository?.checkInsFlow?.value?.any {
                it.localDate == date && it.answer != null && it.answer != Answer.HOLIDAY
            } ?: false
        return when (canEditHoliday(date = date, today = today, hasAnswerOnDate = hasAnswerOnDate)) {
            HolidayEditability.LOCKED_PAST -> MarkHolidayPersistenceResult.LockedPast
            HolidayEditability.LOCKED_ANSWERED -> MarkHolidayPersistenceResult.LockedAnswered
            HolidayEditability.ALLOWED -> {
                val existing = flow.value.firstOrNull { it.holidayDate == date }
                val holiday =
                    existing ?: Holiday(UUID.randomUUID().toString(), date, now).also { created ->
                        flow.value = (flow.value + created).sortedBy { it.holidayDate }
                    }
                val resolvedIds = mutableListOf<String>()
                if (checkInRepository != null) {
                    val targets =
                        checkInRepository.checkInsFlow.value.filter { it.localDate == date && it.answer == null }
                    for (target in targets) {
                        checkInRepository.answerCheckIn(
                            checkInId = target.id,
                            answer = Answer.HOLIDAY,
                            source = EventSource.SYSTEM,
                            answeredAt = now,
                        )
                        resolvedIds.add(target.id)
                    }
                }
                MarkHolidayPersistenceResult.Marked(
                    holiday = holiday,
                    newlyMarked = existing == null,
                    resolvedCheckInIds = resolvedIds,
                )
            }
        }
    }

    override suspend fun removeHolidayDate(
        date: LocalDate,
        now: Instant,
    ): RemoveHolidayPersistenceResult {
        val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
        val hasAnswerOnDate =
            checkInRepository?.checkInsFlow?.value?.any {
                it.localDate == date && it.answer != null && it.answer != Answer.HOLIDAY
            } ?: false
        return when (canEditHoliday(date = date, today = today, hasAnswerOnDate = hasAnswerOnDate)) {
            HolidayEditability.LOCKED_PAST -> RemoveHolidayPersistenceResult.LockedPast
            HolidayEditability.LOCKED_ANSWERED -> RemoveHolidayPersistenceResult.LockedAnswered
            HolidayEditability.ALLOWED -> {
                removeHoliday(date)
                var reopened = 0
                if (checkInRepository != null) {
                    val targets =
                        checkInRepository.checkInsFlow.value.filter {
                            it.localDate == date && it.answer == Answer.HOLIDAY
                        }
                    for (target in targets) {
                        checkInRepository.undoHolidaySilently(target.id, now)
                        reopened++
                    }
                }
                RemoveHolidayPersistenceResult.Removed(reopenedCount = reopened)
            }
        }
    }
}

internal class FakeCheckInRepository(
    private val subjectRepository: FakeSubjectRepository? = null,
) : CheckInRepository,
    AttendanceEventRepository {
    val checkInsFlow = MutableStateFlow<List<CheckIn>>(emptyList())
    val eventsFlow = MutableStateFlow<List<AttendanceEvent>>(emptyList())
    var clockNow: Instant = Instant.parse("2026-12-07T12:00:00Z")

    override fun observeForDate(localDate: LocalDate): Flow<List<CheckIn>> =
        checkInsFlow.map { list ->
            list.filter { it.localDate == localDate }.sortedBy { it.timeRange.start }
        }

    override fun observeAwaitingAnswer(minDueAt: Instant): Flow<List<CheckIn>> =
        checkInsFlow.map { list ->
            list
                .filter {
                    it.answer == null &&
                        (it.status == CheckInStatus.NOTIFIED || it.status == CheckInStatus.MISSED) &&
                        !it.dueAt.isBefore(minDueAt)
                }.sortedByDescending { it.dueAt }
        }

    override fun observeSubjectCounts(semesterId: String): Flow<Map<String, AttendanceCount>> =
        combine(
            checkInsFlow,
            subjectRepository?.flow ?: flowOf(emptyList()),
        ) { list, allSubjects ->
            val subjects =
                allSubjects.filter {
                    it.subject.semesterId == semesterId && it.subject.archivedAt == null
                }
            val bySubject = list.groupBy { it.subjectId }
            val result = mutableMapOf<String, AttendanceCount>()
            for (item in subjects) {
                val opening = item.openingBalance
                var attended = opening?.attendedPeriods ?: 0
                var total = opening?.totalPeriods ?: 0
                for (c in bySubject[item.subject.id].orEmpty()) {
                    if (c.answer in COUNTED_ANSWERS) {
                        attended += c.attendedPeriods
                        total += c.weight
                    }
                }
                result[item.subject.id] = AttendanceCount(attended = attended, total = total)
            }
            for ((subjectId, checkIns) in bySubject) {
                if (subjectId !in result) {
                    var attended = 0
                    var total = 0
                    for (c in checkIns) {
                        if (c.answer in COUNTED_ANSWERS) {
                            attended += c.attendedPeriods
                            total += c.weight
                        }
                    }
                    result[subjectId] = AttendanceCount(attended = attended, total = total)
                }
            }
            result
        }

    override fun observeSubjectCount(subjectId: String): Flow<AttendanceCount?> =
        observeSubjectCounts("sem-1").map { it[subjectId] }

    override fun observeTrackedSubjectCounts(semesterId: String): Flow<Map<String, AttendanceCount>> =
        combine(
            checkInsFlow,
            subjectRepository?.flow ?: flowOf(emptyList()),
        ) { list, allSubjects ->
            val subjects =
                allSubjects.filter {
                    it.subject.semesterId == semesterId && it.subject.archivedAt == null
                }
            val bySubject = list.groupBy { it.subjectId }
            subjects.associate { item ->
                var attended = 0
                var total = 0
                for (c in bySubject[item.subject.id].orEmpty()) {
                    if (c.answer in COUNTED_ANSWERS) {
                        attended += c.attendedPeriods
                        total += c.weight
                    }
                }
                item.subject.id to AttendanceCount(attended = attended, total = total)
            }
        }

    override fun observeAnswered(): Flow<List<CheckIn>> =
        checkInsFlow.map { list ->
            list
                .filter { it.answer != null }
                .sortedWith(
                    compareByDescending<CheckIn> { it.answeredAt ?: Instant.EPOCH }
                        .thenByDescending { it.updatedAt },
                )
        }

    override suspend fun getMostRecentlyAnswered(minAnsweredAt: Instant): CheckIn? =
        checkInsFlow.value
            .filter {
                val answeredAt = it.answeredAt
                it.answer != null && answeredAt != null && !answeredAt.isBefore(minAnsweredAt)
            }.maxWithOrNull(
                compareBy<CheckIn> { it.answeredAt ?: Instant.EPOCH }
                    .thenBy { it.updatedAt },
            )

    override suspend fun getById(checkInId: String): CheckIn? = checkInsFlow.value.firstOrNull { it.id == checkInId }

    override suspend fun insertIdempotently(checkIn: CheckIn): Boolean {
        val duplicate =
            checkInsFlow.value.any { existing ->
                existing.slotId != null &&
                    existing.slotId == checkIn.slotId &&
                    existing.localDate == checkIn.localDate
            }
        return if (duplicate) {
            false
        } else {
            checkInsFlow.value = checkInsFlow.value + checkIn
            true
        }
    }

    override suspend fun answerCheckIn(
        checkInId: String,
        answer: Answer,
        source: EventSource,
        answeredAt: Instant,
    ): CheckIn {
        val existing = checkInsFlow.value.first { it.id == checkInId }
        val contribution = Contribution.of(answer = answer, weight = existing.weight)
        val updated =
            existing.copy(
                answer = answer,
                attendedPeriods = contribution.attended,
                answeredAt = answeredAt,
                updatedAt = answeredAt,
                version = existing.version + 1,
            )
        checkInsFlow.value = checkInsFlow.value.map { if (it.id == checkInId) updated else it }
        val eventType =
            when {
                answer == Answer.HOLIDAY -> EventType.HOLIDAY_APPLIED
                existing.answer == null -> EventType.ANSWERED
                else -> EventType.CHANGED
            }
        eventsFlow.value =
            listOf(
                AttendanceEvent(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkInId,
                    eventType = eventType,
                    oldAnswer = existing.answer,
                    newAnswer = answer,
                    oldAttended = if (existing.answer != null) existing.attendedPeriods else null,
                    newAttended = contribution.attended,
                    source = source,
                    createdAt = answeredAt,
                ),
            ) + eventsFlow.value
        return updated
    }

    override suspend fun undoCheckIn(
        checkInId: String,
        source: EventSource,
    ): CheckIn {
        val existing = checkInsFlow.value.first { it.id == checkInId }
        val oldAnswer = existing.answer!!
        val updated =
            existing.copy(
                answer = null,
                attendedPeriods = 0,
                answeredAt = null,
                updatedAt = clockNow,
                version = existing.version + 1,
            )
        checkInsFlow.value = checkInsFlow.value.map { if (it.id == checkInId) updated else it }
        eventsFlow.value =
            listOf(
                AttendanceEvent(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkInId,
                    eventType = EventType.UNDONE,
                    oldAnswer = oldAnswer,
                    newAnswer = null,
                    oldAttended = existing.attendedPeriods,
                    newAttended = null,
                    source = source,
                    createdAt = clockNow,
                ),
            ) + eventsFlow.value
        return updated
    }

    fun undoHolidaySilently(
        checkInId: String,
        now: Instant,
    ): CheckIn {
        val existing = checkInsFlow.value.first { it.id == checkInId }
        val updated =
            existing.copy(
                answer = null,
                attendedPeriods = 0,
                answeredAt = null,
                notificationSuppressed = true,
                updatedAt = now,
                version = existing.version + 1,
            )
        checkInsFlow.value = checkInsFlow.value.map { if (it.id == checkInId) updated else it }
        eventsFlow.value =
            listOf(
                AttendanceEvent(
                    id = UUID.randomUUID().toString(),
                    checkInId = checkInId,
                    eventType = EventType.UNDONE,
                    oldAnswer = Answer.HOLIDAY,
                    newAnswer = null,
                    oldAttended = existing.attendedPeriods,
                    newAttended = null,
                    source = EventSource.SYSTEM,
                    createdAt = now,
                ),
            ) + eventsFlow.value
        return updated
    }

    override fun observeForSemester(semesterId: String): Flow<List<CheckIn>> =
        checkInsFlow.map { list ->
            val subjectIds =
                subjectRepository
                    ?.flow
                    ?.value
                    ?.filter { it.subject.semesterId == semesterId }
                    ?.map { it.subject.id }
                    ?.toSet()
                    .orEmpty()
            list
                .filter { it.subjectId in subjectIds }
                .sortedWith(compareBy<CheckIn> { it.localDate }.thenBy { it.timeRange.start })
        }

    override fun observeForSemesterInDateRange(
        semesterId: String,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<List<CheckIn>> =
        observeForSemester(semesterId).map { list ->
            list.filter { !it.localDate.isBefore(startDate) && !it.localDate.isAfter(endDate) }
        }

    override suspend fun updateStatus(
        checkInId: String,
        status: CheckInStatus,
        isLate: Boolean,
    ): CheckIn {
        val existing = checkInsFlow.value.first { it.id == checkInId }
        val updated = existing.copy(status = status, isLate = isLate, version = existing.version + 1)
        checkInsFlow.value = checkInsFlow.value.map { if (it.id == checkInId) updated else it }
        return updated
    }

    override suspend fun suppressNotificationsForEndedOnDate(
        date: LocalDate,
        now: Instant,
    ) {
        checkInsFlow.value =
            checkInsFlow.value.map { checkIn ->
                if (checkIn.localDate == date && checkIn.answer == null && !checkIn.dueAt.isAfter(now)) {
                    checkIn.copy(notificationSuppressed = true, updatedAt = now, version = checkIn.version + 1)
                } else {
                    checkIn
                }
            }
    }

    override suspend fun insert(event: AttendanceEvent) {
        eventsFlow.value = listOf(event) + eventsFlow.value
    }

    override fun observeForCheckIn(checkInId: String): Flow<List<AttendanceEvent>> =
        eventsFlow.map { list -> list.filter { it.checkInId == checkInId } }

    override suspend fun getForCheckIn(checkInId: String): List<AttendanceEvent> =
        eventsFlow.value.filter { it.checkInId == checkInId }

    override fun observeAll(): Flow<List<AttendanceEvent>> = eventsFlow

    private companion object {
        val COUNTED_ANSWERS = setOf(Answer.ATTENDED, Answer.PARTIAL, Answer.ABSENT, Answer.BUNKED)
    }
}

internal fun testSubject(
    id: String,
    name: String,
    openingAttended: Int = 0,
    openingTotal: Int = 0,
    archivedAt: Instant? = null,
): SubjectWithBalance =
    SubjectWithBalance(
        subject =
            Subject(
                id = id,
                semesterId = "sem-1",
                name = name,
                nameKey = name.lowercase(),
                archivedAt = archivedAt,
                updatedAt = Instant.EPOCH,
            ),
        openingBalance = OpeningBalance(id, openingAttended, openingTotal),
    )

internal fun testSlot(
    id: String,
    subjectId: String,
    weekday: Int,
    start: java.time.LocalTime,
    end: java.time.LocalTime,
    weight: Int = 1,
    createdAt: Instant = Instant.EPOCH,
): ClassSlot =
    ClassSlot(
        id = id,
        subjectId = subjectId,
        weekday = weekday,
        timeRange = TimeRange(start, end),
        weight = weight,
        updatedAt = createdAt,
        createdAt = createdAt,
    )

internal class FakeNotificationLogRepository : NotificationLogRepository {
    val flow = MutableStateFlow<List<NotificationLogEntry>>(emptyList())

    override suspend fun insert(entry: NotificationLogEntry) {
        flow.value = flow.value + entry
    }

    override suspend fun getForCheckIn(checkInId: String): List<NotificationLogEntry> =
        flow.value.filter { it.checkInId == checkInId }

    override fun observeRecent(limit: Int): Flow<List<NotificationLogEntry>> =
        flow.map { entries ->
            entries.sortedByDescending { it.deliveredAt }.take(limit)
        }
}
