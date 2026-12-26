package com.dailyreport.app

import android.app.Application
import com.dailyreport.app.work.RadarWorker
import com.dailyreport.app.work.RefreshWorker
import com.dailyreport.app.work.WaterReminder

class DailyReportApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RefreshWorker.schedule(this)
        RadarWorker.schedule(this)
        WaterReminder.schedule(this)
    }
}
