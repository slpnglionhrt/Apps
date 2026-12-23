package com.example.model

enum class ClockStyle(val label: String, val example: String) {
    STANDARD_COLON("Minimal", "03:56"),
    STANDARD_12H("12-Hour", "3:56"),
    STANDARD_24H("24-Hour", "15:56"),
    COMPACT_NO_COLON("No Colon", "0356"),
    HIDDEN("Hidden", "Off")
}

enum class TempUnit(val symbol: String) {
    FAHRENHEIT("°F"),
    CELSIUS("°C")
}

enum class MemoryUnit(val label: String) {
    GB("GB"),
    MB("MB")
}

enum class DistanceUnit(val label: String, val shortLabel: String) {
    MILES("Miles", "MI"),
    KILOMETERS("Kilometers", "KM")
}

enum class SurfaceStyle(val label: String) {
    TRANSPARENT("Clear"),
    FROSTED_GLASS("Frosted"),
    OBSIDIAN("Obsidian"),
    LIGHT_GLASS("Light")
}

enum class TextTone(val label: String) {
    PURE_WHITE("White"),
    WARM_IVORY("Ivory"),
    INK_DARK("Dark")
}

enum class ActivityDataSource(val label: String) {
    HEALTH_CONNECT("Health Connect"),
    DEVICE_SENSOR("Device Sensor")
}

enum class FitnessAccentStyle(val label: String) {
    VIVID("Vivid"),
    MONOCHROME("Minimal"),
    BOTANICAL("Botanical"),
    SUNSET("Warm")
}

enum class WidgetSizeTier(val label: String, val cellsLabel: String) {
    COMPACT("Compact", "2×2"),
    WIDE("Wide Bar", "4×2"),
    STANDARD("Balanced", "4×3"),
    EXPANDED("Full HUD", "4×4"),
    XLARGE("Giant HUD", "4×5")
}

enum class TelemetryLine(val label: String, val subtitle: String) {
    ALARM("Alarm Status", "Next alarm or Alarm Not Set"),
    UPTIME("Uptime (UT)", "Device runtime since last reboot"),
    BATTERY("Battery & Charging", "Level, temp, watts & ETA"),
    STORAGE("Internal Storage (SD)", "Free and total storage space"),
    MEMORY("RAM Usage", "Used and available system memory");

    companion object {
        val DEFAULT_ORDER: List<TelemetryLine> = listOf(
            ALARM,
            UPTIME,
            BATTERY,
            STORAGE,
            MEMORY
        )

        fun normalize(order: List<TelemetryLine>): List<TelemetryLine> {
            val distinct = order.distinct()
            val missing = DEFAULT_ORDER.filterNot { it in distinct }
            return distinct + missing
        }

        fun fromStorageString(raw: String?): List<TelemetryLine> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val parsed = raw.split(",").mapNotNull { token ->
                runCatching { valueOf(token.trim()) }.getOrNull()
            }
            return normalize(parsed)
        }

        fun toStorageString(order: List<TelemetryLine>): String {
            return normalize(order).joinToString(",") { it.name }
        }
    }
}

data class WidgetConfig(
    val clockStyle: ClockStyle = ClockStyle.STANDARD_COLON,
    val tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    val memoryUnit: MemoryUnit = MemoryUnit.GB,
    val distanceUnit: DistanceUnit = DistanceUnit.MILES,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.TRANSPARENT,
    val textTone: TextTone = TextTone.PURE_WHITE,
    val fitnessSurfaceStyle: SurfaceStyle = SurfaceStyle.FROSTED_GLASS,
    val fitnessTextTone: TextTone = TextTone.PURE_WHITE,
    val fitnessAccentStyle: FitnessAccentStyle = FitnessAccentStyle.VIVID,
    val activityDataSource: ActivityDataSource = ActivityDataSource.HEALTH_CONNECT,
    val showClock: Boolean = true,
    val showLocationSolar: Boolean = true,
    val showAlarm: Boolean = true,
    val showBattery: Boolean = true,
    val showMemory: Boolean = true,
    val showUptimeStorage: Boolean = true,
    val telemetryOrder: List<TelemetryLine> = TelemetryLine.DEFAULT_ORDER,
    val manualCityName: String? = null,
    val manualLatitude: Double? = null,
    val manualLongitude: Double? = null,
    val previewWallpaperUri: String? = null
)
