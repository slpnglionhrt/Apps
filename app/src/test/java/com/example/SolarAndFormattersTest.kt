package com.example

import com.example.data.SolarCalculator
import com.example.data.TelemetryFormatters
import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ChargeSource
import com.example.model.ClockStyle
import com.example.model.MemoryTelemetry
import com.example.model.MemoryUnit
import com.example.model.TelemetryLine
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
    fun solarCalculator_gardenGroveWinterSolstice_matchesNoaaTimes() {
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

        // Official NOAA Garden Grove Dec 21, 2026: Sunrise 6:53 AM PST, Sunset 4:47 PM PST
        val sunriseFormatted = TelemetryFormatters.formatSolarTime(solar.sunriseMillis, use24h = false, timeZone = tz)
        val sunsetFormatted = TelemetryFormatters.formatSolarTime(solar.sunsetMillis, use24h = false, timeZone = tz)
        assertTrue("Expected ~6:53-6:54, got $sunriseFormatted", sunriseFormatted in setOf("6:53", "6:54"))
        assertTrue("Expected ~4:46-4:47, got $sunsetFormatted", sunsetFormatted in setOf("4:46", "4:47"))
    }

    @Test
    fun solarCalculator_gardenGroveSummerSolsticeAndDstTransition_matchesNoaaTimes() {
        val tz = TimeZone.getTimeZone("America/Los_Angeles")

        // Summer solstice: June 21, 2026 (PDT) -> NOAA Sunrise ~5:41-5:42 AM, Sunset ~8:05-8:06 PM
        val summerCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.JUNE, 21, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val summerSolar = SolarCalculator.calculate(33.7743, -117.9379, summerCal.timeInMillis, tz)
        val summerRise = TelemetryFormatters.formatSolarTime(summerSolar.sunriseMillis, use24h = false, timeZone = tz)
        val summerSet = TelemetryFormatters.formatSolarTime(summerSolar.sunsetMillis, use24h = false, timeZone = tz)
        assertTrue("Expected ~5:41-5:42, got $summerRise", summerRise in setOf("5:41", "5:42"))
        assertTrue("Expected ~8:05-8:06, got $summerSet", summerSet in setOf("8:05", "8:06"))

        // Spring DST change day: March 8, 2026 -> must NOT shift by 1 hour (NOAA Sunrise 7:11 AM PDT, Sunset 6:54 PM PDT)
        val dstCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.MARCH, 8, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dstSolar = SolarCalculator.calculate(33.7743, -117.9379, dstCal.timeInMillis, tz)
        val dstRise = TelemetryFormatters.formatSolarTime(dstSolar.sunriseMillis, use24h = false, timeZone = tz)
        val dstSet = TelemetryFormatters.formatSolarTime(dstSolar.sunsetMillis, use24h = false, timeZone = tz)
        assertTrue("Expected ~7:11-7:12, got $dstRise", dstRise in setOf("7:11", "7:12"))
        assertTrue("Expected ~6:53-6:54, got $dstSet", dstSet in setOf("6:53", "6:54"))
    }

    @Test
    fun formatSolarTime_roundsToNearestMinute() {
        val tz = TimeZone.getTimeZone("UTC")
        val t45s = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 21, 6, 53, 45)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val t15s = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 21, 6, 53, 15)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("6:54", TelemetryFormatters.formatSolarTime(t45s, use24h = false, timeZone = tz))
        assertEquals("6:53", TelemetryFormatters.formatSolarTime(t15s, use24h = false, timeZone = tz))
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
            healthLabel = "Good",
            estimatedScreenTimeMillis = (6 * 60 + 15) * 60_000L,
            screenOnDrainMa = 550
        )

        val detail = TelemetryFormatters.formatChargingDetails(battery, use24h = true, timeZone = tz)
        assertEquals("18.5W Fast · Full ~28m (16:24)", detail)
        assertEquals("⚡ Battery 78% (~6h 15m SoT) 95°F", TelemetryFormatters.formatBatteryHeadline(battery, TempUnit.FAHRENHEIT))
        assertEquals("~6h 15m", TelemetryFormatters.formatScreenTime((6 * 60 + 15) * 60_000L))
        assertEquals("~45m", TelemetryFormatters.formatScreenTime(45 * 60_000L))
        assertEquals("~3h", TelemetryFormatters.formatScreenTime(3 * 60 * 60_000L))
        assertNull(TelemetryFormatters.formatScreenTime(null))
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
            healthLabel = "Good",
            estimatedScreenTimeMillis = (5 * 60 + 40) * 60_000L
        )
        assertNull(TelemetryFormatters.formatChargingDetails(battery))
        assertEquals("Battery 78% (~5h 40m SoT) 35.0°C", TelemetryFormatters.formatBatteryHeadline(battery, TempUnit.CELSIUS))
        assertEquals("Battery 78% 35.0°C", TelemetryFormatters.formatBatteryHeadline(battery.copy(estimatedScreenTimeMillis = null), TempUnit.CELSIUS))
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
        assertEquals("03:56", TelemetryFormatters.formatClock(t, ClockStyle.STANDARD_COLON, tz))
        assertEquals("3:56", TelemetryFormatters.formatClock(t, ClockStyle.STANDARD_12H, tz))
        assertEquals("15:56", TelemetryFormatters.formatClock(t, ClockStyle.STANDARD_24H, tz))
        assertEquals("0356", TelemetryFormatters.formatClock(t, ClockStyle.COMPACT_NO_COLON, tz))
    }

    @Test
    fun telemetryLineOrder_roundTripsAndNormalizesMissingEntries() {
        val custom = listOf(
            TelemetryLine.MEMORY,
            TelemetryLine.STORAGE,
            TelemetryLine.BATTERY,
            TelemetryLine.ALARM,
            TelemetryLine.UPTIME
        )
        val encoded = TelemetryLine.toStorageString(custom)
        assertEquals(custom, TelemetryLine.fromStorageString(encoded))

        val partial = TelemetryLine.fromStorageString("MEMORY,UNKNOWN,BATTERY,MEMORY")
        assertEquals(
            listOf(
                TelemetryLine.MEMORY,
                TelemetryLine.BATTERY,
                TelemetryLine.ALARM,
                TelemetryLine.UPTIME,
                TelemetryLine.STORAGE
            ),
            partial
        )
    }
}
