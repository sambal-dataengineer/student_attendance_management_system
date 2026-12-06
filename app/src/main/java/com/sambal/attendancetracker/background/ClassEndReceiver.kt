package com.sambal.attendancetracker.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Triggered by the single class-end alarm. Materializes ended check-ins, notifies unanswered
 * ones from the last 24 hours without an existing delivery log, and sets the next alarm.
 */
class ClassEndReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent?,
    ) {
        if (intent?.action != ACTION_CLASS_END) return
        val appContext = context.applicationContext
        val entryPoint =
            EntryPointAccessors.fromApplication(appContext, BackgroundEntryPoint::class.java)
        val pendingResult: PendingResult? = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                entryPoint.notificationCoordinator().processDueCheckIns(forceLateCopy = false)
            } catch (_: Exception) {
                // Keep receiver crash-safe if background execution is interrupted.
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_CLASS_END = "com.sambal.attendancetracker.action.CLASS_END"
    }
}
