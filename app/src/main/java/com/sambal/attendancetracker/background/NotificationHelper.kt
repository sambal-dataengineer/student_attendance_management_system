package com.sambal.attendancetracker.background

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sambal.attendancetracker.R
import com.sambal.attendancetracker.domain.model.CheckIn
import com.sambal.attendancetracker.domain.schedule.CheckInNotificationCanceller
import com.sambal.attendancetracker.presentation.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val CONFIRMATION_TIMEOUT_MS = 10L * 60L * 1000L

@Singleton
class NotificationHelper
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : CheckInNotifier,
        CheckInNotificationCanceller {
        private val notificationManager: NotificationManager? =
            context.getSystemService(NotificationManager::class.java)

        fun ensureChannels() {
            val manager = notificationManager ?: return
            val checkInsChannel =
                NotificationChannel(
                    CHANNEL_CLASS_CHECKINS,
                    context.getString(R.string.notification_channel_class_checkins_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_class_checkins_desc)
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            val remindersChannel =
                NotificationChannel(
                    CHANNEL_REMINDERS,
                    context.getString(R.string.notification_channel_reminders_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = context.getString(R.string.notification_channel_reminders_desc)
                }
            manager.createNotificationChannel(checkInsChannel)
            manager.createNotificationChannel(remindersChannel)
        }

        fun areNotificationsEnabled(): Boolean {
            val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            val runtimeGranted =
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
            return systemEnabled && runtimeGranted
        }

        override fun currentCopyTemplates(): NotificationCopyTemplates =
            NotificationCopyTemplates(
                regularPrompt = context.getString(R.string.checkin_prompt_regular),
                weightTwoPrompt = context.getString(R.string.checkin_prompt_weight_two),
                latePrompt = context.getString(R.string.checkin_prompt_late),
                recordedAttended = context.getString(R.string.confirmation_recorded_attended),
                recordedPartial = context.getString(R.string.confirmation_recorded_partial),
                recordedAbsent = context.getString(R.string.confirmation_recorded_absent),
                recordedBunked = context.getString(R.string.confirmation_recorded_bunked),
                cancelled = context.getString(R.string.confirmation_cancelled),
                holiday = context.getString(R.string.confirmation_holiday),
                statsNow = context.getString(R.string.confirmation_stats_now),
                statsNoData = context.getString(R.string.confirmation_stats_no_data),
                canSkip = context.getString(R.string.confirmation_can_skip),
                needAttend = context.getString(R.string.confirmation_need_attend),
                alreadyAnswered = context.getString(R.string.checkin_already_answered),
                holidayRejected = context.getString(R.string.checkin_rejected_holiday),
            )

        override fun postCheckInPrompt(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
        ): Boolean =
            postPromptInternal(
                checkIn = checkIn,
                subjectName = subjectName,
                isLate = isLate,
                silent = false,
            )

        override fun restoreAwaitingPrompt(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
        ) {
            postPromptInternal(
                checkIn = checkIn,
                subjectName = subjectName,
                isLate = isLate,
                silent = true,
            )
        }

        private fun postPromptInternal(
            checkIn: CheckIn,
            subjectName: String,
            isLate: Boolean,
            silent: Boolean,
        ): Boolean {
            val manager = notificationManager
            val posted =
                if (!areNotificationsEnabled() || manager == null) {
                    false
                } else {
                    ensureChannels()
                    val body =
                        NotificationTextBuilder.buildPromptText(
                            subjectName = subjectName,
                            timeRange = checkIn.timeRange,
                            weight = checkIn.weight,
                            isLate = isLate,
                            templates = currentCopyTemplates(),
                        )
                    val notificationId = notificationIdForCheckIn(checkIn.id)
                    val attendedIntent =
                        actionPendingIntent(
                            action = AnswerActionReceiver.ACTION_ATTENDED,
                            checkInId = checkIn.id,
                            requestSalt = ":ATTENDED",
                        )
                    val absentIntent =
                        actionPendingIntent(
                            action = AnswerActionReceiver.ACTION_ABSENT,
                            checkInId = checkIn.id,
                            requestSalt = ":ABSENT",
                        )
                    val notification =
                        NotificationCompat
                            .Builder(context, CHANNEL_CLASS_CHECKINS)
                            .setSmallIcon(R.drawable.ic_notification_checkin)
                            .setContentTitle(context.getString(R.string.notification_checkin_title))
                            .setContentText(body)
                            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                            .setContentIntent(todayContentPendingIntent(checkIn.id))
                            .setAutoCancel(true)
                            .setCategory(NotificationCompat.CATEGORY_REMINDER)
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                            .setSilent(silent)
                            .addAction(0, context.getString(R.string.answer_button_attended), attendedIntent)
                            .addAction(0, context.getString(R.string.answer_button_absent), absentIntent)
                            .build()
                    manager.notify(notificationId, notification)
                    true
                }
            return posted
        }

        override fun postQuietConfirmation(
            checkInId: String,
            confirmationText: String,
            includeUndoAction: Boolean,
        ) {
            if (!areNotificationsEnabled()) return
            val manager = notificationManager ?: return
            ensureChannels()

            val builder =
                NotificationCompat
                    .Builder(context, CHANNEL_CLASS_CHECKINS)
                    .setSmallIcon(R.drawable.ic_notification_checkin)
                    .setContentTitle(context.getString(R.string.notification_checkin_title))
                    .setContentText(confirmationText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(confirmationText))
                    .setContentIntent(todayContentPendingIntent(checkInId))
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setSilent(true)
                    .setOnlyAlertOnce(true)
                    .setTimeoutAfter(CONFIRMATION_TIMEOUT_MS)

            if (includeUndoAction) {
                val undoIntent =
                    actionPendingIntent(
                        action = AnswerActionReceiver.ACTION_UNDO,
                        checkInId = checkInId,
                        requestSalt = ":UNDO",
                    )
                builder.addAction(0, context.getString(R.string.action_undo_label), undoIntent)
            }

            manager.notify(notificationIdForCheckIn(checkInId), builder.build())
        }

        override fun cancelForCheckIn(checkInId: String) {
            notificationManager?.cancel(notificationIdForCheckIn(checkInId))
        }

        override fun cancelAll() {
            notificationManager?.cancelAll()
        }

        private fun todayContentPendingIntent(checkInId: String): PendingIntent =
            PendingIntent.getActivity(
                context,
                requestCodeFor(checkInId, ":CONTENT"),
                MainActivity.openTodayIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun actionPendingIntent(
            action: String,
            checkInId: String,
            requestSalt: String,
        ): PendingIntent {
            val intent =
                AnswerActionReceiver.createIntent(
                    context = context,
                    action = action,
                    checkInId = checkInId,
                )
            return PendingIntent.getBroadcast(
                context,
                requestCodeFor(checkInId, requestSalt),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        companion object {
            const val CHANNEL_CLASS_CHECKINS = "class_checkins"
            const val CHANNEL_REMINDERS = "reminders"

            fun notificationIdForCheckIn(checkInId: String): Int {
                val positive = checkInId.hashCode() and Int.MAX_VALUE
                return if (positive == 0) 1 else positive
            }

            private fun requestCodeFor(
                checkInId: String,
                salt: String,
            ): Int = (checkInId + salt).hashCode()
        }
    }
