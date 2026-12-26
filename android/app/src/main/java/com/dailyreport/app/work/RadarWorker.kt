package com.dailyreport.app.work

import android.content.Context
import android.net.ConnectivityManager
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dailyreport.app.data.RadarSnapshot
import com.dailyreport.app.widget.RadarWidget
import java.util.concurrent.TimeUnit

/**
 * Keeps the radar widget's picture fresh: every 15 minutes on Wi-Fi, every 30 on mobile data,
 * and straight away when the app is opened or the widget tapped. Android may delay background
 * work to save battery. Does nothing unless a radar widget is on the home screen.
 */
class RadarWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val placed = try {
            GlanceAppWidgetManager(context).getGlanceIds(RadarWidget::class.java).isNotEmpty()
        } catch (e: Exception) {
            false
        }
        if (!placed) return Result.success()

        val forced = inputData.getBoolean(KEY_FORCE, false)
        val metered = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
        val since = System.currentTimeMillis() - RadarSnapshot.attemptedAt(context)
        // On mobile data, leave at least about 30 minutes between pictures (a little slack for
        // Android running the 15-minute job slightly early).
        if (!forced && metered && since < DATA_GAP_MS) return Result.success()
        // Never twice within a couple of minutes, however it was asked for.
        if (since < MIN_GAP_MS) return Result.success()

        RadarSnapshot.refresh(context)
        try {
            RadarWidget().updateAll(context)
        } catch (e: Exception) {
            // A widget failing to redraw must never fail the job.
        }
        return Result.success()
    }

    companion object {
        private const val KEY_FORCE = "force"
        private const val DATA_GAP_MS = 28 * 60 * 1000L
        private const val MIN_GAP_MS = 2 * 60 * 1000L
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "refresh-radar",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RadarWorker>(15, TimeUnit.MINUTES).setConstraints(online).build(),
            )
        }

        /**
         * One extra run straight away. [force] ignores the mobile-data limit, for when the app
         * is opened or the widget tapped.
         */
        fun refreshNow(context: Context, force: Boolean = false) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "refresh-radar-now",
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<RadarWorker>()
                    .setConstraints(online)
                    .setInputData(workDataOf(KEY_FORCE to force))
                    .build(),
            )
        }
    }
}
