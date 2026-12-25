package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ActivityDataSource
import com.example.model.ActivityTelemetry
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.roundToInt

object ActivityTracker {

    // Standard biomechanics constants for walking telemetry
    const val STRIDE_LENGTH_METERS = 0.762       // ~2.5 ft average adult stride (~2,112 steps/mile)
    const val KCAL_PER_STEP = 0.04               // ~40 kcal per 1,000 steps (~84 kcal/mile)
    const val DAILY_STEP_GOAL = 10_000L

    fun hasActivityPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasStepCounterSensor(context: Context): Boolean {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        return sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    fun todayDateKey(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }.format(Date(nowMillis))
    }

    fun calculateCaloriesKcal(steps: Long): Int {
        return (steps.coerceAtLeast(0L) * KCAL_PER_STEP).roundToInt().coerceAtLeast(0)
    }

    fun calculateDistanceMeters(steps: Long): Double {
        return steps.coerceAtLeast(0L) * STRIDE_LENGTH_METERS
    }

    fun currentDailyStepsFromState(stored: DailyStepState, todayKey: String): Long {
        if (stored.dateKey != todayKey) return 0L
        val baseline = stored.baselineCounter ?: return stored.todayOffset.coerceAtLeast(0L)
        val last = stored.lastCounter ?: baseline
        return (stored.todayOffset + (last - baseline).coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    /**
     * Reconciles a cumulative hardware `Sensor.TYPE_STEP_COUNTER` sample against persisted daily state.
     * Handles:
     * - First-ever reading (initializes baseline to current sensor count so daily steps start at 0)
     * - Same-day normal increments
     * - Mid-day device reboots (hardware counter resets to 0; preserves pre-reboot steps in todayOffset)
     * - Midnight date rollovers (resets today's baseline to current counter)
     */
    fun reconcileStepSample(
        stored: DailyStepState,
        rawCounter: Long,
        todayKey: String
    ): Pair<DailyStepState, Long> {
        val safeRaw = rawCounter.coerceAtLeast(0L)

        // New day or first ever reading
        if (stored.dateKey == null || stored.dateKey != todayKey || stored.baselineCounter == null) {
            val newState = DailyStepState(
                dateKey = todayKey,
                baselineCounter = safeRaw,
                lastCounter = safeRaw,
                todayOffset = 0L
            )
            return newState to 0L
        }

        val baseline = stored.baselineCounter
        val last = stored.lastCounter ?: baseline

        // Device rebooted mid-day: hardware counter reset below previous counter
        if (safeRaw < last) {
            val preRebootSteps = (stored.todayOffset + (last - baseline).coerceAtLeast(0L)).coerceAtLeast(0L)
            val newState = DailyStepState(
                dateKey = todayKey,
                baselineCounter = 0L,
                lastCounter = safeRaw,
                todayOffset = preRebootSteps
            )
            val totalToday = (preRebootSteps + safeRaw).coerceAtLeast(0L)
            return newState to totalToday
        }

        // Normal same-day progression
        val totalToday = (stored.todayOffset + (safeRaw - baseline).coerceAtLeast(0L)).coerceAtLeast(0L)
        val newState = DailyStepState(
            dateKey = todayKey,
            baselineCounter = baseline,
            lastCounter = safeRaw,
            todayOffset = stored.todayOffset
        )
        return newState to totalToday
    }

    suspend fun recordLiveSensorCounter(
        context: Context,
        configRepository: WidgetConfigRepository,
        rawCounter: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): ActivityTelemetry {
        val hasPerm = hasActivityPermission(context)
        val hasSensor = hasStepCounterSensor(context)
        val todayKey = todayDateKey(nowMillis)
        val stored = configRepository.getDailyStepState()
        val (updatedState, stepsToday) = reconcileStepSample(stored, rawCounter, todayKey)
        if (updatedState != stored) {
            configRepository.saveDailyStepState(updatedState)
        }
        return ActivityTelemetry(
            stepsToday = stepsToday,
            caloriesKcal = calculateCaloriesKcal(stepsToday),
            distanceMeters = calculateDistanceMeters(stepsToday),
            hasPermission = hasPerm,
            hasAllHealthPermissions = hasPerm,
            hasBackgroundPermission = hasPerm,
            supportsBackgroundRead = false,
            hasStepSensor = hasSensor,
            dataSource = ActivityDataSource.DEVICE_SENSOR,
            healthConnectStatus = HealthConnectReader.getStatus(context)
        )
    }

    suspend fun readActivity(
        context: Context,
        configRepository: WidgetConfigRepository,
        dataSource: ActivityDataSource = ActivityDataSource.HEALTH_CONNECT,
        nowMillis: Long = System.currentTimeMillis(),
        forceRefresh: Boolean = false
    ): ActivityTelemetry {
        return when (dataSource) {
            ActivityDataSource.HEALTH_CONNECT -> HealthConnectReader.readTodayActivity(
                context = context,
                configRepository = configRepository,
                nowMillis = nowMillis,
                forceRefresh = forceRefresh
            )
            ActivityDataSource.DEVICE_SENSOR -> readDeviceSensorActivity(
                context = context,
                configRepository = configRepository,
                nowMillis = nowMillis
            )
        }
    }

    private suspend fun readDeviceSensorActivity(
        context: Context,
        configRepository: WidgetConfigRepository,
        nowMillis: Long = System.currentTimeMillis()
    ): ActivityTelemetry {
        val hasPerm = hasActivityPermission(context)
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val hasSensor = stepSensor != null
        val todayKey = todayDateKey(nowMillis)
        val stored = configRepository.getDailyStepState()
        val hcStatus = HealthConnectReader.getStatus(context)

        if (!hasPerm || !hasSensor) {
            val fallbackSteps = if (hasPerm) currentDailyStepsFromState(stored, todayKey) else 0L
            return ActivityTelemetry(
                stepsToday = fallbackSteps,
                caloriesKcal = calculateCaloriesKcal(fallbackSteps),
                distanceMeters = calculateDistanceMeters(fallbackSteps),
                hasPermission = hasPerm,
                hasAllHealthPermissions = hasPerm,
                hasBackgroundPermission = hasPerm,
                supportsBackgroundRead = false,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.DEVICE_SENSOR,
                healthConnectStatus = hcStatus
            )
        }

        val rawReading = if (sensorManager != null && stepSensor != null) {
            sampleStepCounterOnce(sensorManager, stepSensor)
        } else {
            null
        }
        val stepsToday = if (rawReading != null) {
            val (updatedState, computed) = reconcileStepSample(stored, rawReading, todayKey)
            if (updatedState != stored) {
                configRepository.saveDailyStepState(updatedState)
            }
            computed
        } else {
            currentDailyStepsFromState(stored, todayKey)
        }

        return ActivityTelemetry(
            stepsToday = stepsToday,
            caloriesKcal = calculateCaloriesKcal(stepsToday),
            distanceMeters = calculateDistanceMeters(stepsToday),
            hasPermission = true,
            hasAllHealthPermissions = true,
            hasBackgroundPermission = true,
            supportsBackgroundRead = false,
            hasStepSensor = true,
            dataSource = ActivityDataSource.DEVICE_SENSOR,
            healthConnectStatus = hcStatus
        )
    }

    private suspend fun sampleStepCounterOnce(
        sensorManager: SensorManager,
        stepSensor: Sensor
    ): Long? = withTimeoutOrNull(650L) {
        suspendCancellableCoroutine { cont ->
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent?) {
                    val value = event?.values?.firstOrNull()?.toLong()
                    sensorManager.unregisterListener(this)
                    if (cont.isActive) {
                        cont.resume(value)
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            val registered = runCatching {
                sensorManager.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
            }.getOrDefault(false)

            if (!registered) {
                if (cont.isActive) cont.resume(null)
            } else {
                cont.invokeOnCancellation {
                    runCatching { sensorManager.unregisterListener(listener) }
                }
            }
        }
    }
}
