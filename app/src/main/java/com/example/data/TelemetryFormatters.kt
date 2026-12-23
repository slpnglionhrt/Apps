package com.example.data

import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ClockStyle
import com.example.model.DistanceUnit
import com.example.model.MemoryTelemetry
import com.example.model.MemoryUnit
import com.example.model.SolarTelemetry
import com.example.model.SystemTelemetry
import com.example.model.TempUnit
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object TelemetryFormatters {

    fun formatClock(nowMillis: Long, style: ClockStyle, timeZone: TimeZone = TimeZone.getDefault()): String {
        val pattern = when (style) {
            ClockStyle.STANDARD_COLON -> "hh:mm"
            ClockStyle.STANDARD_12H -> "h:mm"
            ClockStyle.STANDARD_24H -> "HH:mm"
            ClockStyle.COMPACT_NO_COLON -> "hhmm"
            ClockStyle.HIDDEN -> return ""
        }
        return SimpleDateFormat(pattern, Locale.getDefault()).apply {
            this.timeZone = timeZone
        }.format(Date(nowMillis))
    }

    fun formatSolarTime(epochMillis: Long?, use24h: Boolean = false, timeZone: TimeZone = TimeZone.getDefault()): String {
        if (epochMillis == null) return "--:--"
        val roundedMillis = roundToNearestMinute(epochMillis)
        val pattern = if (use24h) "HH:mm" else "h:mm"
        return SimpleDateFormat(pattern, Locale.getDefault()).apply {
            this.timeZone = timeZone
        }.format(Date(roundedMillis))
    }

    fun formatSolarTimeWithAmPm(epochMillis: Long?, use24h: Boolean = false, timeZone: TimeZone = TimeZone.getDefault()): String {
        if (epochMillis == null) return "--:--"
        val roundedMillis = roundToNearestMinute(epochMillis)
        val pattern = if (use24h) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).apply {
            this.timeZone = timeZone
        }.format(Date(roundedMillis))
    }

    private fun roundToNearestMinute(epochMillis: Long): Long {
        return kotlin.math.floor((epochMillis + 30_000.0) / 60_000.0).toLong() * 60_000L
    }

    fun formatDaylightDuration(minutes: Int?): String {
        if (minutes == null || minutes <= 0) return "--"
        val h = minutes / 60
        val m = minutes % 60
        return "${h}h ${m}m"
    }

    fun formatTemperature(battery: BatteryTelemetry, unit: TempUnit): String {
        return when (unit) {
            TempUnit.FAHRENHEIT -> "${battery.tempFahrenheit.roundToInt()}°F"
            TempUnit.CELSIUS -> String.format(Locale.US, "%.1f°C", battery.tempCelsius)
        }
    }

    fun formatScreenTime(screenTimeMillis: Long?): String? {
        if (screenTimeMillis == null || screenTimeMillis <= 0L) return null
        val totalMinutes = ((screenTimeMillis + 30_000L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "~${hours}h ${mins}m"
            hours > 0 -> "~${hours}h"
            else -> "~${mins}m"
        }
    }

    fun formatBatteryHeadline(battery: BatteryTelemetry, unit: TempUnit): String {
        val tempStr = formatTemperature(battery, unit)
        val prefix = if (battery.isCharging) "⚡ " else ""
        val screenTimePart = formatScreenTime(battery.estimatedScreenTimeMillis)?.let { " ($it SoT)" } ?: ""
        return "${prefix}Battery ${battery.percent}%$screenTimePart $tempStr"
    }

    fun formatChargingDetails(
        battery: BatteryTelemetry,
        use24h: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String? {
        if (!battery.isCharging) return null
        if (battery.isFull || battery.percent >= 100) {
            return "Fully Charged (${battery.chargeSource.label})"
        }
        val speedPart = when {
            battery.chargingWatts != null && battery.chargingWatts >= 0.5 ->
                String.format(Locale.US, "%.1fW %s", battery.chargingWatts, battery.chargingSpeedLabel)
            battery.currentNowMa != null && battery.currentNowMa > 0 ->
                "${battery.currentNowMa}mA ${battery.chargingSpeedLabel}"
            else -> "${battery.chargeSource.label} Charging"
        }
        val etaPart = formatChargeEta(battery.estimatedRemainingMillis, battery.estimatedCompletionMillis, use24h, timeZone)
        return "$speedPart · $etaPart"
    }

    fun formatChargeEta(
        remainingMillis: Long?,
        completionMillis: Long?,
        use24h: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (remainingMillis == null || remainingMillis <= 0L) return "Estimating…"
        val totalMinutes = ((remainingMillis + 30_000L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        val durText = when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
        val doneClock = completionMillis?.let {
            val pat = if (use24h) "HH:mm" else "h:mm a"
            SimpleDateFormat(pat, Locale.getDefault()).apply {
                this.timeZone = timeZone
            }.format(Date(it))
        }
        return if (doneClock != null) "Full ~$durText ($doneClock)" else "Full ~$durText"
    }

    fun formatMemoryLine(memory: MemoryTelemetry, unit: MemoryUnit): String {
        return when (unit) {
            MemoryUnit.GB -> {
                val usedGb = bytesToGb(memory.usedBytes)
                val availGb = bytesToGb(memory.availableBytes)
                val totalGb = bytesToGb(memory.totalBytes)
                String.format(Locale.US, "RAM: %.1f/%.1fGB (%.1fGB free)", usedGb, totalGb, availGb)
            }
            MemoryUnit.MB -> {
                val usedMb = bytesToMb(memory.usedBytes)
                val availMb = bytesToMb(memory.availableBytes)
                "RAM: ${usedMb}MB used · ${availMb}MB free"
            }
        }
    }

    fun formatMemoryCompact(memory: MemoryTelemetry, unit: MemoryUnit): String {
        return when (unit) {
            MemoryUnit.GB -> {
                val usedGb = bytesToGb(memory.usedBytes)
                val availGb = bytesToGb(memory.availableBytes)
                String.format(Locale.US, "Mem: %.1fG used / %.1fG free", usedGb, availGb)
            }
            MemoryUnit.MB -> {
                val usedMb = bytesToMb(memory.usedBytes)
                val availMb = bytesToMb(memory.availableBytes)
                "Mem: ${usedMb}MB / ${availMb}MB free"
            }
        }
    }

    fun formatUptime(uptimeMillis: Long): String {
        val totalMinutes = (uptimeMillis / 60_000L).coerceAtLeast(0L)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return String.format(Locale.US, "%dd %02dh %02dm", days, hours, minutes)
    }

    fun formatUptimeLine(system: SystemTelemetry): String {
        return "UT: ${formatUptime(system.uptimeMillis)}"
    }

    fun formatStorageLine(system: SystemTelemetry): String {
        val availGb = bytesToGb(system.storageAvailableBytes)
        val totalGb = bytesToGb(system.storageTotalBytes)
        return String.format(Locale.US, "SD: %.1fGB free / %.1fGB", availGb, totalGb)
    }

    fun formatUptimeAndStorage(system: SystemTelemetry): String {
        return "${formatUptimeLine(system)} · ${formatStorageLine(system)}"
    }

    fun formatAlarmLine(alarm: AlarmTelemetry): String {
        return if (alarm.isSet) {
            "Alarm: ${alarm.formattedShort}"
        } else {
            "Alarm Not Set"
        }
    }

    fun formatRelativeCountdown(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): String? {
        val diff = targetMillis - nowMillis
        if (diff <= 0L) return "Now"
        val totalMinutes = (diff + 30_000L) / 60_000L
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60
        return when {
            days > 0 -> "in ${days}d ${hours}h"
            hours > 0 -> "in ${hours}h ${mins}m"
            else -> "in ${mins}m"
        }
    }

    fun formatSolarSummary(solar: SolarTelemetry, use24h: Boolean = false): Pair<String, String> {
        return when {
            solar.isPolarDay -> "24h Sun" to "No Sunset"
            solar.isPolarNight -> "No Sunrise" to "Polar Night"
            else -> "Sunrise ${formatSolarTime(solar.sunriseMillis, use24h)}" to
                "Sunset ${formatSolarTime(solar.sunsetMillis, use24h)}"
        }
    }

    fun bytesToGb(bytes: Long): Double = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    fun bytesToMb(bytes: Long): Long = (bytes / (1024L * 1024L)).coerceAtLeast(0L)

    fun formatStepsCount(steps: Long): String {
        return NumberFormat.getIntegerInstance(Locale.US).format(steps.coerceAtLeast(0L))
    }

    fun formatCaloriesValue(kcal: Int): String {
        return NumberFormat.getIntegerInstance(Locale.US).format(kcal.coerceAtLeast(0))
    }

    fun metersToUnit(distanceMeters: Double, unit: DistanceUnit): Double {
        val safeMeters = distanceMeters.coerceAtLeast(0.0)
        return when (unit) {
            DistanceUnit.MILES -> safeMeters / 1609.344
            DistanceUnit.KILOMETERS -> safeMeters / 1000.0
        }
    }

    fun formatDistanceValue(distanceMeters: Double, unit: DistanceUnit): String {
        val value = metersToUnit(distanceMeters, unit)
        return if (value >= 100.0) {
            String.format(Locale.US, "%.1f", value)
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    fun formatDistanceWithUnit(distanceMeters: Double, unit: DistanceUnit): String {
        val unitText = if (unit == DistanceUnit.MILES) "mi" else "km"
        return "${formatDistanceValue(distanceMeters, unit)} $unitText"
    }
}
