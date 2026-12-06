package com.dailyreport.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.floor

/**
 * A still picture of the latest rain radar, centred on Bowen, for the home-screen widget.
 * A widget cannot show a live web page, so this is drawn here from RainViewer's radar tiles
 * over an OpenStreetMap base map and saved on the phone.
 */
object RadarSnapshot {

    private const val ZOOM = 7
    private const val TILE = 256
    private const val SIZE = 512
    private const val IMAGE_FILE = "radar_snapshot.png"
    private const val PREFS = "radar_snapshot"
    private const val KEY_TIME = "frame_time"
    private const val USER_AGENT = "DailyReportApp/1.7 (personal Android home-screen widget)"

    /** Goes up each time a new picture is saved, so a widget on screen knows to reload. */
    val changes = MutableStateFlow(0)

    private fun imageFile(context: Context) = File(context.filesDir, IMAGE_FILE)

    /** The saved picture, or null if none has been made yet. Call off the main thread. */
    fun load(context: Context): Bitmap? = try {
        imageFile(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
    } catch (e: Exception) {
        null
    }

    /** When the saved picture's radar scan was taken, in seconds since 1970; 0 if there is none. */
    fun frameTime(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_TIME, 0)

    /** Draws and saves a fresh picture. Returns false if the radar could not be fetched. */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val frame = Live.radarFrames().lastOrNull() ?: return@withContext false
            val (tileX, tileY) = Live.tilePosition(Live.BOWEN_LAT, Live.BOWEN_LON, ZOOM)
            // Top-left corner of the picture on the world map, in pixels, with Bowen in the middle.
            val left = tileX * TILE - SIZE / 2
            val top = tileY * TILE - SIZE / 2

            val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(22, 26, 34))
            val basePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(darkMap()) }
            val radarPaint = Paint(Paint.FILTER_BITMAP_FLAG)

            var radarTiles = 0
            for (x in floor(left / TILE).toInt()..floor((left + SIZE - 1) / TILE).toInt()) {
                for (y in floor(top / TILE).toInt()..floor((top + SIZE - 1) / TILE).toInt()) {
                    val dx = (x * TILE - left).toFloat()
                    val dy = (y * TILE - top).toFloat()
                    baseTile(context, x, y)?.let { canvas.drawBitmap(it, dx, dy, basePaint) }
                    decode(runCatching { bytes(Live.radarTile(frame, ZOOM, x, y)) }.getOrNull())?.let {
                        canvas.drawBitmap(it, dx, dy, radarPaint)
                        radarTiles++
                    }
                }
            }
            if (radarTiles == 0) return@withContext false

            // Bowen: a white dot with a dark ring so it shows over both map and rain.
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            dot.color = Color.BLACK
            canvas.drawCircle(SIZE / 2f, SIZE / 2f, 8f, dot)
            dot.color = Color.WHITE
            canvas.drawCircle(SIZE / 2f, SIZE / 2f, 5.5f, dot)

            val temp = File(context.filesDir, "$IMAGE_FILE.tmp")
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!temp.renameTo(imageFile(context))) {
                temp.copyTo(imageFile(context), overwrite = true)
                temp.delete()
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_TIME, frame.epochSeconds).apply()
            changes.value++
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Turns the light street map into a dark grey one: land near black, sea a little lighter. */
    private fun darkMap(): ColorMatrix {
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        matrix.postConcat(
            ColorMatrix(
                floatArrayOf(
                    -0.9f, 0f, 0f, 0f, 240f,
                    0f, -0.9f, 0f, 0f, 243f,
                    0f, 0f, -0.9f, 0f, 252f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        return matrix
    }

    /** Base map tiles never change, so each is downloaded once and kept on the phone. */
    private fun baseTile(context: Context, x: Int, y: Int): Bitmap? {
        val file = File(File(context.filesDir, "map_tiles").apply { mkdirs() }, "${ZOOM}_${x}_$y.png")
        if (!file.exists()) {
            val data = runCatching { bytes(Live.mapTile(ZOOM, x, y)) }.getOrNull() ?: return null
            if (decode(data) == null) return null
            file.writeBytes(data)
        }
        return BitmapFactory.decodeFile(file.path)
    }

    private fun decode(data: ByteArray?): Bitmap? = data?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    private fun bytes(address: String): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("Server answered $code")
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
