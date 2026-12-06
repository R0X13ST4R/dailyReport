package com.dailyreport.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dailyreport.app.BuildConfig
import com.dailyreport.app.data.Updater
import kotlinx.coroutines.launch

/**
 * A strip under the date that appears when a newer version of the app is waiting, with a
 * button to install it. It checks each time the app is opened.
 */
@Composable
internal fun UpdateBanner() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()

    fun look() {
        scope.launch {
            // Leave a download or install that is under way alone.
            if (Updater.state.value is Updater.State.Idle || Updater.state.value is Updater.State.Available) {
                val newer = Updater.check()
                Updater.state.value = if (newer != null) Updater.State.Available(newer) else Updater.State.Idle
            }
        }
    }
    LaunchedEffect(Unit) { look() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { look() }

    val current = state
    if (current is Updater.State.Idle) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Accent.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            when (current) {
                is Updater.State.Available -> {
                    Text("App update ready", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${current.version.versionName} · you have ${BuildConfig.VERSION_NAME}", color = Palette.Muted, fontSize = 11.sp)
                }
                is Updater.State.Downloading -> {
                    Text("Downloading update… ${current.percent}%", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                is Updater.State.Installing -> {
                    Text("Installing…", color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("If Android asks, tap Update. The app closes and reopens itself.", color = Palette.Muted, fontSize = 11.sp)
                }
                is Updater.State.Failed -> {
                    Text("Update did not install", color = Palette.Warm, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(current.reason, color = Palette.Muted, fontSize = 11.sp, maxLines = 2)
                }
                else -> Unit
            }
        }
        if (current is Updater.State.Available || current is Updater.State.Failed) {
            Spacer(Modifier.width(10.dp))
            Text(
                if (current is Updater.State.Failed) "Try again" else "Update",
                color = Palette.Background,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Palette.Accent)
                    .clickable { scope.launch { Updater.install(context) } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
