package com.dailyreport.app.ui

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dailyreport.app.data.Report
import com.dailyreport.app.data.ReportRepository
import com.dailyreport.app.widget.updateAllWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReportViewModel(app: Application) : AndroidViewModel(app) {

    var report by mutableStateOf<Report?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            report = withContext(Dispatchers.IO) { ReportRepository.cached(getApplication<Application>()) }
            refresh()
        }
    }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            ReportRepository.refresh(getApplication<Application>())
                .onSuccess {
                    report = it
                    error = null
                }
                .onFailure { error = it.message ?: "Could not download the report." }
            refreshing = false
            updateAllWidgets(getApplication<Application>())
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Black behind the status and navigation bars, with light icons on them.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShortcut(intent)
        setContent {
            DailyReportTheme {
                val model: ReportViewModel = viewModel()
                ReportScreen(
                    report = model.report,
                    refreshing = model.refreshing,
                    error = model.error,
                    onRefresh = model::refresh,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app refreshes the radar widget's picture, even on mobile data.
        com.dailyreport.app.work.RadarWorker.refreshNow(this, force = true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    private fun handleShortcut(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_OPEN)) {
            OPEN_RADAR -> Shortcuts.openRadar = true
            OPEN_WATER -> Shortcuts.openTab = TAB_WATER
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_RADAR = "radar"
        const val OPEN_WATER = "water"
    }
}
