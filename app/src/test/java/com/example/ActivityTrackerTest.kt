package com.example

import com.example.data.ActivityTracker
import com.example.data.CachedHealthActivity
import com.example.data.DailyStepState
import com.example.data.HealthConnectReader
import com.example.data.TelemetryFormatters
import com.example.model.ActivityDataSource
import com.example.model.ActivityTelemetry
import com.example.model.DistanceUnit
import com.example.model.HealthConnectStatus
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        assertEquals(312, HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = 1850.0, activeCaloriesKcal = 312.4))
        assertEquals(1850, HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = 1850.2, activeCaloriesKcal = null))
        assertEquals(1420, HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = 1420.0, activeCaloriesKcal = 0.0))
        assertEquals(0, HealthConnectReader.resolveCaloriesKcal(totalCaloriesKcal = null, activeCaloriesKcal = null))
    }

    @Test
    fun healthConnectTransientError_preservesTodaySyncedTotalsInsteadOfResetting() {
        val memSynced = ActivityTelemetry(
            stepsToday = 8_240L,
            caloriesKcal = 412,
            distanceMeters = 6_250.0,
            hasPermission = true,
            hasAllHealthPermissions = true,
            hasBackgroundPermission = true,
            supportsBackgroundRead = true,
            hasStepSensor = true,
            dataSource = ActivityDataSource.HEALTH_CONNECT,
            healthConnectStatus = HealthConnectStatus.AVAILABLE
        )
        val fromMem = HealthConnectReader.preserveFallbackOnTransientError(
            memForToday = memSynced,
            cachedForToday = null,
            hasSensor = true
        )
        assertTrue(fromMem.hasPermission)
        assertEquals(8_240L, fromMem.stepsToday)
        assertEquals(412, fromMem.caloriesKcal)
        assertEquals(6_250.0, fromMem.distanceMeters, 0.01)

        val diskCached = CachedHealthActivity(
            dateKey = "2026-12-24",
            stepsToday = 5_110L,
            caloriesKcal = 280,
            distanceMeters = 3_900.0,
            updatedAtMillis = 1_798_140_000_000L
        )
        val fromDisk = HealthConnectReader.preserveFallbackOnTransientError(
            memForToday = null,
            cachedForToday = diskCached,
            hasSensor = true
        )
        assertTrue(fromDisk.hasPermission)
        assertEquals(5_110L, fromDisk.stepsToday)
        assertEquals(280, fromDisk.caloriesKcal)
        assertEquals(3_900.0, fromDisk.distanceMeters, 0.01)

        val noCache = HealthConnectReader.preserveFallbackOnTransientError(
            memForToday = null,
            cachedForToday = null,
            hasSensor = false
        )
        assertFalse(noCache.hasPermission)
        assertEquals(0L, noCache.stepsToday)
    }

    @Test
    fun startOfDayInstantApi26_computesExactMidnightAcrossTimezones() {
        val sampleUtc = Instant.parse("2026-12-24T18:45:30Z").toEpochMilli()

        val utcMidnight = HealthConnectReader.startOfDayInstantApi26(sampleUtc, ZoneId.of("UTC"))
        assertEquals(Instant.parse("2026-12-24T00:00:00Z"), utcMidnight)

        val laMidnight = HealthConnectReader.startOfDayInstantApi26(sampleUtc, ZoneId.of("America/Los_Angeles"))
        assertEquals(Instant.parse("2026-12-24T08:00:00Z"), laMidnight)

        val tokyoMidnight = HealthConnectReader.startOfDayInstantApi26(sampleUtc, ZoneId.of("Asia/Tokyo"))
        assertEquals(Instant.parse("2026-12-24T15:00:00Z"), tokyoMidnight)
    }
}
