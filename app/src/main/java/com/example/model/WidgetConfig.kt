package com.example.model

enum class ClockStyle(val label: String, val example: String) {
    MINIMAL_NO_COLON("Minimal", "0356"),
    STANDARD_12H("12-Hour", "3:56"),
    STANDARD_24H("24-Hour", "15:56"),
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

enum class SurfaceStyle(val label: String) {
    TRANSPARENT("Clear"),
    FROSTED_GLASS("Frosted"),
    OBSIDIAN("Obsidian")
}

enum class TextTone(val label: String) {
    PURE_WHITE("White"),
    WARM_IVORY("Ivory"),
    INK_DARK("Dark")
}

enum class WidgetSizeTier(val label: String, val cellsLabel: String) {
    COMPACT("Compact", "2×2"),
    WIDE("Wide Bar", "4×2"),
    STANDARD("Balanced", "4×3"),
    EXPANDED("Full HUD", "4×4"),
    XLARGE("Giant HUD", "4×5")
}

data class WidgetConfig(
    val clockStyle: ClockStyle = ClockStyle.MINIMAL_NO_COLON,
    val tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    val memoryUnit: MemoryUnit = MemoryUnit.GB,
    val surfaceStyle: SurfaceStyle = SurfaceStyle.TRANSPARENT,
    val textTone: TextTone = TextTone.PURE_WHITE,
    val showClock: Boolean = true,
    val showLocationSolar: Boolean = true,
    val showAlarm: Boolean = true,
    val showBattery: Boolean = true,
    val showMemory: Boolean = true,
    val showUptimeStorage: Boolean = true,
    val manualCityName: String? = null,
    val manualLatitude: Double? = null,
    val manualLongitude: Double? = null,
    val previewWallpaperUri: String? = null
)
