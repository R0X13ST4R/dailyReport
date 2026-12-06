package com.dailyreport.app.data

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.dailyreport.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Keeps the app up to date without visiting GitHub. Every successful build publishes its APK
 * and a small version file to the repository's "latest" release; the app compares that version
 * with its own and, if it is newer, downloads the APK and hands it to Android to install.
 *
 * Android decides whether to ask first. The first update always shows the system's install
 * prompt. After that, on Android 12 and later, the app counts as its own installer and updates
 * can go in without a prompt, which is what lets the background check install them unattended.
 */
object Updater {

    private const val BASE = "https://github.com/R0X13ST4R/dailyReport/releases/download/latest"
    private const val VERSION_URL = "$BASE/version.json"
    private const val APK_URL = "$BASE/daily-report.apk"
    const val STATUS_ACTION = "com.dailyreport.app.UPDATE_STATUS"

    @Serializable
    data class Version(val versionCode: Int = 0, val versionName: String = "")

    /** What the update is doing, for the banner in the app. */
    sealed class State {
        object Idle : State()
        data class Available(val version: Version) : State()
        data class Downloading(val percent: Int) : State()
        object Installing : State()
        data class Failed(val reason: String) : State()
    }

    val state = MutableStateFlow<State>(State.Idle)
    private val json = Json { ignoreUnknownKeys = true }

    /** The newer version on offer, or null when the app is current or the check fails. */
    suspend fun check(): Version? = withContext(Dispatchers.IO) {
        try {
            val latest = json.decodeFromString(Version.serializer(), ReportRepository.download(VERSION_URL))
            if (latest.versionCode > BuildConfig.VERSION_CODE) latest else null
        } catch (e: Exception) {
            null
        }
    }

    /** Downloads the new APK straight into an install session and asks Android to install it. */
    suspend fun install(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        try {
            state.value = State.Downloading(0)
            val installer = app.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(app.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                val connection = URL(APK_URL).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 60_000
                    if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Server answered ${connection.responseCode}")
                    val total = connection.contentLengthLong
                    session.openWrite("update.apk", 0, -1).use { out ->
                        connection.inputStream.use { input ->
                            val buffer = ByteArray(64 * 1024)
                            var done = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                out.write(buffer, 0, read)
                                done += read
                                if (total > 0) state.value = State.Downloading((done * 100 / total).toInt())
                            }
                        }
                        session.fsync(out)
                    }
                } finally {
                    connection.disconnect()
                }
                state.value = State.Installing
                val callback = PendingIntent.getBroadcast(
                    app,
                    sessionId,
                    Intent(app, UpdateReceiver::class.java).setAction(STATUS_ACTION),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(callback.intentSender)
            }
        } catch (e: Exception) {
            state.value = State.Failed(e.message ?: "The update could not be downloaded.")
        }
    }

    /**
     * Called from the background refresh. Installs a waiting update only when the app is not on
     * screen, because installing closes the app. If Android insists on asking, nothing happens
     * here and the banner offers the update the next time the app is opened.
     */
    suspend fun installInBackground(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE) return
        if (check() != null) install(context)
    }
}

/** Hears back from Android about an install: shows its prompt if it wants one, or records a failure. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val prompt = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                try {
                    if (prompt != null) context.startActivity(prompt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    // The app is in the background and may not open a screen; the banner will offer it later.
                    Updater.state.value = Updater.State.Idle
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.state.value = Updater.State.Idle
            PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.state.value = Updater.State.Idle
            else -> Updater.state.value = Updater.State.Failed(
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Android could not install the update."
            )
        }
    }
}
