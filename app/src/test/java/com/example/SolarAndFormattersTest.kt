package com.example

import com.example.data.SolarCalculator
import com.example.data.TelemetryFormatters
import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ChargeSource
import com.example.model.ClockStyle
import com.example.model.MemoryTelemetry
import com.example.model.MemoryUnit
import com.example.model.TempUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SolarAndFormattersTest {

    @Test
    fun solarCalculator_gardenGroveWinterSolstice_matchesExpectedTimes() {
        val tz = TimeZone.getTimeZone("America/Los_Angeles")
        val cal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 21, 15, 56, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val solar = SolarCalculator.calculate(
            latitude = 33.7743,
            longitude = -117.9379,
            nowMillis = cal.timeInMillis,
            timeZone = tz
        )

        assertNotNull(solar.sunriseMillis)
        assertNotNull(solar.sunsetMillis)
        assertTrue(solar.isDaytime)

        val sunriseCal = Calendar.getInstance(tz).apply { timeInMillis = solar.sunriseMillis!! }
        val sunsetCal = Calendar.getInstance(tz).apply { timeInMillis = solar.sunsetMillis!! }

        // Garden Grove Dec 21: Sunrise ~6:51-6:55 AM, Sunset ~4:46-4:50 PM
        assertEquals(6, sunriseCal.get(Calendar.HOUR_OF_DAY))
        assertTrue("Sunrise minute=${sunriseCal.get(Calendar.MINUTE)}", sunriseCal.get(Calendar.MINUTE) in 48..57)
        assertEquals(16, sunsetCal.get(Calendar.HOUR_OF_DAY))
        assertTrue("Sunset minute=${sunsetCal.get(Calendar.MINUTE)}", sunsetCal.get(Calendar.MINUTE) in 44..52)
    }

    @Test
    fun formatChargingDetails_whenCharging_showsWattsAndEta() {
        val tz = TimeZone.getTimeZone("UTC")
        val completion = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 21, 16, 24, 0)
        }.timeInMillis

        val battery = BatteryTelemetry(
            percent = 78,
            tempCelsius = 35.0f,
            tempFahrenheit = 95.0f,
            voltageVolts = 4.2f,
            isCharging = true,
            isFull = false,
            chargeSource = ChargeSource.AC,
            currentNowMa = 4400,
            chargingWatts = 18.5,
            chargingSpeedLabel = "Fast",
            estimatedRemainingMillis = 28 * 60_000L,
            estimatedCompletionMillis = completion,
            healthLabel = "Good"
        )

        val detail = TelemetryFormatters.formatChargingDetails(battery, use24h = true, timeZone = tz)
        assertEquals("18.5W Fast · Full ~28m (16:24)", detail)
        assertEquals("⚡ Battery 78% 95°F", TelemetryFormatters.formatBatteryHeadline(battery, TempUnit.FAHRENHEIT))
    }

    @Test
    fun formatChargingDetails_whenDischarging_returnsNull() {
        val battery = BatteryTelemetry(
            percent = 78,
            tempCelsius = 35.0f,
            tempFahrenheit = 95.0f,
            voltageVolts = 4.0f,
            isCharging = false,
            isFull = false,
            chargeSource = ChargeSource.NONE,
            currentNowMa = null,
            chargingWatts = null,
            chargingSpeedLabel = "Discharging",
            estimatedRemainingMillis = null,
            estimatedCompletionMillis = null,
            healthLabel = "Good"
        )
        assertNull(TelemetryFormatters.formatChargingDetails(battery))
        assertEquals("Battery 78% 35.0°C", TelemetryFormatters.formatBatteryHeadline(battery, TempUnit.CELSIUS))
    }

    @Test
    fun formatMemoryAndAlarm_formatsUsedAvailableAndAlarmStates() {
        val gb = 1024L * 1024L * 1024L
        val memory = MemoryTelemetry(
            totalBytes = 12L * gb,
            availableBytes = 6L * gb,
            usedBytes = 6L * gb,
            usedPercent = 0.5f,
            isLowMemory = false
        )
        assertEquals("RAM: 6.0/12.0GB (6.0GB free)", TelemetryFormatters.formatMemoryLine(memory, MemoryUnit.GB))
        assertEquals("RAM: 6144MB used · 6144MB free", TelemetryFormatters.formatMemoryLine(memory, MemoryUnit.MB))

        val noAlarm = AlarmTelemetry(false, null, "Not Set", null)
        assertEquals("Alarm Not Set", TelemetryFormatters.formatAlarmLine(noAlarm))

        val setAlarm = AlarmTelemetry(true, 1000L, "Tue 6:30 AM", "in 7h 10m")
        assertEquals("Alarm: Tue 6:30 AM", TelemetryFormatters.formatAlarmLine(setAlarm))

        val tz = TimeZone.getTimeZone("UTC")
        val t = Calendar.getInstance(tz).apply { set(2026, Calendar.DECEMBER, 21, 15, 56, 0) }.timeInMillis
        assertEquals("0356", TelemetryFormatters.formatClock(t, ClockStyle.MINIMAL_NO_COLON, tz))
        assertEquals("15:56", TelemetryFormatters.formatClock(t, ClockStyle.STANDARD_24H, tz))
    }
}
