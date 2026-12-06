package com.sambal.attendancetracker.background

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Re-schedules periodic catch-up work and the next class-end alarm after device boot,
 * app update, system clock/timezone changes, or exact-alarm permission state changes.
 */
class BootAndSystemReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        val action = intent?.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val appContext = context.applicationContext
        val entryPoint =
            EntryPointAccessors.fromApplication(appContext, BackgroundEntryPoint::class.java)
        val pendingResult: PendingResult? = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                if (action == ACTION_EXACT_ALARM_PERMISSION_CHANGED) {
                    entryPoint.alarmScheduler().rescheduleNextAlarm()
                } else {
                    CatchUpWorker.schedulePeriodic(appContext)
                    entryPoint.notificationCoordinator().processDueCheckIns(forceLateCopy = true)
                }
            } catch (_: Exception) {
                // Keep receiver crash-safe.
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        private val ACTION_EXACT_ALARM_PERMISSION_CHANGED: String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
            } else {
                "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
            }

        private val SUPPORTED_ACTIONS: Set<String> =
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                ACTION_EXACT_ALARM_PERMISSION_CHANGED,
            )
    }
}
