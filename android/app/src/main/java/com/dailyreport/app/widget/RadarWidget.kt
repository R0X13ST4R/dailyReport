package com.dailyreport.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.unit.ColorProvider
import com.dailyreport.app.data.RadarSnapshot
import com.dailyreport.app.ui.BOMD_OUT_URL
import com.dailyreport.app.ui.Palette
import com.dailyreport.app.work.RadarWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Rain radar around Bowen as a still picture. Tapping it opens the BOM'D OUT site in Edge.
 */
class RadarWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = loadSnapshot(context)
        // Fetch straight away when the widget is new or its picture is more than 10 minutes old.
        if (first.second < System.currentTimeMillis() / 1000 - 600) RadarWorker.refreshNow(context)

        val open = actionStartActivity(openSite(context))
        provideContent {
            val change by RadarSnapshot.changes.collectAsState()
            val (picture, time) = produceState(first, change) { value = loadSnapshot(context) }.value
            val label = RadarSnapshot.siteLabel(context)
            val size = LocalSize.current
            val tiny = size.width < 100.dp || size.height < 70.dp
            // A new widget shape needs a new picture taken in that shape.
            if (RadarSnapshot.setShape(context, size.width.value, size.height.value)) RadarWorker.refreshNow(context, force = true)

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ImageProvider(com.dailyreport.app.R.drawable.widget_black))
                    .cornerRadius(24.dp)
                    .clickable(open),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (picture != null) {
                    Image(
                        provider = ImageProvider(picture),
                        contentDescription = "Rain radar around Bowen",
                        modifier = GlanceModifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Column(
                    GlanceModifier
                        .fillMaxWidth()
                        .background(ColorProvider(Color(0xFF000000)))
                        .padding(horizontal = 10.dp, vertical = if (tiny) 2.dp else 5.dp),
                ) {
                    when {
                        picture == null -> WidgetText("Radar loading…", size = 12.sp, bold = true)
                        tiny -> WidgetText(TIME.format(Instant.ofEpochSecond(time)).lowercase(), size = 10.sp, bold = true)
                        else -> {
                            WidgetText("BOM'D OUT", size = 12.sp, bold = true)
                            WidgetText(
                                label.ifEmpty { "radar" } + " · taken ${TIME.format(Instant.ofEpochSecond(time)).lowercase()}",
                                size = 10.sp,
                                color = Palette.Muted,
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun loadSnapshot(context: Context): Pair<Bitmap?, Long> = withContext(Dispatchers.IO) {
        RadarSnapshot.load(context) to RadarSnapshot.frameTime(context)
    }

    /** Opens the site in Edge, or in the phone's usual browser if Edge is not installed. */
    private fun openSite(context: Context): Intent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BOMD_OUT_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (context.packageManager.getLaunchIntentForPackage(EDGE) != null) intent.setPackage(EDGE)
        return intent
    }

    private companion object {
        const val EDGE = "com.microsoft.emmx"
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH).withZone(ZoneId.systemDefault())
    }
}

class RadarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RadarWidget()
}
