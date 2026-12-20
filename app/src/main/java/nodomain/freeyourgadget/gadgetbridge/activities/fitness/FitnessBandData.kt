package nodomain.freeyourgadget.gadgetbridge.activities.fitness

import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryData
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryEntries
import nodomain.freeyourgadget.gadgetbridge.widgets.DashboardQuery
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetDataScope
import java.time.LocalDate
import java.time.ZoneId

internal object FitnessBandData {
    suspend fun read(date: LocalDate, band: GBDevice?, samples: List<ActivitySample>? = null): FitnessDay {
        if (band == null) return FitnessDay()
        val scope = WidgetDataScope(DashboardQuery.forDay(date), listOf(band))
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toEpochSecond()
        val end = date.plusDays(1).atStartOfDay(zone).toEpochSecond()
        val day = (samples ?: scope.allSamples(band)).filter { it.timestamp.toLong() in start until end }
        // Band 11 realtime totals and daily summary files can carry cumulative values across midnight.
        // Use dated activity samples for the direct source, with an exact local day boundary.
        val steps = day.map { it.steps }.filter { it >= 0 }.takeIf { it.isNotEmpty() }?.sumOf { it.toLong() }
        val calories = day.map { it.activeCalories }.filter { it >= 0 }.takeIf { it.isNotEmpty() }
            ?.sumOf { it.toLong() }?.div(1000.0)
        val meters = day.map { it.distanceCm }.filter { it >= 0 }.takeIf { it.isNotEmpty() }
            ?.sumOf { it.toLong() }?.div(100.0)
        val walks = scope.workoutSummaries(listOf(scope.dbDeviceId(band))).filter {
            ActivityKind.fromCode(it.activityKind) in walkingKinds
        }.sortedBy { it.startTime }
        var lastEnd = start
        var seconds: Long? = null
        var distance = 0.0
        var matchedSeconds = 0L
        for (walk in walks) {
            val from = walk.startTime.time / 1000
            val to = walk.endTime.time / 1000
            if (from < lastEnd || to <= from || to > end) continue
            lastEnd = to
            val duration = to - from
            seconds = (seconds ?: 0) + duration
            val meters = runCatching {
                ActivitySummaryData.fromJson(walk.summaryData)
                    .getNumber(ActivitySummaryEntries.DISTANCE_METERS, 0.0).toDouble()
            }.getOrDefault(0.0)
            if (meters > 0) {
                distance += meters
                matchedSeconds += duration
            }
        }
        return FitnessDay(steps = steps, meters = meters, calories = calories, walkingSeconds = seconds,
            speed = FitnessData.walkingSpeed(distance, matchedSeconds),
            pace = FitnessData.walkingPace(distance, matchedSeconds), stepActiveSeconds = stepActiveSeconds(day))
    }

    /** Each dated minute with steps contributes once, even if several stored samples overlap it. */
    fun stepActiveSeconds(samples: List<ActivitySample>): Long? {
        val minutes = samples.asSequence().filter { it.steps > 0 }.map { it.timestamp / 60 }.distinct().count()
        return minutes.takeIf { it > 0 }?.times(60L)
    }

    private val walkingKinds = setOf(ActivityKind.WALKING, ActivityKind.INDOOR_WALKING,
        ActivityKind.OUTDOOR_WALKING, ActivityKind.RACE_WALKING)
}
