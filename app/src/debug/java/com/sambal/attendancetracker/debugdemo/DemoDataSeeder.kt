package com.sambal.attendancetracker.debugdemo

import com.sambal.attendancetracker.data.local.AttendanceDatabase
import com.sambal.attendancetracker.data.local.NotificationPreferencesStore
import com.sambal.attendancetracker.data.repository.CheckInRepositoryImpl
import com.sambal.attendancetracker.data.repository.HolidayRepositoryImpl
import com.sambal.attendancetracker.data.repository.SemesterRepositoryImpl
import com.sambal.attendancetracker.data.repository.SlotRepositoryImpl
import com.sambal.attendancetracker.data.repository.SubjectRepositoryImpl
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.EventSource
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.OnboardingProgressStore
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.BackgroundWorkCanceller
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.domain.schedule.currentAppDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

private const val ANSWER_DELAY_SECONDS = 60L

@Singleton
class DemoDataSeeder
    @Inject
    constructor(
        private val database: AttendanceDatabase,
        private val settingsRepository: SettingsRepository,
        private val onboardingProgressStore: OnboardingProgressStore,
        private val notificationPreferencesStore: NotificationPreferencesStore,
        private val backgroundWorkCanceller: BackgroundWorkCanceller,
        private val notificationCanceller: CheckInNotificationCanceller,
        private val alarmScheduler: AlarmScheduler,
        private val realClock: Clock,
    ) {
        suspend fun loadIntoApp(markPostEndHolidays: Boolean = true): DemoFixtureDataset =
            seedDemoData(
                database = database,
                settingsRepository = settingsRepository,
                onboardingProgressStore = onboardingProgressStore,
                notificationPreferencesStore = notificationPreferencesStore,
                backgroundWorkCanceller = backgroundWorkCanceller,
                notificationCanceller = notificationCanceller,
                alarmScheduler = alarmScheduler,
                realClock = realClock,
                markPostEndHolidays = markPostEndHolidays,
            )

        companion object {
            @Suppress("LongParameterList")
            suspend fun seedDemoData(
                database: AttendanceDatabase,
                settingsRepository: SettingsRepository,
                onboardingProgressStore: OnboardingProgressStore? = null,
                notificationPreferencesStore: NotificationPreferencesStore? = null,
                backgroundWorkCanceller: BackgroundWorkCanceller? = null,
                notificationCanceller: CheckInNotificationCanceller? = null,
                alarmScheduler: AlarmScheduler? = null,
                realClock: Clock = Clock.system(AppTime.ZONE_ID),
                markPostEndHolidays: Boolean = false,
            ): DemoFixtureDataset =
                withContext(Dispatchers.IO) {
                    val dataset = DemoPortalFixture.buildDataset()
                    val fixtureStartClock = Clock.fixed(DemoPortalFixture.SLOT_CREATED_AT, AppTime.ZONE_ID)
                    val fixtureEndClock = Clock.fixed(DemoPortalFixture.FIXTURE_TEST_NOW, AppTime.ZONE_ID)

                    backgroundWorkCanceller?.cancelAll()
                    notificationCanceller?.cancelAll()
                    notificationPreferencesStore?.clear()
                    settingsRepository.clearAllData()
                    onboardingProgressStore?.markSetupComplete()

                    settingsRepository.updatePreferences(
                        periodMinutes = dataset.periodMinutes,
                        targetPercent = dataset.targetPercent,
                    )
                    settingsRepository.updateSetupProgress(
                        setupState = SetupState.ACTIVE,
                        setupNextWeekday = 0,
                    )

                    val semesterRepository =
                        SemesterRepositoryImpl(
                            database = database,
                            semesterDao = database.semesterDao(),
                            subjectDao = database.subjectDao(),
                            slotDao = database.slotDao(),
                            clock = fixtureStartClock,
                        )
                    val subjectRepository =
                        SubjectRepositoryImpl(
                            database = database,
                            semesterDao = database.semesterDao(),
                            subjectDao = database.subjectDao(),
                            slotDao = database.slotDao(),
                            clock = fixtureStartClock,
                        )
                    val slotRepository =
                        SlotRepositoryImpl(
                            database = database,
                            slotDao = database.slotDao(),
                            subjectDao = database.subjectDao(),
                            clock = fixtureStartClock,
                        )
                    val holidayRepository =
                        HolidayRepositoryImpl(
                            database = database,
                            holidayDao = database.holidayDao(),
                            checkInDao = database.checkInDao(),
                            attendanceEventDao = database.attendanceEventDao(),
                            clock = fixtureStartClock,
                        )
                    val checkInRepository =
                        CheckInRepositoryImpl(
                            database = database,
                            checkInDao = database.checkInDao(),
                            attendanceEventDao = database.attendanceEventDao(),
                            clock = fixtureEndClock,
                        )

                    val semester =
                        semesterRepository.startNewSemester(
                            name = dataset.semesterName,
                            startedOn = dataset.semesterStartedOn,
                            copyTimetable = false,
                            createdAt = DemoPortalFixture.SLOT_CREATED_AT,
                        )

                    val subjectIdByName =
                        dataset.subjects.associate { spec ->
                            val created =
                                subjectRepository.createSubject(
                                    semesterId = semester.id,
                                    rawName = spec.name,
                                    openingAttended = 0,
                                    openingTotal = 0,
                                )
                            val opening = dataset.openingBalances.getValue(spec.name)
                            if (opening.total > 0) {
                                subjectRepository.upsertOpeningBalance(
                                    subjectId = created.subject.id,
                                    attendedPeriods = opening.attended,
                                    totalPeriods = opening.total,
                                )
                            }
                            spec.name to created.subject.id
                        }

                    val slotIdByKey =
                        dataset.slots.associate { spec ->
                            val subjectId = subjectIdByName.getValue(spec.subjectName)
                            val slot =
                                slotRepository.createSlot(
                                    subjectId = subjectId,
                                    weekday = spec.weekday,
                                    timeRange = spec.timeRange,
                                    weight = spec.weight,
                                )
                            spec.key to slot.id
                        }

                    dataset.holidays.sorted().forEach { holidayDate ->
                        holidayRepository.addHoliday(holidayDate)
                    }

                    // Write check-ins and answers through CheckInRepository so attendance_events stays append-only.
                    dataset.occurrences.forEach { occurrence ->
                        val subjectId = subjectIdByName.getValue(occurrence.slot.subjectName)
                        val slotId = slotIdByKey.getValue(occurrence.slot.key)
                        val dueAt =
                            ZonedDateTime
                                .of(occurrence.date, occurrence.slot.timeRange.end, AppTime.ZONE_ID)
                                .toInstant()
                        val checkInId = "demo-${occurrence.date}-${occurrence.slot.key}"
                        checkInRepository.insertIdempotently(
                            CheckIn(
                                id = checkInId,
                                subjectId = subjectId,
                                slotId = slotId,
                                localDate = occurrence.date,
                                timeRange = occurrence.slot.timeRange,
                                weight = occurrence.slot.weight,
                                dueAt = dueAt,
                                status = CheckInStatus.NOTIFIED,
                                answer = null,
                                attendedPeriods = 0,
                                isLate = false,
                                notificationSuppressed = true,
                                answeredAt = null,
                                updatedAt = dueAt,
                                version = 1,
                            ),
                        )
                        if (occurrence.answer != null) {
                            checkInRepository.answerCheckIn(
                                checkInId = checkInId,
                                answer = occurrence.answer,
                                source = EventSource.USER,
                                answeredAt = dueAt.plusSeconds(ANSWER_DELAY_SECONDS),
                            )
                        }
                    }

                    // When loaded in-app on a real device date after 2026-12-08, mark 2026-12-09..yesterday
                    // as holidays so no unanswered classes flood Pending.
                    if (markPostEndHolidays) {
                        val realToday = realClock.currentAppDate()
                        var date = dataset.dataEndDate.plusDays(1)
                        while (date.isBefore(realToday)) {
                            holidayRepository.addHoliday(date)
                            date = date.plusDays(1)
                        }
                    }

                    alarmScheduler?.rescheduleNextAlarm()
                    dataset
                }
        }
    }
