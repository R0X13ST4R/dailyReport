package com.dailyreport.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailyreport.app.data.ReportRepository
import com.dailyreport.app.data.Updater
import com.dailyreport.app.widget.updateAllWidgets
import java.util.concurrent.TimeUnit

/**
 * Background refresh. Runs every six hours when the phone is online, so the report published
 * at about 3 am is on the phone by morning even if one run is delayed by battery saving.
 */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val outcome = ReportRepository.refresh(applicationContext)
        updateAllWidgets(applicationContext)
        // Installs a waiting app update if Android allows it without asking and the app is not open.
        try {
            Updater.installInBackground(applicationContext)
        } catch (e: Exception) {
            // An update problem must never fail the report refresh.
        }
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_NAME = "refresh-report"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
