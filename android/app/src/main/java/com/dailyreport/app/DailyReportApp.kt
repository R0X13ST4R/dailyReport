package com.dailyreport.app

import android.app.Application
import com.dailyreport.app.work.RefreshWorker

class DailyReportApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RefreshWorker.schedule(this)
    }
}
