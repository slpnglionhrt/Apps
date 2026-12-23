package com.example.model

enum class ChargeSource(val label: String) {
    NONE("Battery"),
    AC("AC"),
    USB("USB"),
    WIRELESS("Wireless"),
    DOCK("Dock"),
    OTHER("Power")
}

data class LocationTelemetry(
    val cityName: String?,
    val region: String?,
    val latitude: Double?,
    val longitude: Double?,
    val isLiveLocation: Boolean,
    val hasLocationPermission: Boolean,
    val updatedAtMillis: Long
)

data class SolarTelemetry(
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val solarNoonMillis: Long?,
    val daylightDurationMinutes: Int?,
    val sunProgress: Float,
    val isDaytime: Boolean,
    val isPolarDay: Boolean = false,
    val isPolarNight: Boolean = false
)

data class AlarmTelemetry(
    val isSet: Boolean,
    val triggerTimeMillis: Long?,
    val formattedShort: String,
    val relativeCountdown: String?
)

data class BatteryTelemetry(
    val percent: Int,
    val tempCelsius: Float,
    val tempFahrenheit: Float,
    val voltageVolts: Float,
    val isCharging: Boolean,
    val isFull: Boolean,
    val chargeSource: ChargeSource,
    val currentNowMa: Int?,
    val chargingWatts: Double?,
    val chargingSpeedLabel: String,
    val estimatedRemainingMillis: Long?,
    val estimatedCompletionMillis: Long?,
    val healthLabel: String,
    val estimatedScreenTimeMillis: Long? = null,
    val screenOnDrainMa: Int? = null
)

data class MemoryTelemetry(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val usedPercent: Float,
    val isLowMemory: Boolean
)

data class SystemTelemetry(
    val uptimeMillis: Long,
    val storageTotalBytes: Long,
    val storageAvailableBytes: Long,
    val storageUsedBytes: Long
)

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

data class ActivityTelemetry(
    val stepsToday: Long = 0L,
    val caloriesKcal: Int = 0,
    val distanceMeters: Double = 0.0,
    val hasPermission: Boolean = false,
    val hasAllHealthPermissions: Boolean = false,
    val hasBackgroundPermission: Boolean = false,
    val supportsBackgroundRead: Boolean = false,
    val hasStepSensor: Boolean = true,
    val dataSource: ActivityDataSource = ActivityDataSource.HEALTH_CONNECT,
    val healthConnectStatus: HealthConnectStatus = HealthConnectStatus.AVAILABLE
)

data class TelemetrySnapshot(
    val location: LocationTelemetry,
    val solar: SolarTelemetry,
    val alarm: AlarmTelemetry,
    val battery: BatteryTelemetry,
    val memory: MemoryTelemetry,
    val system: SystemTelemetry,
    val activity: ActivityTelemetry = ActivityTelemetry(),
    val capturedAtMillis: Long = System.currentTimeMillis()
)
