package com.sambal.attendancetracker.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sambal.attendancetracker.domain.schedule.BackgroundWorkCanceller
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val PERIODIC_INTERVAL_MINUTES = 60L

/**
 * Hourly catch-up worker (E4): ensures check-ins exist, posts late notifications for any
 * unanswered check-ins due within the last 24 hours that have no delivery log yet, and
 * recomputes the next class-end alarm.
 */
class CatchUpWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result =
        try {
            val entryPoint =
                EntryPointAccessors.fromApplication(
                    applicationContext,
                    BackgroundEntryPoint::class.java,
                )
            entryPoint.notificationCoordinator().processDueCheckIns(forceLateCopy = true)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }

    companion object {
        const val UNIQUE_WORK_NAME = "checkin_catch_up_periodic"

        fun schedulePeriodic(context: Context) {
            val request =
                PeriodicWorkRequestBuilder<CatchUpWorker>(
                    PERIODIC_INTERVAL_MINUTES,
                    TimeUnit.MINUTES,
                ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}

@Singleton
class WorkManagerBackgroundCanceller
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : BackgroundWorkCanceller {
        override fun cancelAll() {
            WorkManager.getInstance(context).cancelUniqueWork(CatchUpWorker.UNIQUE_WORK_NAME)
        }
    }
