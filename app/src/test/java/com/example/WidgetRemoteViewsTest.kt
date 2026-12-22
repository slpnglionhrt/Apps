package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ChargeSource
import com.example.model.LocationTelemetry
import com.example.model.MemoryTelemetry
import com.example.model.SolarTelemetry
import com.example.model.SystemTelemetry
import com.example.model.TelemetrySnapshot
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
                healthLabel = "Good"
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
            val city = inflated.findViewById<TextView>(R.id.widget_city)
            val alarm = inflated.findViewById<TextView>(R.id.widget_alarm)
            val battery = inflated.findViewById<TextView>(R.id.widget_battery)
            val storage = inflated.findViewById<TextView>(R.id.widget_storage)
            val uptime = inflated.findViewById<TextView>(R.id.widget_uptime)

            // Every view explicitly binds the silent no-op broadcast PendingIntent so tapping
            // overrides launcher defaults & stale listeners without launching any Activity.
            assertTrue("Root should bind no-op click handler", root.hasOnClickListeners())
            assertTrue("Alarm should bind no-op click handler", alarm.hasOnClickListeners())
            assertTrue("Storage should bind no-op click handler", storage.hasOnClickListeners())
            assertTrue("Uptime should bind no-op click handler", uptime.hasOnClickListeners())
            assertFalse("Root should disable tap sound effects", root.isSoundEffectsEnabled)
            assertFalse("Alarm should disable tap sound effects", alarm.isSoundEffectsEnabled)
            assertFalse("Storage should disable tap sound effects", storage.isSoundEffectsEnabled)
            assertFalse("Uptime should disable tap sound effects", uptime.isSoundEffectsEnabled)
            assertEquals("Garden Grove", city.text.toString())
            assertEquals("Alarm Not Set", alarm.text.toString())
            assertEquals("⚡ Battery 78% 95°F", battery.text.toString())
            assertEquals("SD: 346.0GB free / 473.0GB", storage.text.toString())
            assertEquals("UT: 0d 00h 03m", uptime.text.toString())

            val telemetryContainer = alarm.parent as android.view.ViewGroup
            val memory = inflated.findViewById<TextView>(R.id.widget_memory)
            assertEquals(
                "Uptime should appear immediately after Alarm in layout $layoutRes",
                telemetryContainer.indexOfChild(alarm) + 1,
                telemetryContainer.indexOfChild(uptime)
            )
            assertEquals(
                "RAM should appear at the bottom of the telemetry layout $layoutRes",
                telemetryContainer.childCount - 1,
                telemetryContainer.indexOfChild(memory)
            )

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
}
