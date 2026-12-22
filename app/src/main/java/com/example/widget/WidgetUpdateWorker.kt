package com.example.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class WidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            // Passive location only (zero background GPS wakeups for optimal battery life)
            WidgetUpdater.updateAllWidgets(applicationContext, requestFreshLocation = false)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "aurahud_battery_smart_periodic_sync"
        private const val CHARGING_FOLLOWUP_WORK_NAME = "aurahud_charging_eta_followup"

        /**
         * Schedules a Doze-friendly, flex-batched 30-minute background sync that pauses
         * automatically when battery is critically low.
         */
        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
                30, TimeUnit.MINUTES,
                10, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        /**
         * While plugged in (zero battery cost), refreshes charging wattage & completion ETA
         * every 5 minutes. Automatically cancels the moment power is disconnected.
         */
        fun syncAdaptiveSchedule(context: Context, isActivelyCharging: Boolean) {
            schedulePeriodic(context)
            val wm = WorkManager.getInstance(context)
            if (isActivelyCharging) {
                val chargingConstraints = Constraints.Builder()
                    .setRequiresCharging(true)
                    .build()
                val followup = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
                    .setInitialDelay(5, TimeUnit.MINUTES)
                    .setConstraints(chargingConstraints)
                    .build()
                wm.enqueueUniqueWork(
                    CHARGING_FOLLOWUP_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    followup
                )
            } else {
                wm.cancelUniqueWork(CHARGING_FOLLOWUP_WORK_NAME)
            }
        }

        fun cancelAll(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(CHARGING_FOLLOWUP_WORK_NAME)
        }
    }
}
