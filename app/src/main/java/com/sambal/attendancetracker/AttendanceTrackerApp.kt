package com.sambal.attendancetracker

import android.app.Application
import com.sambal.attendancetracker.background.CatchUpWorker
import com.sambal.attendancetracker.background.CheckInNotificationCoordinator
import com.sambal.attendancetracker.background.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AttendanceTrackerApp : Application() {
    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var notificationCoordinator: CheckInNotificationCoordinator

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannels()
        CatchUpWorker.schedulePeriodic(this)
        appScope.launch {
            try {
                notificationCoordinator.processDueCheckIns(forceLateCopy = true)
            } catch (_: Exception) {
                // Keep app launch resilient if startup catch-up fails.
            }
        }
    }
}
