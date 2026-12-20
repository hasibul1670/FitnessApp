package nodomain.freeyourgadget.gadgetbridge.activities.fitness

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.entities.ZenPulseFitnessDay
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

internal data class FitnessDay(
    val steps: Long? = null,
    val meters: Double? = null,
    val calories: Double? = null,
    val walkingSeconds: Long? = null,
    val speed: Double? = null,
    val pace: Double? = null,
    val syncedAt: Long = 0,
    val stepActiveSeconds: Long? = null,
) {
    val hasData get() = listOf(steps, meters, calories, walkingSeconds, speed).any { it != null }
}

internal data class FitnessGoals(val steps: Int, val meters: Int, val calories: Int, val minutes: Int)

internal class FitnessData(private val context: Context) {
    val prefs = context.getSharedPreferences("zenpulse_fitness", Context.MODE_PRIVATE)
    val goals get() = FitnessGoals(prefs.getInt("steps", 10_000), prefs.getInt("meters", 7_000),
        prefs.getInt("calories", 300), prefs.getInt("minutes", 60))
    val stepLength get() = prefs.getInt("step_cm", 70) / 100.0
    val useBand get() = prefs.getBoolean("band_source", false)
    val connected get() = prefs.getBoolean("hc_connected", false)
    val automatic get() = prefs.getBoolean("automatic", true)
    val showMeters get() = prefs.getBoolean("unit_meters", false)
    val lastSync get() = prefs.getLong("last_sync", 0)
    val status get() = if (Build.VERSION.SDK_INT >= 28) HealthConnectClient.getSdkStatus(context)
        else HealthConnectClient.SDK_UNAVAILABLE

    fun client(): HealthConnectClient? = if (status == HealthConnectClient.SDK_AVAILABLE)
        HealthConnectClient.getOrCreate(context) else null

    fun canReadInBackground(client: HealthConnectClient): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    fun canReadHistory(client: HealthConnectClient): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    fun sourceName() = if (useBand || !connected) "Smart Band 11" else "Mi Fitness · Health Connect"

    fun estimatedDistance(steps: Long?): Double? = steps?.times(stepLength)

    private fun cacheKey(date: LocalDate): String = "${date}|${ZoneId.systemDefault().id}|$MI_FITNESS"

    suspend fun cached(date: LocalDate): FitnessDay? = withContext(Dispatchers.IO) {
        if (useBand || !connected) return@withContext null
        GBApplication.acquireDbReadOnly().use {
            it.daoSession.zenPulseFitnessDayDao.load(cacheKey(date))?.let { row ->
                FitnessDay(row.steps, row.distanceMeters, row.calories, row.walkingSeconds,
                    row.walkingSpeed, row.walkingPace, row.syncedAt)
            }
        }
    }

    suspend fun sync(first: LocalDate, last: LocalDate, background: Boolean = false): Boolean =
        withContext(Dispatchers.IO) {
            syncLock.withLock {
                val client = client() ?: return@withLock false
                if (!connected || useBand) return@withLock false
                val granted = client.permissionController.getGrantedPermissions()
                if (granted.intersect(readPermissions).isEmpty() ||
                    background && (!canReadInBackground(client) || BACKGROUND !in granted)) return@withLock false
                val zone = ZoneId.systemDefault()
                val now = System.currentTimeMillis()
                var date = if (HISTORY in granted) first else maxOf(first, LocalDate.now(zone).minusDays(29))
                if (date > last) return@withLock false
                while (!date.isAfter(last)) {
                    val day = readDay(client, granted, date, zone, now)
                    if (!connected || useBand || ZoneId.systemDefault() != zone) return@withLock false
                    GBApplication.acquireDB().use {
                        it.daoSession.zenPulseFitnessDayDao.insertOrReplace(ZenPulseFitnessDay(
                            cacheKey(date), date.toString(), MI_FITNESS, day.steps, day.meters, day.calories,
                            day.walkingSeconds, day.speed, day.pace, now))
                    }
                    if (date == LocalDate.now(zone)) FitnessGoalNotifications.check(context, this@FitnessData, date, day)
                    date = date.plusDays(1)
                }
                prefs.edit { putLong("last_sync", now) }
                true
            }
        }

    private suspend fun readDay(client: HealthConnectClient, granted: Set<String>, date: LocalDate,
                                zone: ZoneId, now: Long): FitnessDay {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val range = TimeRangeFilter.between(start, end)
        val metrics = buildSet {
            if (HealthPermission.getReadPermission(StepsRecord::class) in granted) add(StepsRecord.COUNT_TOTAL)
            if (HealthPermission.getReadPermission(DistanceRecord::class) in granted) add(DistanceRecord.DISTANCE_TOTAL)
            if (HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class) in granted)
                add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
        }
        val totals = if (metrics.isEmpty()) null else client.aggregate(AggregateRequest(metrics, range, origins))
        var walkingSeconds: Long? = null
        var pairedSeconds = 0L
        var pairedMeters = 0.0
        var weightedSpeed = 0.0
        var speedSeconds = 0L
        if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) in granted) {
            val sessions = mutableListOf<ExerciseSessionRecord>()
            var page: String? = null
            do {
                val response = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range,
                    origins, pageToken = page))
                sessions += response.records.filter { it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_WALKING }
                page = response.pageToken
            } while (page != null)
            var previousEnd = start
            for (session in sessions.sortedBy { it.startTime }) {
                val from = maxOf(start, session.startTime, previousEnd)
                val to = minOf(end, session.endTime)
                if (from >= to) continue
                previousEnd = to
                val seconds = Duration.between(from, to).seconds
                walkingSeconds = (walkingSeconds ?: 0) + seconds
                val sessionRange = TimeRangeFilter.between(from, to)
                if (DistanceRecord.DISTANCE_TOTAL in metrics) {
                    val distance = client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL),
                        sessionRange, origins))[DistanceRecord.DISTANCE_TOTAL]?.inMeters
                    if (distance != null && distance > 0 && seconds > 0) {
                        pairedSeconds += seconds
                        pairedMeters += distance
                        continue
                    }
                }
                if (HealthPermission.getReadPermission(SpeedRecord::class) in granted && seconds > 0) {
                    val speed = client.aggregate(AggregateRequest(setOf(SpeedRecord.SPEED_AVG),
                        sessionRange, origins))[SpeedRecord.SPEED_AVG]?.inMetersPerSecond
                    if (speed != null && speed > 0) {
                        weightedSpeed += speed * seconds
                        speedSeconds += seconds
                    }
                }
            }
        }
        val matchedSpeed = walkingSpeed(pairedMeters, pairedSeconds)
        return FitnessDay(totals?.get(StepsRecord.COUNT_TOTAL), totals?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters,
            totals?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories, walkingSeconds,
            matchedSpeed ?: if (speedSeconds > 0) weightedSpeed * 3.6 / speedSeconds else null,
            walkingPace(pairedMeters, pairedSeconds), now)
    }

    companion object {
        const val MI_FITNESS = "com.xiaomi.wearable"
        const val BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
        const val HISTORY = "android.permission.health.READ_HEALTH_DATA_HISTORY"
        private val origins = setOf(DataOrigin(MI_FITNESS))
        private val syncLock = Mutex()
        val readPermissions = setOf(StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class,
            ExerciseSessionRecord::class, SpeedRecord::class).map(HealthPermission::getReadPermission).toSet()

        fun walkingSpeed(meters: Double, seconds: Long): Double? =
            if (meters > 0 && seconds > 0) meters * 3.6 / seconds else null

        fun walkingPace(meters: Double, seconds: Long): Double? =
            if (meters > 0 && seconds > 0) seconds * 1000 / (meters * 60) else null
    }
}
