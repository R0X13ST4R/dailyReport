package com.dailyreport.app.ui

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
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
        super.onCreate(savedInstanceState)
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
}
