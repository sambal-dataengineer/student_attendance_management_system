package com.sambal.attendancetracker.background

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.sambal.attendancetracker.domain.model.Answer
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.model.CheckInStatus
import com.sambal.attendancetracker.domain.model.SetupState
import com.sambal.attendancetracker.domain.repository.CheckInRepository
import com.sambal.attendancetracker.domain.repository.NotificationLogRepository
import com.sambal.attendancetracker.domain.repository.SemesterRepository
import com.sambal.attendancetracker.domain.repository.SettingsRepository
import com.sambal.attendancetracker.domain.repository.SlotRepository
import com.sambal.attendancetracker.domain.repository.SubjectRepository
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.schedule.AppTime
import com.sambal.attendancetracker.domain.schedule.TimeRange
import com.sambal.attendancetracker.domain.schedule.appWeekday
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class NotificationsAndSchedulerInstrumentedTest {
    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager
    private lateinit var entryPoint: BackgroundEntryPoint
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var semesterRepository: SemesterRepository
    private lateinit var subjectRepository: SubjectRepository
    private lateinit var slotRepository: SlotRepository
    private lateinit var checkInRepository: CheckInRepository
    private lateinit var notificationLogRepository: NotificationLogRepository
    private lateinit var alarmScheduler: AlarmScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        notificationManager = context.getSystemService(NotificationManager::class.java)
        entryPoint = EntryPointAccessors.fromApplication(context.applicationContext, BackgroundEntryPoint::class.java)
        settingsRepository = entryPoint.settingsRepository()
        semesterRepository = entryPoint.semesterRepository()
        subjectRepository = entryPoint.subjectRepository()
        slotRepository = entryPoint.slotRepository()
        checkInRepository = entryPoint.checkInRepository()
        notificationLogRepository = entryPoint.notificationLogRepository()
        alarmScheduler = entryPoint.alarmScheduler()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }

        runBlocking {
            settingsRepository.clearAllData()
            alarmScheduler.rescheduleNextAlarm()
        }
        notificationManager.cancelAll()
        entryPoint.notificationHelper().ensureChannels()
    }

    @After
    fun tearDown() {
        runBlocking {
            settingsRepository.clearAllData()
            alarmScheduler.rescheduleNextAlarm()
        }
        notificationManager.cancelAll()
    }

    @Test
    fun classEndBroadcast_postsPromptWithTwoActions_andIsIdempotentAcrossReBroadcast() =
        runBlocking {
            val now = Instant.now()
            val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
            val sem = semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val maths = subjectRepository.createSubject(sem.id, "Maths").subject
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = maths.id,
                    slotId = null,
                    localDate = today,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = now.minusSeconds(120),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = now.minusSeconds(120),
                )
            assertTrue(checkInRepository.insertIdempotently(checkIn))

            val broadcast =
                Intent(context, ClassEndReceiver::class.java).apply {
                    action = ClassEndReceiver.ACTION_CLASS_END
                }
            context.sendBroadcast(broadcast)

            val expectedNotificationId = NotificationHelper.notificationIdForCheckIn(checkIn.id)
            val firstNotification = awaitActiveNotification(expectedNotificationId)
            assertNotNull(firstNotification)
            assertEquals(2, firstNotification!!.actions?.size ?: 0)
            val bodyText =
                firstNotification.extras
                    .getCharSequence(Notification.EXTRA_TEXT)
                    ?.toString()
                    .orEmpty()
            assertTrue(bodyText.contains("Maths"))
            assertEquals(1, notificationLogRepository.getForCheckIn(checkIn.id).size)

            // Re-broadcasting must not duplicate the notification or insert a second log entry.
            context.sendBroadcast(broadcast)
            Thread.sleep(600)
            val matchingNotifications =
                notificationManager.activeNotifications.filter {
                    it.id == expectedNotificationId
                }
            assertEquals(1, matchingNotifications.size)
            assertEquals(1, notificationLogRepository.getForCheckIn(checkIn.id).size)
        }

    @Test
    fun answerActionBroadcast_recordsAttendedPostsConfirmationWithUndo_andUndoRestoresPrompt() =
        runBlocking {
            val now = Instant.now()
            val today = now.atZone(AppTime.ZONE_ID).toLocalDate()
            val sem = semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val maths =
                subjectRepository
                    .createSubject(
                        sem.id,
                        "Maths",
                        openingAttended = 18,
                        openingTotal = 22,
                    ).subject
            val checkIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = maths.id,
                    slotId = null,
                    localDate = today,
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = now.minusSeconds(120),
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = now.minusSeconds(120),
                )
            assertTrue(checkInRepository.insertIdempotently(checkIn))
            assertTrue(entryPoint.notificationHelper().postCheckInPrompt(checkIn, "Maths", isLate = false))

            val notificationId = NotificationHelper.notificationIdForCheckIn(checkIn.id)
            assertNotNull(awaitActiveNotification(notificationId))

            context.sendBroadcast(
                AnswerActionReceiver.createIntent(
                    context = context,
                    action = AnswerActionReceiver.ACTION_ATTENDED,
                    checkInId = checkIn.id,
                ),
            )
            awaitCondition { checkInRepository.getById(checkIn.id)?.answer == Answer.ATTENDED }
            awaitCondition {
                val n = notificationManager.activeNotifications.firstOrNull { it.id == notificationId }?.notification
                n?.actions?.size == 1 &&
                    n.extras
                        .getCharSequence(Notification.EXTRA_TEXT)
                        ?.toString()
                        ?.contains("Recorded: Maths attended") == true
            }

            context.sendBroadcast(
                AnswerActionReceiver.createIntent(
                    context = context,
                    action = AnswerActionReceiver.ACTION_UNDO,
                    checkInId = checkIn.id,
                ),
            )
            awaitCondition { checkInRepository.getById(checkIn.id)?.answer == null }
            awaitCondition {
                val n = notificationManager.activeNotifications.firstOrNull { it.id == notificationId }?.notification
                n?.actions?.size == 2
            }
        }

    @Test
    fun nextAlarmScheduler_setsPendingIntentOnAdd_updatesOnEdit_andCancelsWhenCleared() =
        runBlocking {
            val tomorrow = ZonedDateTime.now(AppTime.ZONE_ID).toLocalDate().plusDays(1)
            val sem = semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val maths = subjectRepository.createSubject(sem.id, "Maths").subject
            val slot =
                slotRepository.createSlot(
                    subjectId = maths.id,
                    weekday = tomorrow.appWeekday(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                )

            alarmScheduler.rescheduleNextAlarm()
            val afterAdd =
                NextAlarmScheduler.buildAlarmPendingIntent(
                    context = context,
                    flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                )
            assertNotNull(afterAdd)

            slotRepository.updateSlot(
                slotId = slot.id,
                weekday = tomorrow.appWeekday(),
                timeRange = TimeRange(LocalTime.of(10, 0), LocalTime.of(10, 50)),
                weight = 1,
            )
            alarmScheduler.rescheduleNextAlarm()
            val afterEdit =
                NextAlarmScheduler.buildAlarmPendingIntent(
                    context = context,
                    flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                )
            assertNotNull(afterEdit)

            slotRepository.archiveSlot(slot.id)
            alarmScheduler.rescheduleNextAlarm()
            val afterClear =
                NextAlarmScheduler.buildAlarmPendingIntent(
                    context = context,
                    flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                )
            assertNull(afterClear)
        }

    @Test
    fun bootCatchUp_notifies2HourLateClass_andSkips30HourOldClass() =
        runBlocking {
            val now = Instant.now()
            val twoHoursAgo = now.minusSeconds(2 * 3_600L)
            val thirtyHoursAgo = now.minusSeconds(30 * 3_600L)
            val sem = semesterRepository.getOrCreateCurrentSemester()
            settingsRepository.updateSetupProgress(SetupState.ACTIVE, AppTime.MONDAY)
            val physics = subjectRepository.createSubject(sem.id, "Physics").subject

            val recentCheckIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = physics.id,
                    slotId = null,
                    localDate = twoHoursAgo.atZone(AppTime.ZONE_ID).toLocalDate(),
                    timeRange = TimeRange(LocalTime.of(9, 0), LocalTime.of(9, 50)),
                    weight = 1,
                    dueAt = twoHoursAgo,
                    status = CheckInStatus.NOTIFIED,
                    updatedAt = twoHoursAgo,
                )
            val oldCheckIn =
                CheckIn(
                    id = UUID.randomUUID().toString(),
                    subjectId = physics.id,
                    slotId = null,
                    localDate = thirtyHoursAgo.atZone(AppTime.ZONE_ID).toLocalDate(),
                    timeRange = TimeRange(LocalTime.of(8, 0), LocalTime.of(8, 50)),
                    weight = 1,
                    dueAt = thirtyHoursAgo,
                    status = CheckInStatus.MISSED,
                    updatedAt = thirtyHoursAgo,
                )
            assertTrue(checkInRepository.insertIdempotently(recentCheckIn))
            assertTrue(checkInRepository.insertIdempotently(oldCheckIn))

            // Invoke BootAndSystemReceiver directly since BOOT_COMPLETED is a protected system broadcast.
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                BootAndSystemReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
            }

            val recentNotifId = NotificationHelper.notificationIdForCheckIn(recentCheckIn.id)
            val recentNotif = awaitActiveNotification(recentNotifId)
            assertNotNull(recentNotif)
            val text =
                recentNotif!!
                    .extras
                    .getCharSequence(Notification.EXTRA_TEXT)
                    ?.toString()
                    .orEmpty()
            assertTrue(text.contains("Late check-in"))

            val oldNotifId = NotificationHelper.notificationIdForCheckIn(oldCheckIn.id)
            assertNull(notificationManager.activeNotifications.firstOrNull { it.id == oldNotifId })
            assertTrue(notificationLogRepository.getForCheckIn(oldCheckIn.id).isEmpty())

            // Verify 30h-old check-in stays silently in Pending (7-day window).
            val pending = checkInRepository.observeAwaitingAnswer(now.minusSeconds(7L * 86_400L)).first()
            assertTrue(pending.any { it.id == oldCheckIn.id })

            val workInfos =
                WorkManager
                    .getInstance(
                        context,
                    ).getWorkInfosForUniqueWork(CatchUpWorker.UNIQUE_WORK_NAME)
                    .get()
            assertTrue(workInfos.isNotEmpty())
        }

    private fun awaitActiveNotification(notificationId: Int): Notification? {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val found = notificationManager.activeNotifications.firstOrNull { it.id == notificationId }?.notification
            if (found != null) return found
            Thread.sleep(50)
        }
        return notificationManager.activeNotifications.firstOrNull { it.id == notificationId }?.notification
    }

    private suspend fun awaitCondition(condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            delay(50)
        }
        assertTrue("Timed out waiting for condition", condition())
    }
}
