package nodomain.freeyourgadget.gadgetbridge.activities.fitness

import nodomain.freeyourgadget.gadgetbridge.widgets.DashboardQuery
import nodomain.freeyourgadget.gadgetbridge.entities.XiaomiActivitySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FitnessCalculationsTest {
    @Test
    fun selectedDayDoesNotIncludeThePreviousOrFollowingDay() {
        val day = LocalDate.of(2026, 12, 20)
        val zone = ZoneId.systemDefault()
        val query = DashboardQuery.forDay(day)
        assertEquals(day.atStartOfDay(zone).toEpochSecond(), query.timeFrom.toLong())
        assertEquals(day.plusDays(1).atStartOfDay(zone).toEpochSecond() - 1, query.timeTo.toLong())
        val yesterday = DashboardQuery.forDay(day.minusDays(1))
        assertEquals(yesterday.timeTo + 1, query.timeFrom)
    }

    @Test
    fun speedAndPaceUseOnlyThePairedWalkingDistanceAndDuration() {
        assertEquals(4.0, FitnessData.walkingSpeed(2000.0, 1800)!!, 0.001)
        assertEquals(15.0, FitnessData.walkingPace(2000.0, 1800)!!, 0.001)
        assertNull(FitnessData.walkingSpeed(2000.0, 0))
        assertNull(FitnessData.walkingPace(0.0, 1800))
    }

    @Test
    fun activeTimeCountsStepMinutesOnceAndIgnoresInactiveMinutes() {
        fun sample(timestamp: Int, steps: Int) = XiaomiActivitySample().apply {
            this.timestamp = timestamp
            this.steps = steps
        }
        val active = listOf(sample(60, 10), sample(89, 3), sample(120, 0), sample(180, 7))
        assertEquals(120L, FitnessBandData.stepActiveSeconds(active))
        assertNull(FitnessBandData.stepActiveSeconds(listOf(sample(120, 0), sample(180, -1))))
    }
}
