package com.dailyreport.app.data

import android.content.Context
import com.dailyreport.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/** Downloads the nightly report, puts the live weather into it, and keeps the last good copy on the phone. */
object ReportRepository {

    private const val CACHE_FILE = "report.json"
    /** Goes up each time a new report is saved, so open widgets know to reload. */
    val version = MutableStateFlow(0)

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun cacheFile(context: Context) = File(context.filesDir, CACHE_FILE)

    /** The last saved report, or null if none has been downloaded yet. Call off the main thread. */
    fun cached(context: Context): Report? = try {
        val file = cacheFile(context)
        if (file.exists()) json.decodeFromString<Report>(file.readText()) else null
    } catch (e: Exception) {
        null
    }

    /** Fetches the latest report and saves it. The saved copy is only replaced by one that parses. */
    suspend fun refresh(context: Context): Result<Report> = withContext(Dispatchers.IO) {
        runCatching {
            if (BuildConfig.REPORT_URL.contains("GITHUB_USERNAME")) {
                throw IOException("The report address has not been set up yet.")
            }
            val text = download(BuildConfig.REPORT_URL)
            val report = withLiveWeather(json.decodeFromString<Report>(text), cached(context))
            val saved = json.encodeToString(Report.serializer(), report)
            val temp = File(context.filesDir, "$CACHE_FILE.tmp")
            temp.writeText(saved)
            if (!temp.renameTo(cacheFile(context))) {
                cacheFile(context).writeText(saved)
                temp.delete()
            }
            version.value++
            report
        }
    }

    /**
     * The report with the weather as it is now. Without a connection to the weather service it
     * keeps whichever is newer: the weather already on the phone or the report's own.
     */
    private fun withLiveWeather(report: Report, previous: Report?): Report {
        val section = report.weather ?: Section()
        val base = section.data ?: previous?.weather?.data ?: Weather()
        val live = runCatching { LiveWeather.fetch() }.getOrNull()
        if (live != null) {
            val data = base.copy(current = live.current, hourly = live.hourly, daily = live.daily)
            return report.copy(weather = Section(fetchedAt = Instant.now().toString(), data = data))
        }
        val kept = previous?.weather ?: return report
        val old = kept.data ?: return report
        if (kept.fetchedAt.orEmpty() <= section.fetchedAt.orEmpty()) return report
        return report.copy(weather = kept.copy(data = base.copy(current = old.current, hourly = old.hourly, daily = old.daily)))
    }

    /** Fetches a small text or JSON document. Call from a background thread. */
    fun download(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.useCaches = false
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("Server answered $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
