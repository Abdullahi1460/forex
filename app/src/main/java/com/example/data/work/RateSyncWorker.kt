package com.example.data.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.AbrobForexApp
import com.example.domain.OperatingMode
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Periodic background exchange rate synchronization worker.
 * Strictly honors Manual mode (never overwrites manual rates).
 */
class RateSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AbrobForexApp ?: return Result.failure()
        val prefs = app.preferencesManager.preferences.first()
        val orgId = prefs.activeOrgId ?: return Result.success()
        val org = app.repository.getOrganization(orgId) ?: return Result.success()
        val mode = OperatingMode.fromCode(org.operatingMode)
        if (mode == OperatingMode.MANUAL) {
            return Result.success()
        }
        val fetch = app.repository.fetchLiveRates(orgId, userName = "Scheduled Sync")
        return if (fetch.success) Result.success() else Result.retry()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "abrob_periodic_rate_sync"

        fun schedule(context: Context, intervalMinutes: Int) {
            val safeInterval = intervalMinutes.toLong().coerceAtLeast(15L) // Android WorkManager periodic minimum
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<RateSyncWorker>(safeInterval, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
