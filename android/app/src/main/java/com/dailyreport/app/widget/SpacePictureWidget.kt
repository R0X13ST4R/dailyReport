package com.dailyreport.app.widget

import android.content.Context
import android.graphics.Bitmap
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
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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
import com.dailyreport.app.data.SpacePicture
import com.dailyreport.app.ui.MainActivity
import com.dailyreport.app.ui.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** NASA's picture of the day, filling the widget. Tapping it opens the picture's page in Edge. */
class SpacePictureWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val firstReport = loadReport(context)
        val firstShown = firstReport?.space?.data?.picture
        val firstImage = loadPicture(context, firstShown)
        provideContent {
            val shown = rememberReport(context, firstReport)?.space?.data?.picture
            val image by produceState(firstImage, shown?.image) {
                // The first one is already loaded; only a new day's picture needs fetching.
                if (shown?.image != firstShown?.image || value == null) value = loadPicture(context, shown)
            }
            val size = LocalSize.current
            val tiny = size.width < 100.dp || size.height < 70.dp
            val open = if (shown?.link.isNullOrEmpty()) actionStartActivity<MainActivity>() else openInEdge(context, shown!!.link)

            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(ImageProvider(com.dailyreport.app.R.drawable.widget_black))
                    .cornerRadius(24.dp)
                    .clickable(open),
                contentAlignment = Alignment.BottomStart,
            ) {
                image?.let {
                    Image(
                        provider = ImageProvider(it),
                        contentDescription = shown?.title,
                        modifier = GlanceModifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                // At the smallest size the picture has the widget to itself.
                if (!tiny || image == null) {
                    Column(
                        GlanceModifier
                            .fillMaxWidth()
                            .background(ColorProvider(Color(0xFF000000)))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        WidgetText(shown?.title?.ifEmpty { null } ?: "Open the app to load the picture", size = 12.sp, bold = true)
                        if (!shown?.credit.isNullOrEmpty()) WidgetText("NASA picture of the day · ${shown!!.credit}", size = 10.sp, color = Palette.Muted)
                    }
                }
            }
        }
    }

    private suspend fun loadPicture(context: Context, picture: SpacePicture?): Bitmap? = withContext(Dispatchers.IO) {
        withTimeoutOrNull(15_000) { thumbnail(context, picture?.image, 1000, 1000) }
    }
}

class SpacePictureWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpacePictureWidget()
}
