package com.dailyreport.app.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SkinTemperatureRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.reflect.KClass

/** Everything known about one day. A value is null when the watch recorded nothing for it. */
@Serializable
data class HealthDay(
    val date: String,
    val steps: Long? = null,
    val distanceM: Double? = null,
    val floors: Double? = null,
    val activeKcal: Double? = null,
    val totalKcal: Double? = null,
    val exerciseMin: Int? = null,
    /** Sleep that ended on this date, so "last night" belongs to the morning it finished. */
    val sleepMin: Int? = null,
    val deepMin: Int? = null,
    val remMin: Int? = null,
    val lightMin: Int? = null,
    val awakeMin: Int? = null,
    /** In bed but unsettled, where the watch reports it separately from fully awake. */
    val restlessMin: Int? = null,
    /** The night minute by minute: every stretch of each sleep stage, in order. */
    val segments: List<SleepSegment> = emptyList(),
    val bedtime: String? = null,
    val wake: String? = null,
    val restingHr: Int? = null,
    val avgHr: Int? = null,
    val minHr: Int? = null,
    val maxHr: Int? = null,
    val hrv: Double? = null,
    val spo2: Double? = null,
    val breathing: Double? = null,
    val skinTemp: Double? = null,
    val weightKg: Double? = null,
    val bodyFat: Double? = null,
    val vo2Max: Double? = null,
)

/** One stretch of a sleep stage. Times are seconds since 1970; [stage] is one of the STAGE codes. */
@Serializable
data class SleepSegment(val start: Long, val end: Long, val stage: Int) {
    companion object {
        const val AWAKE = 0
        const val RESTLESS = 1
        const val REM = 2
        const val LIGHT = 3
        const val DEEP = 4
        /** Asleep, with no detail about how deeply. */
        const val ASLEEP = 5
    }
}

@Serializable
data class Workout(val start: String, val minutes: Int, val name: String)

@Serializable
data class HealthLog(
    val days: List<HealthDay> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val syncedAt: Long = 0,
)

/** Bowen's weather on one day, for comparing against sleep and activity. */
@Serializable
data class DayWeather(val max: Double? = null, val min: Double? = null, val rain: Double? = null)

class HeartSample(val epochMs: Long, val bpm: Int)

/**
 * Reads the watch's data from Health Connect (Android's shared health store, which the Google
 * Health / Fitbit app writes to) and keeps a day-by-day history on the phone. Health Connect only
 * hands over recent data, so the history kept here is what makes long comparisons possible.
 * Nothing in this file is ever sent off the phone.
 */
object HealthStore {

    private const val LOG_FILE = "health_log.json"
    private const val WEATHER_FILE = "weather_days.json"
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val WEATHER_FORMAT = MapSerializer(String.serializer(), DayWeather.serializer())
    private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    private val TYPES: List<KClass<out Record>> = listOf(
        StepsRecord::class,
        DistanceRecord::class,
        FloorsClimbedRecord::class,
        ActiveCaloriesBurnedRecord::class,
        TotalCaloriesBurnedRecord::class,
        ExerciseSessionRecord::class,
        SleepSessionRecord::class,
        HeartRateRecord::class,
        RestingHeartRateRecord::class,
        HeartRateVariabilityRmssdRecord::class,
        OxygenSaturationRecord::class,
        RespiratoryRateRecord::class,
        SkinTemperatureRecord::class,
        WeightRecord::class,
        BodyFatRecord::class,
        Vo2MaxRecord::class,
    )

    /** What the app asks to read. The last one lets it fetch data older than 30 days. */
    val PERMISSIONS: Set<String> =
        TYPES.map { HealthPermission.getReadPermission(it) }.toSet() + HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    const val AVAILABLE = 0
    const val NEEDS_UPDATE = 1
    const val UNAVAILABLE = 2

    fun status(context: Context): Int = try {
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> NEEDS_UPDATE
            else -> UNAVAILABLE
        }
    } catch (e: Exception) {
        UNAVAILABLE
    }

    suspend fun granted(context: Context): Set<String> = try {
        HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
    } catch (e: Exception) {
        emptySet()
    }

    // ---------- Saved history ----------

    suspend fun load(context: Context): HealthLog = withContext(Dispatchers.IO) {
        try {
            val file = File(context.filesDir, LOG_FILE)
            if (file.exists()) json.decodeFromString(HealthLog.serializer(), file.readText()) else HealthLog()
        } catch (e: Exception) {
            HealthLog()
        }
    }

    private fun save(context: Context, log: HealthLog) {
        val temp = File(context.filesDir, "$LOG_FILE.tmp")
        temp.writeText(json.encodeToString(HealthLog.serializer(), log))
        val file = File(context.filesDir, LOG_FILE)
        if (!temp.renameTo(file)) {
            file.writeText(temp.readText())
            temp.delete()
        }
    }

    /** New readings win; anything the new reading lacks is kept from the old one. */
    private fun merge(old: HealthDay?, new: HealthDay): HealthDay {
        if (old == null) return new
        return HealthDay(
            date = new.date,
            steps = new.steps ?: old.steps,
            distanceM = new.distanceM ?: old.distanceM,
            floors = new.floors ?: old.floors,
            activeKcal = new.activeKcal ?: old.activeKcal,
            totalKcal = new.totalKcal ?: old.totalKcal,
            exerciseMin = new.exerciseMin ?: old.exerciseMin,
            sleepMin = new.sleepMin ?: old.sleepMin,
            deepMin = if (new.sleepMin != null) new.deepMin else old.deepMin,
            remMin = if (new.sleepMin != null) new.remMin else old.remMin,
            lightMin = if (new.sleepMin != null) new.lightMin else old.lightMin,
            awakeMin = if (new.sleepMin != null) new.awakeMin else old.awakeMin,
            restlessMin = if (new.sleepMin != null) new.restlessMin else old.restlessMin,
            segments = if (new.sleepMin != null && new.segments.isNotEmpty()) new.segments else old.segments,
            bedtime = new.bedtime ?: old.bedtime,
            wake = new.wake ?: old.wake,
            restingHr = new.restingHr ?: old.restingHr,
            avgHr = new.avgHr ?: old.avgHr,
            minHr = new.minHr ?: old.minHr,
            maxHr = new.maxHr ?: old.maxHr,
            hrv = new.hrv ?: old.hrv,
            spo2 = new.spo2 ?: old.spo2,
            breathing = new.breathing ?: old.breathing,
            skinTemp = new.skinTemp ?: old.skinTemp,
            weightKg = new.weightKg ?: old.weightKg,
            bodyFat = new.bodyFat ?: old.bodyFat,
            vo2Max = new.vo2Max ?: old.vo2Max,
        )
    }

    // ---------- Reading from Health Connect ----------

    /** One total or average per day for a kind of record. A kind the user did not allow is skipped. */
    private suspend fun daily(
        client: HealthConnectClient,
        metrics: Set<AggregateMetric<*>>,
        from: LocalDateTime,
        to: LocalDateTime,
        use: (String, AggregationResult) -> Unit,
    ) {
        try {
            val groups = client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(metrics, TimeRangeFilter.between(from, to), Period.ofDays(1))
            )
            for (group in groups) use(group.startTime.toLocalDate().toString(), group.result)
        } catch (e: Exception) {
            // Not allowed, or not supported on this phone: leave those values empty.
        }
    }

    private suspend fun <T : Record> readAll(client: HealthConnectClient, type: KClass<T>, from: Instant, to: Instant): List<T> {
        val all = mutableListOf<T>()
        try {
            var token: String? = null
            do {
                val page = client.readRecords(
                    ReadRecordsRequest(recordType = type, timeRangeFilter = TimeRangeFilter.between(from, to), pageToken = token)
                )
                all += page.records
                token = page.pageToken
            } while (token != null && all.size < 20_000)
        } catch (e: Exception) {
            // As above.
        }
        return all
    }

    private fun exerciseName(record: ExerciseSessionRecord): String {
        val title = record.title
        if (!title.isNullOrBlank()) return title
        return when (record.exerciseType) {
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walk"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Run"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Bike ride"
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hike"
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
            ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dancing"
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength training"
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swim"
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "Interval training"
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical"
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing"
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING -> "Stair climbing"
            else -> "Workout"
        }
    }

    /**
     * Fetches recent days from Health Connect and folds them into the saved history. The first
     * time it reaches back as far as it is allowed; after that it only re-reads the days since the
     * last visit (plus two, because sleep and totals for recent days get corrected late).
     */
    suspend fun sync(context: Context): HealthLog = withContext(Dispatchers.IO) {
        val log = load(context)
        try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            if (granted.isEmpty()) return@withContext log

            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val back: Long = when {
                log.days.isEmpty() && HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted -> 365
                log.days.isEmpty() -> 30
                // Nights saved before the app kept sleep stages are read again once, to fill them in.
                log.days.none { it.segments.isNotEmpty() } -> 30
                else -> (ChronoUnit.DAYS.between(Instant.ofEpochMilli(log.syncedAt).atZone(zone).toLocalDate(), today) + 2).coerceIn(2, 60)
            }
            val firstDay = today.minusDays(back)
            val from = firstDay.atStartOfDay()
            val to = today.plusDays(1).atStartOfDay()
            val fromInstant = from.atZone(zone).toInstant()
            val toInstant = Instant.now()

            val fresh = HashMap<String, HealthDay>()
            fun edit(date: String, change: (HealthDay) -> HealthDay) {
                fresh[date] = change(fresh[date] ?: HealthDay(date))
            }

            daily(client, setOf(StepsRecord.COUNT_TOTAL), from, to) { date, r ->
                r[StepsRecord.COUNT_TOTAL]?.let { v -> edit(date) { it.copy(steps = v) } }
            }
            daily(client, setOf(DistanceRecord.DISTANCE_TOTAL), from, to) { date, r ->
                r[DistanceRecord.DISTANCE_TOTAL]?.let { v -> edit(date) { it.copy(distanceM = v.inMeters) } }
            }
            daily(client, setOf(FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL), from, to) { date, r ->
                r[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL]?.let { v -> edit(date) { it.copy(floors = v) } }
            }
            daily(client, setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), from, to) { date, r ->
                r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.let { v -> edit(date) { it.copy(activeKcal = v.inKilocalories) } }
            }
            daily(client, setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), from, to) { date, r ->
                r[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.let { v -> edit(date) { it.copy(totalKcal = v.inKilocalories) } }
            }
            daily(client, setOf(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL), from, to) { date, r ->
                r[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.let { v -> edit(date) { it.copy(exerciseMin = v.toMinutes().toInt()) } }
            }
            daily(client, setOf(HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX), from, to) { date, r ->
                val avg = r[HeartRateRecord.BPM_AVG]
                if (avg != null) {
                    edit(date) {
                        it.copy(avgHr = avg.toInt(), minHr = r[HeartRateRecord.BPM_MIN]?.toInt(), maxHr = r[HeartRateRecord.BPM_MAX]?.toInt())
                    }
                }
            }
            daily(client, setOf(RestingHeartRateRecord.BPM_AVG), from, to) { date, r ->
                r[RestingHeartRateRecord.BPM_AVG]?.let { v -> edit(date) { it.copy(restingHr = v.toInt()) } }
            }
            daily(client, setOf(SkinTemperatureRecord.TEMPERATURE_DELTA_AVG), from, to) { date, r ->
                r[SkinTemperatureRecord.TEMPERATURE_DELTA_AVG]?.let { v -> edit(date) { it.copy(skinTemp = v.inCelsius) } }
            }

            // Sleep: each session counts towards the day it ended on.
            val sleepByDay = readAll(client, SleepSessionRecord::class, fromInstant.minus(Duration.ofHours(12)), toInstant)
                .groupBy { it.endTime.atZone(zone).toLocalDate() }
            for ((day, sessions) in sleepByDay) {
                if (day.isBefore(firstDay)) continue
                var asleep = 0L
                var deep = 0L
                var rem = 0L
                var light = 0L
                var awake = 0L
                var restless = 0L
                val segments = mutableListOf<SleepSegment>()
                for (session in sessions.sortedBy { it.startTime }) {
                    if (session.stages.isEmpty()) {
                        asleep += Duration.between(session.startTime, session.endTime).toMinutes()
                        segments += SleepSegment(session.startTime.epochSecond, session.endTime.epochSecond, SleepSegment.ASLEEP)
                        continue
                    }
                    for (stage in session.stages.sortedBy { it.startTime }) {
                        val minutes = Duration.between(stage.startTime, stage.endTime).toMinutes()
                        val kind = when (stage.stage) {
                            SleepSessionRecord.STAGE_TYPE_DEEP -> SleepSegment.DEEP
                            SleepSessionRecord.STAGE_TYPE_REM -> SleepSegment.REM
                            SleepSessionRecord.STAGE_TYPE_LIGHT -> SleepSegment.LIGHT
                            SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepSegment.AWAKE
                            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> SleepSegment.RESTLESS
                            else -> SleepSegment.ASLEEP
                        }
                        when (kind) {
                            SleepSegment.DEEP -> { deep += minutes; asleep += minutes }
                            SleepSegment.REM -> { rem += minutes; asleep += minutes }
                            SleepSegment.LIGHT -> { light += minutes; asleep += minutes }
                            SleepSegment.AWAKE -> awake += minutes
                            SleepSegment.RESTLESS -> restless += minutes
                            else -> asleep += minutes
                        }
                        segments += SleepSegment(stage.startTime.epochSecond, stage.endTime.epochSecond, kind)
                    }
                }
                // Bed and wake times come from the longest sleep of the day, not from a nap.
                val main = sessions.maxByOrNull { Duration.between(it.startTime, it.endTime) } ?: continue
                edit(day.toString()) {
                    it.copy(
                        sleepMin = asleep.toInt(),
                        deepMin = deep.toInt(),
                        remMin = rem.toInt(),
                        lightMin = light.toInt(),
                        awakeMin = awake.toInt(),
                        restlessMin = restless.toInt(),
                        segments = segments,
                        bedtime = CLOCK.format(main.startTime.atZone(zone)),
                        wake = CLOCK.format(main.endTime.atZone(zone)),
                    )
                }
            }

            // Spot readings: the day's average, or the latest for things like weight.
            fun dayOf(time: Instant): String = time.atZone(zone).toLocalDate().toString()
            readAll(client, HeartRateVariabilityRmssdRecord::class, fromInstant, toInstant).groupBy { dayOf(it.time) }.forEach { (date, list) ->
                edit(date) { it.copy(hrv = list.map { r -> r.heartRateVariabilityMillis }.average()) }
            }
            readAll(client, OxygenSaturationRecord::class, fromInstant, toInstant).groupBy { dayOf(it.time) }.forEach { (date, list) ->
                edit(date) { it.copy(spo2 = list.map { r -> r.percentage.value }.average()) }
            }
            readAll(client, RespiratoryRateRecord::class, fromInstant, toInstant).groupBy { dayOf(it.time) }.forEach { (date, list) ->
                edit(date) { it.copy(breathing = list.map { r -> r.rate }.average()) }
            }
            readAll(client, WeightRecord::class, fromInstant, toInstant).groupBy { dayOf(it.time) }.forEach { (date, list) ->
                edit(date) { it.copy(weightKg = list.maxByOrNull { r -> r.time }?.weight?.inKilograms) }
            }
            readAll(client, BodyFatRecord::class, fromInstant, toInstant).groupBy { dayOf(it.time) }.forEach { (date, list) ->
                edit(date) { it.copy(bodyFat = list.maxByOrNull { r -> r.time }?.percentage?.value) }
            }
            readAll(client, Vo2MaxRecord::class, fromInstant, toInstant).groupBy { dayOf(it.time) }.forEach { (date, list) ->
                edit(date) { it.copy(vo2Max = list.maxByOrNull { r -> r.time }?.vo2MillilitersPerMinuteKilogram) }
            }

            val workouts = readAll(client, ExerciseSessionRecord::class, fromInstant, toInstant).map {
                Workout(it.startTime.toString(), Duration.between(it.startTime, it.endTime).toMinutes().toInt(), exerciseName(it))
            }

            val days = log.days.associateBy { it.date }.toMutableMap()
            for ((date, day) in fresh) days[date] = merge(days[date], day)
            val merged = HealthLog(
                days = days.values.sortedBy { it.date },
                workouts = (log.workouts + workouts).associateBy { it.start }.values.sortedByDescending { it.start }.take(300),
                syncedAt = System.currentTimeMillis(),
            )
            save(context, merged)
            merged
        } catch (e: Exception) {
            log
        }
    }

    /** Today's heart rate, thinned to a few hundred points for a chart. */
    suspend fun todayHeart(context: Context): List<HeartSample> = withContext(Dispatchers.IO) {
        try {
            val client = HealthConnectClient.getOrCreate(context)
            val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant()
            val samples = readAll(client, HeartRateRecord::class, start, Instant.now())
                .flatMap { it.samples }
                .sortedBy { it.time }
            val step = (samples.size / 400).coerceAtLeast(1)
            samples.filterIndexed { index, _ -> index % step == 0 }.map { HeartSample(it.time.toEpochMilli(), it.beatsPerMinute.toInt()) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------- Bowen's weather by day ----------

    /**
     * Bowen's daily temperatures and rain, kept on the phone and topped up from Open-Meteo, so
     * sleep and steps can be compared with the weather on the same days.
     */
    suspend fun weather(context: Context): Map<String, DayWeather> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, WEATHER_FILE)
        val saved: Map<String, DayWeather> = try {
            if (file.exists()) json.decodeFromString(WEATHER_FORMAT, file.readText()) else emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
        try {
            val text = ReportRepository.download(
                "https://api.open-meteo.com/v1/forecast?latitude=${Live.BOWEN_LAT}&longitude=${Live.BOWEN_LON}" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&past_days=92&forecast_days=1&timezone=Australia%2FBrisbane"
            )
            val daily = json.parseToJsonElement(text).jsonObject["daily"]?.jsonObject ?: return@withContext saved
            fun numbers(name: String): List<Double?> =
                (daily[name] as? JsonArray)?.map { (it as? JsonPrimitive)?.doubleOrNull } ?: emptyList()
            val dates = (daily["time"] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() } ?: emptyList()
            val max = numbers("temperature_2m_max")
            val min = numbers("temperature_2m_min")
            val rain = numbers("precipitation_sum")
            val merged = saved.toMutableMap()
            dates.forEachIndexed { i, date ->
                if (date.isNotEmpty()) merged[date] = DayWeather(max.getOrNull(i), min.getOrNull(i), rain.getOrNull(i))
            }
            file.writeText(json.encodeToString(WEATHER_FORMAT, merged))
            merged
        } catch (e: Exception) {
            saved
        }
    }
}
