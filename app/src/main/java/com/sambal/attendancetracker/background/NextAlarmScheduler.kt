package com.sambal.attendancetracker.background

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sambal.attendancetracker.domain.schedule.AlarmScheduler
import com.sambal.attendancetracker.domain.usecase.NextClassEnd
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules a single wakeup alarm for the earliest upcoming class end (IST).
 * Recomputing replaces the existing PendingIntent via a fixed request code.
 */
@Singleton
class NextAlarmScheduler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val clock: Clock,
        private val nextClassEnd: NextClassEnd,
    ) : AlarmScheduler {
        private val alarmManager: AlarmManager? =
            context.getSystemService(AlarmManager::class.java)

        fun canScheduleExactAlarms(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                (alarmManager?.canScheduleExactAlarms() == true)

        override suspend fun rescheduleNextAlarm() {
            val next = nextClassEnd(clock.instant())
            if (next == null) {
                val existing =
                    buildAlarmPendingIntent(
                        context = context,
                        flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                    )
                if (existing != null) {
                    alarmManager?.cancel(existing)
                    existing.cancel()
                }
                return
            }

            val pendingIntent = requireNotNull(buildAlarmPendingIntent(context))
            val triggerAtMillis = next.endInstant.toEpochMilli()
            if (canScheduleExactAlarms()) {
                try {
                    alarmManager?.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent,
                    )
                } catch (_: SecurityException) {
                    alarmManager?.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent,
                    )
                }
            } else {
                alarmManager?.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent,
                )
            }
        }

        companion object {
            const val ALARM_REQUEST_CODE = 1001

            fun buildAlarmPendingIntent(
                context: Context,
                flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ): PendingIntent? {
                val intent =
                    Intent(context, ClassEndReceiver::class.java).apply {
                        action = ClassEndReceiver.ACTION_CLASS_END
                    }
                return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
            }
        }
    }
