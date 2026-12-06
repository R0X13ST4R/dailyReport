package com.dailyreport.app.work

import android.content.Context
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
import com.dailyreport.app.data.RadarSnapshot
import com.dailyreport.app.widget.RadarWidget
import java.util.concurrent.TimeUnit

/**
 * Keeps the radar widget's picture fresh. Android allows background work every 15 minutes at
 * most, and may delay it to save battery. Does nothing unless a radar widget is on the home screen.
 */
class RadarWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val placed = try {
            GlanceAppWidgetManager(applicationContext).getGlanceIds(RadarWidget::class.java).isNotEmpty()
        } catch (e: Exception) {
            false
        }
        if (!placed) return Result.success()
        RadarSnapshot.refresh(applicationContext)
        try {
            RadarWidget().updateAll(applicationContext)
        } catch (e: Exception) {
            // A widget failing to redraw must never fail the job.
        }
        return Result.success()
    }

    companion object {
        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "refresh-radar",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RadarWorker>(15, TimeUnit.MINUTES).setConstraints(online).build(),
            )
        }

        /** One extra run straight away, for when the widget is first added or its picture is old. */
        fun refreshNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "refresh-radar-now",
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<RadarWorker>().setConstraints(online).build(),
            )
        }
    }
}
