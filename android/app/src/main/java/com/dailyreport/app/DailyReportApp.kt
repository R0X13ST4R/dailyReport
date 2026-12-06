package com.dailyreport.app

import android.app.Application
import com.dailyreport.app.ui.Looks
import com.dailyreport.app.work.RadarWorker
import com.dailyreport.app.work.RefreshWorker

class DailyReportApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Looks.load(this)
        RefreshWorker.schedule(this)
        RadarWorker.schedule(this)
    }
}
