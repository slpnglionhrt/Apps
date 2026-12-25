package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.model.ActivityTelemetry
import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ChargeSource
import com.example.model.ClockStyle
import com.example.model.DistanceUnit
import com.example.model.FitnessAccentStyle
import com.example.model.LocationTelemetry
import com.example.model.MemoryTelemetry
import com.example.model.SolarTelemetry
import com.example.model.SurfaceStyle
import com.example.model.SystemTelemetry
import com.example.model.TelemetryLine
import com.example.model.TelemetrySnapshot
import com.example.model.TextTone
import com.example.model.WidgetConfig
import com.example.widget.AuraHudWidgetProvider
import com.example.widget.WidgetDimensionProfile
import com.example.widget.WidgetUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WidgetRemoteViewsTest {

    private fun sampleSnapshot(): TelemetrySnapshot {
        val gb = 1024L * 1024L * 1024L
        return TelemetrySnapshot(
            location = LocationTelemetry(
                cityName = "Garden Grove",
                region = "CA, US",
                latitude = 33.7743,
                longitude = -117.9379,
                isLiveLocation = true,
                hasLocationPermission = true,
                updatedAtMillis = 1_700_000_000_000L
            ),
            solar = SolarTelemetry(
                sunriseMillis = 1_700_000_000_000L,
                sunsetMillis = 1_700_036_000_000L,
                solarNoonMillis = 1_700_018_000_000L,
                daylightDurationMinutes = 600,
                sunProgress = 0.5f,
                isDaytime = true
            ),
            alarm = AlarmTelemetry(
                isSet = false,
                triggerTimeMillis = null,
                formattedShort = "Not Set",
                relativeCountdown = null
            ),
            battery = BatteryTelemetry(
                percent = 78,
                tempCelsius = 35f,
                tempFahrenheit = 95f,
                voltageVolts = 4.2f,
                isCharging = true,
                isFull = false,
                chargeSource = ChargeSource.AC,
                currentNowMa = 4400,
                chargingWatts = 18.5,
                chargingSpeedLabel = "Fast",
                estimatedRemainingMillis = 28 * 60_000L,
                estimatedCompletionMillis = 1_700_001_680_000L,
                healthLabel = "Good",
                estimatedScreenTimeMillis = (6 * 60 + 15) * 60_000L,
                screenOnDrainMa = 550
            ),
            memory = MemoryTelemetry(
                totalBytes = 12L * gb,
                availableBytes = 6L * gb,
                usedBytes = 6L * gb,
                usedPercent = 0.5f,
                isLowMemory = false
            ),
            system = SystemTelemetry(
                uptimeMillis = 180_000L,
                storageTotalBytes = 473L * gb,
                storageAvailableBytes = 346L * gb,
                storageUsedBytes = 127L * gb
            )
        )
    }

    @Test
    fun allWidgetLayouts_inflateAndBindSilentNoOpBroadcastWithoutLaunchingApp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(context)
        val snapshot = sampleSnapshot()
        val config = WidgetConfig()

        val layouts = listOf(
            Triple(R.layout.widget_aurahud_compact, true, WidgetDimensionProfile(18f, 8f, 10.5f, 14f, 13f)),
            Triple(R.layout.widget_aurahud_wide, false, WidgetDimensionProfile(28f, 10f, 11.5f, 16f, 15f, useWeightedStatRows = true)),
            Triple(R.layout.widget_aurahud_standard, false, WidgetDimensionProfile(38f, 13f, 13.5f, 17f, 16f)),
            Triple(R.layout.widget_aurahud_expanded, false, WidgetDimensionProfile(46f, 16f, 15.5f, 19f, 18f))
        )

        for ((layoutRes, isCompact, profile) in layouts) {
            val remoteViews = WidgetUpdater.buildRemoteViews(
                context = context,
                layoutRes = layoutRes,
                snapshot = snapshot,
                config = config,
                profile = profile,
                isCompact = isCompact
            )
            val parent = FrameLayout(context)
            val inflated = remoteViews.apply(context, parent)
            assertNotNull("Inflated view should not be null for layout $layoutRes", inflated)

            val root = inflated.findViewById<android.view.View>(R.id.widget_root)
            val clock = inflated.findViewById<android.widget.TextClock>(R.id.widget_clock)
            val city = inflated.findViewById<TextView>(R.id.widget_city)
            val slots = WidgetUpdater.STAT_SLOT_IDS.map { inflated.findViewById<TextView>(it) }

            // Every view explicitly binds the silent no-op broadcast PendingIntent so tapping
            // overrides launcher defaults & stale listeners without launching any Activity.
            assertTrue("Root should bind no-op click handler", root.hasOnClickListeners())
            assertFalse("Root should disable tap sound effects", root.isSoundEffectsEnabled)
            for (slot in slots) {
                assertTrue("Slot should bind no-op click handler", slot.hasOnClickListeners())
                assertFalse("Slot should disable tap sound effects", slot.isSoundEffectsEnabled)
            }
            assertEquals("hh:mm", clock.format12Hour.toString())
            assertEquals("HH:mm", clock.format24Hour.toString())
            assertEquals("Garden Grove", city.text.toString())

            // Default order: Alarm -> Uptime -> Battery -> Charging detail -> Storage -> RAM
            assertEquals("Alarm Not Set", slots[0].text.toString())
            assertEquals("UT: 0d 00h 03m", slots[1].text.toString())
            assertEquals("⚡ Battery 78% (~6h 15m SoT) 95°F", slots[2].text.toString())
            assertTrue("Charging detail should follow Battery", slots[3].text.toString().startsWith("18.5W Fast"))
            assertEquals("SD: 346.0GB free / 473.0GB", slots[4].text.toString())
            val expectedRam = if (isCompact) "Mem: 6.0G used / 6.0G free" else "RAM: 6.0/12.0GB (6.0GB free)"
            assertEquals(expectedRam, slots[5].text.toString())

            // Reapply cleanly (simulates in-place AppWidgetHostView update)
            remoteViews.reapply(context, inflated)
            assertNull("No Activity should ever be launched", shadowApp.nextStartedActivity)
        }

        // Verify the no-op broadcast PendingIntent targets AuraHudWidgetProvider as a Broadcast (not Activity)
        val noOpPi = WidgetUpdater.buildNoOpPendingIntent(context)
        val shadowPi = Shadows.shadowOf(noOpPi)
        assertTrue("No-op PendingIntent must be a broadcast", shadowPi.isBroadcastIntent)
        assertFalse("No-op PendingIntent must never be an activity", shadowPi.isActivityIntent)
        assertEquals(AuraHudWidgetProvider.ACTION_WIDGET_NOOP, shadowPi.savedIntent.action)

        // Verify receiving ACTION_WIDGET_NOOP is a complete no-op and launches nothing
        val provider = AuraHudWidgetProvider()
        provider.onReceive(context, Intent(context, AuraHudWidgetProvider::class.java).apply {
            action = AuraHudWidgetProvider.ACTION_WIDGET_NOOP
        })
        assertNull("Receiving NOOP must never start an Activity", shadowApp.nextStartedActivity)
    }

    @Test
    fun customTelemetryOrder_rendersLinesInExactUserOrderWithChargingUnderBattery() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val snapshot = sampleSnapshot()
        val customOrder = listOf(
            TelemetryLine.MEMORY,
            TelemetryLine.BATTERY,
            TelemetryLine.STORAGE,
            TelemetryLine.ALARM,
            TelemetryLine.UPTIME
        )
        val config = WidgetConfig(
            clockStyle = ClockStyle.STANDARD_COLON,
            telemetryOrder = customOrder
        )

        val remoteViews = WidgetUpdater.buildRemoteViews(
            context = context,
            layoutRes = R.layout.widget_aurahud_expanded,
            snapshot = snapshot,
            config = config,
            profile = WidgetDimensionProfile(46f, 16f, 15.5f, 19f, 18f),
            isCompact = false
        )
        val inflated = remoteViews.apply(context, FrameLayout(context))
        val slots = WidgetUpdater.STAT_SLOT_IDS.map { inflated.findViewById<TextView>(it) }

        assertEquals("RAM: 6.0/12.0GB (6.0GB free)", slots[0].text.toString())
        assertEquals("⚡ Battery 78% (~6h 15m SoT) 95°F", slots[1].text.toString())
        assertTrue("Charging detail must stay directly beneath Battery", slots[2].text.toString().startsWith("18.5W Fast"))
        assertEquals("SD: 346.0GB free / 473.0GB", slots[3].text.toString())
        assertEquals("Alarm Not Set", slots[4].text.toString())
        assertEquals("UT: 0d 00h 03m", slots[5].text.toString())
    }

    @Test
    fun fitness3x1Widget_inflatesMetricsRespectsUnitsAndBindsSilentNoOp() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(context)
        val activity = ActivityTelemetry(
            stepsToday = 6_420L,
            caloriesKcal = 257,
            distanceMeters = 4_892.04,
            hasPermission = true,
            hasStepSensor = true
        )

        val milesViews = WidgetUpdater.buildFitnessRemoteViews(
            context = context,
            activity = activity,
            config = WidgetConfig(distanceUnit = DistanceUnit.MILES)
        )
        val inflated = milesViews.apply(context, FrameLayout(context))
        val root = inflated.findViewById<android.view.View>(R.id.fitness_widget_root)
        val stepsVal = inflated.findViewById<TextView>(R.id.fitness_steps_value)
        val calVal = inflated.findViewById<TextView>(R.id.fitness_calories_value)
        val distVal = inflated.findViewById<TextView>(R.id.fitness_distance_value)
        val distLabel = inflated.findViewById<TextView>(R.id.fitness_distance_label)

        assertTrue("Fitness root should bind no-op click handler", root.hasOnClickListeners())
        assertFalse("Fitness root should disable tap sound effects", root.isSoundEffectsEnabled)
        assertEquals("6,420", stepsVal.text.toString())
        assertEquals("257", calVal.text.toString())
        assertEquals("3.04", distVal.text.toString())
        assertEquals("MI", distLabel.text.toString())

        // Reapply with Kilometers unit
        val kmViews = WidgetUpdater.buildFitnessRemoteViews(
            context = context,
            activity = activity,
            config = WidgetConfig(distanceUnit = DistanceUnit.KILOMETERS)
        )
        kmViews.reapply(context, inflated)
        assertEquals("4.89", distVal.text.toString())
        assertEquals("KM", distLabel.text.toString())

        // Reapply when permission is not yet granted
        val noPermViews = WidgetUpdater.buildFitnessRemoteViews(
            context = context,
            activity = activity.copy(hasPermission = false),
            config = WidgetConfig()
        )
        noPermViews.reapply(context, inflated)
        assertEquals("--", stepsVal.text.toString())
        assertEquals("--", calVal.text.toString())
        assertEquals("--", distVal.text.toString())
        assertNull("Fitness widget must never launch an Activity", shadowApp.nextStartedActivity)

        // Independent appearance: primary HUD is Transparent + Pure White,
        // while 3x1 Activity widget uses Light Frost + Ink Dark + Sunset accents.
        val independentConfig = WidgetConfig(
            surfaceStyle = SurfaceStyle.TRANSPARENT,
            textTone = TextTone.PURE_WHITE,
            fitnessSurfaceStyle = SurfaceStyle.LIGHT_GLASS,
            fitnessTextTone = TextTone.INK_DARK,
            fitnessAccentStyle = FitnessAccentStyle.SUNSET
        )
        val styledFitnessViews = WidgetUpdater.buildFitnessRemoteViews(
            context = context,
            activity = activity,
            config = independentConfig
        )
        val styledInflated = styledFitnessViews.apply(context, FrameLayout(context))
        val styledSteps = styledInflated.findViewById<TextView>(R.id.fitness_steps_value)
        assertEquals(android.graphics.Color.parseColor("#FF14211D"), styledSteps.currentTextColor)
        assertEquals(R.drawable.widget_bg_light_frosted, WidgetUpdater.surfaceBackgroundRes(independentConfig.fitnessSurfaceStyle))
        assertEquals(R.drawable.widget_bg_transparent, WidgetUpdater.surfaceBackgroundRes(independentConfig.surfaceStyle))
    }

    @Test
    fun fitness3x1Widget_switchingAllMetricIconAccentsPreservesHealthConnectValues() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val syncedActivity = ActivityTelemetry(
            stepsToday = 9_876L,
            caloriesKcal = 542,
            distanceMeters = 7_520.0,
            hasPermission = true,
            hasAllHealthPermissions = true,
            hasBackgroundPermission = true,
            supportsBackgroundRead = true,
            hasStepSensor = true
        )

        var inflated: android.view.View? = null
        for (tone in TextTone.entries) {
            for (accent in FitnessAccentStyle.entries) {
                val cfg = WidgetConfig(
                    fitnessTextTone = tone,
                    fitnessAccentStyle = accent,
                    distanceUnit = DistanceUnit.MILES
                )
                val views = WidgetUpdater.buildFitnessRemoteViews(context, syncedActivity, cfg)
                if (inflated == null) {
                    inflated = views.apply(context, FrameLayout(context))
                } else {
                    views.reapply(context, inflated)
                }

                val stepsText = inflated.findViewById<TextView>(R.id.fitness_steps_value).text.toString()
                val calText = inflated.findViewById<TextView>(R.id.fitness_calories_value).text.toString()
                val distText = inflated.findViewById<TextView>(R.id.fitness_distance_value).text.toString()
                val stepsIcon = inflated.findViewById<android.widget.ImageView>(R.id.fitness_steps_icon)
                val calIcon = inflated.findViewById<android.widget.ImageView>(R.id.fitness_calories_icon)
                val distIcon = inflated.findViewById<android.widget.ImageView>(R.id.fitness_distance_icon)

                assertEquals("Steps must never reset when changing accent $accent / tone $tone", "9,876", stepsText)
                assertEquals("Calories must never reset when changing accent $accent / tone $tone", "542", calText)
                assertEquals("Distance must never reset when changing accent $accent / tone $tone", "4.67", distText)
                assertNotNull("Steps icon should have colorFilter for $accent", stepsIcon.colorFilter)
                assertNotNull("Calories icon should have colorFilter for $accent", calIcon.colorFilter)
                assertNotNull("Distance icon should have colorFilter for $accent", distIcon.colorFilter)
            }
        }
    }
}
