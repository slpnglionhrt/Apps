package com.example

import com.example.data.ActivityTracker
import com.example.data.DailyStepState
import com.example.data.TelemetryFormatters
import com.example.model.DistanceUnit
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityTrackerTest {

    @Test
    fun reconcileStepSample_handlesInitIncrementRebootAndMidnightRollover() {
        val empty = DailyStepState(null, null, null, 0L)

        // First reading establishes baseline so today starts at 0
        val (s1, steps1) = ActivityTracker.reconcileStepSample(empty, rawCounter = 12_000L, todayKey = "2026-12-23")
        assertEquals(0L, steps1)
        assertEquals(12_000L, s1.baselineCounter)

        // Same-day progression (+1,500 steps)
        val (s2, steps2) = ActivityTracker.reconcileStepSample(s1, rawCounter = 13_500L, todayKey = "2026-12-23")
        assertEquals(1_500L, steps2)
        assertEquals(13_500L, s2.lastCounter)

        // Mid-day reboot resets hardware counter below lastCounter; pre-reboot steps are preserved
        val (s3, steps3) = ActivityTracker.reconcileStepSample(s2, rawCounter = 250L, todayKey = "2026-12-23")
        assertEquals(1_750L, steps3)
        assertEquals(1_500L, s3.todayOffset)
        assertEquals(0L, s3.baselineCounter)

        // Continue walking after reboot (+250 more steps -> 2,000 total today)
        val (s4, steps4) = ActivityTracker.reconcileStepSample(s3, rawCounter = 500L, todayKey = "2026-12-23")
        assertEquals(2_000L, steps4)

        // Midnight rollover resets daily steps to 0 with new baseline
        val (s5, steps5) = ActivityTracker.reconcileStepSample(s4, rawCounter = 500L, todayKey = "2026-12-24")
        assertEquals(0L, steps5)
        assertEquals("2026-12-24", s5.dateKey)
        assertEquals(500L, s5.baselineCounter)
        assertEquals(0L, s5.todayOffset)
    }

    @Test
    fun caloriesDistanceAndFormatters_matchExpectedValues() {
        val steps = 6_420L
        val kcal = ActivityTracker.calculateCaloriesKcal(steps)
        val meters = ActivityTracker.calculateDistanceMeters(steps)

        assertEquals(257, kcal)
        assertEquals(4892.04, meters, 0.01)
        assertEquals("6,420", TelemetryFormatters.formatStepsCount(steps))
        assertEquals("257", TelemetryFormatters.formatCaloriesValue(kcal))
        assertEquals("3.04", TelemetryFormatters.formatDistanceValue(meters, DistanceUnit.MILES))
        assertEquals("4.89", TelemetryFormatters.formatDistanceValue(meters, DistanceUnit.KILOMETERS))
        assertEquals("3.04 mi", TelemetryFormatters.formatDistanceWithUnit(meters, DistanceUnit.MILES))
        assertEquals("4.89 km", TelemetryFormatters.formatDistanceWithUnit(meters, DistanceUnit.KILOMETERS))
    }

    @Test
    fun healthConnectCaloriesResolver_prefersActiveThenTotalAndClampsZero() {
        assertEquals(312, com.example.data.HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = 1850.0, activeCaloriesKcal = 312.4))
        assertEquals(1850, com.example.data.HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = 1850.2, activeCaloriesKcal = null))
        assertEquals(1420, com.example.data.HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = 1420.0, activeCaloriesKcal = 0.0))
        assertEquals(0, com.example.data.HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = null, activeCaloriesKcal = null))
    }
}
