package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.CadenceDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.CashFlowType
import com.example.data.model.EntryStatus
import com.example.domain.RenewalCalculator
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class RenewalAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = CadenceDatabase.getInstance(applicationContext)
        val prefs = UserPreferencesRepository(applicationContext)
        val today = LocalDate.now()

        val activeEntries = db.recurringEntryDao().getAllActiveSnapshots()
            .filter {
                it.flowType == CashFlowType.EXPENSE &&
                    it.status == EntryStatus.ACTIVE &&
                    it.remindersEnabled
            }

        val alreadyNotified = prefs.getNotifiedCycleKeys()

        for (entry in activeEntries) {
            val targetDate = RenewalCalculator.nextUpcomingDate(entry, today)
            val daysUntil = RenewalCalculator.daysUntilNextCharge(entry, today)
            val leadDays = entry.reminderDaysBefore.coerceAtLeast(0).toLong()

            if (daysUntil in 0L..leadDays) {
                val cycleKey = "${entry.syncId}_${targetDate.toEpochDay()}"
                if (cycleKey !in alreadyNotified) {
                    RenewalNotificationHelper.postRenewalNotification(
                        context = applicationContext,
                        entry = entry,
                        daysUntil = daysUntil
                    )
                    prefs.markCycleNotified(cycleKey)
                }
            }
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "cadence_daily_renewal_check"
        private const val IMMEDIATE_WORK_NAME = "cadence_immediate_renewal_check"

        fun schedulePeriodicChecks(context: Context) {
            val request = PeriodicWorkRequestBuilder<RenewalAlertWorker>(
                12, TimeUnit.HOURS
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runImmediateCheck(context: Context) {
            val request = OneTimeWorkRequestBuilder<RenewalAlertWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
