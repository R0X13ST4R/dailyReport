package com.dailyreport.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailyreport.app.R
import com.dailyreport.app.data.Format
import com.dailyreport.app.data.WaterStore
import com.dailyreport.app.ui.MainActivity
import com.dailyreport.app.widget.updateWaterWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Checks every half hour whether the day's water is behind pace, and if so sends one gentle
 * reminder, at most every 90 minutes and only between the hours set in the Water tab.
 */
class WaterReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        WaterReminder.checkNow(applicationContext)
        return Result.success()
    }
}

object WaterReminder {
    private const val WORK_NAME = "water-reminder"
    private const val CHANNEL = "water"
    private const val NOTIFICATION_ID = 4100
    private const val GAP_MS = 90 * 60 * 1000L
    const val ACTION_ADD = "com.dailyreport.app.ADD_WATER"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WaterReminderWorker>(30, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun checkNow(context: Context) {
        if (!WaterStore.remindersOn(context) || !canNotify(context)) return
        val now = LocalTime.now()
        if (now.hour < WaterStore.remindFrom(context) || now.hour >= WaterStore.remindTo(context)) return
        val today = WaterStore.today(context)
        val goal = WaterStore.goal(context)
        if (today >= goal) return
        val behind = WaterStore.paceNow(context, now) - today
        // Only when a whole bottle or more behind.
        if (behind < WaterStore.SERVE_ML) return
        val time = System.currentTimeMillis()
        if (time - WaterStore.remindedAt(context) < GAP_MS) return
        notify(context, behind, goal - today)
        WaterStore.markReminded(context, time)
    }

    private fun notify(context: Context, behind: Int, left: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Water reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "A nudge when your water is behind for the time of day"
                }
            )
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_WATER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val add = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, WaterActionReceiver::class.java).setAction(ACTION_ADD),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val bottles = (behind + WaterStore.SERVE_ML - 1) / WaterStore.SERVE_ML
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_water_drop)
            .setColor(0xFF2DD4BF.toInt())
            .setContentTitle("Time for some water")
            .setContentText("${Format.litres(behind)} behind · $bottles bottle${if (bottles == 1) "" else "s"} to catch up, ${Format.litres(left)} left today")
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Add ${WaterStore.SERVE_ML} ml", add)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Permission was taken away: nothing to do.
        }
    }

    fun dismiss(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }
}

/** The reminder's "Add 600 ml" button. */
class WaterActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WaterReminder.ACTION_ADD) return
        WaterStore.add(context, WaterStore.SERVE_ML)
        WaterReminder.dismiss(context)
        val done = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                updateWaterWidgets(context)
            } finally {
                done.finish()
            }
        }
    }
}
