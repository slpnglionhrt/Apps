package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.model.ActivityDataSource
import com.example.model.ActivityTelemetry
import com.example.model.HealthConnectStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

object HealthConnectReader {

    private const val PROVIDER_PACKAGE_NAME = "com.google.android.apps.healthdata"

    val READ_STEPS_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)
    val READ_ACTIVE_CALORIES_PERMISSION: String = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    val READ_TOTAL_CALORIES_PERMISSION: String = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
    val READ_DISTANCE_PERMISSION: String = HealthPermission.getReadPermission(DistanceRecord::class)
    val READ_BACKGROUND_PERMISSION: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    val FOREGROUND_PERMISSIONS: Set<String> = setOf(
        READ_STEPS_PERMISSION,
        READ_ACTIVE_CALORIES_PERMISSION,
        READ_TOTAL_CALORIES_PERMISSION,
        READ_DISTANCE_PERMISSION
    )

    fun getStatus(context: Context): HealthConnectStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return HealthConnectStatus.UNAVAILABLE
        }
        return getStatusApi26(context)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getStatusApi26(context: Context): HealthConnectStatus {
        val status = runCatching {
            HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE_NAME)
        }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)

        return when (status) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
            else -> HealthConnectStatus.UNAVAILABLE
        }
    }

    fun getPermissionsToRequest(context: Context): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return FOREGROUND_PERMISSIONS
        return getPermissionsToRequestApi26(context)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getPermissionsToRequestApi26(context: Context): Set<String> {
        val supportsBg = runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)

        return if (supportsBg) {
            FOREGROUND_PERMISSIONS + READ_BACKGROUND_PERMISSION
        } else {
            FOREGROUND_PERMISSIONS
        }
    }

    fun buildInstallOrUpdateIntent(): Intent {
        val uriString = "market://details?id=$PROVIDER_PACKAGE_NAME&url=healthconnect%3A%2F%2Fonboarding"
        return Intent(Intent.ACTION_VIEW).apply {
            setPackage("com.android.vending")
            data = Uri.parse(uriString)
            putExtra("overlay", true)
            putExtra("callerId", "com.aistudio.aurahud.qwxvkp")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun buildOpenHealthConnectSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent("android.health.connect.action.HEALTH_HOME_SETTINGS").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
    }

    suspend fun readTodayActivity(
        context: Context,
        configRepository: WidgetConfigRepository,
        nowMillis: Long = System.currentTimeMillis()
    ): ActivityTelemetry {
        val hasSensor = ActivityTracker.hasStepCounterSensor(context)
        val status = getStatus(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || status != HealthConnectStatus.AVAILABLE) {
            return ActivityTelemetry(
                stepsToday = 0L,
                caloriesKcal = 0,
                distanceMeters = 0.0,
                hasPermission = false,
                hasAllHealthPermissions = false,
                hasBackgroundPermission = false,
                supportsBackgroundRead = false,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                healthConnectStatus = status
            )
        }
        return readTodayActivityApi26(context, configRepository, nowMillis, hasSensor)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun readTodayActivityApi26(
        context: Context,
        configRepository: WidgetConfigRepository,
        nowMillis: Long,
        hasSensor: Boolean
    ): ActivityTelemetry {
        val todayKey = ActivityTracker.todayDateKey(nowMillis)
        val cached = configRepository.getCachedHealthActivity()
        val cachedForToday = cached.takeIf { it.dateKey == todayKey }

        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
            ?: return ActivityTelemetry(
                stepsToday = cachedForToday?.stepsToday ?: 0L,
                caloriesKcal = cachedForToday?.caloriesKcal ?: 0,
                distanceMeters = cachedForToday?.distanceMeters ?: 0.0,
                hasPermission = false,
                hasAllHealthPermissions = false,
                hasBackgroundPermission = false,
                supportsBackgroundRead = false,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                healthConnectStatus = HealthConnectStatus.UNAVAILABLE
            )

        val supportsBg = runCatching {
            client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)

        val granted: Set<String> = runCatching {
            client.permissionController.getGrantedPermissions()
        }.getOrDefault(emptySet())

        val hasStepsPerm = READ_STEPS_PERMISSION in granted
        val hasTotalCalPerm = READ_TOTAL_CALORIES_PERMISSION in granted
        val hasActiveCalPerm = READ_ACTIVE_CALORIES_PERMISSION in granted
        val hasDistancePerm = READ_DISTANCE_PERMISSION in granted
        val hasAnyCorePerm = hasStepsPerm || hasTotalCalPerm || hasActiveCalPerm || hasDistancePerm
        val hasAllCorePerm = granted.containsAll(FOREGROUND_PERMISSIONS)
        val hasBgPerm = READ_BACKGROUND_PERMISSION in granted

        if (!hasAnyCorePerm) {
            return ActivityTelemetry(
                stepsToday = 0L,
                caloriesKcal = 0,
                distanceMeters = 0.0,
                hasPermission = false,
                hasAllHealthPermissions = false,
                hasBackgroundPermission = hasBgPerm,
                supportsBackgroundRead = supportsBg,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                healthConnectStatus = HealthConnectStatus.AVAILABLE
            )
        }

        val metrics = buildSet<AggregateMetric<*>> {
            if (hasStepsPerm) add(StepsRecord.COUNT_TOTAL)
            if (hasTotalCalPerm) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            if (hasActiveCalPerm) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (hasDistancePerm) add(DistanceRecord.DISTANCE_TOTAL)
        }

        val zone = ZoneId.systemDefault()
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        val startOfDayInstant = LocalDate.ofInstant(nowInstant, zone).atStartOfDay(zone).toInstant()
        val endInstant = if (nowInstant.isAfter(startOfDayInstant)) {
            nowInstant
        } else {
            startOfDayInstant.plusSeconds(1L)
        }

        val aggregateResult = runCatching {
            client.aggregate(
                AggregateRequest(
                    metrics = metrics,
                    timeRangeFilter = TimeRangeFilter.between(startOfDayInstant, endInstant)
                )
            )
        }.getOrNull()

        if (aggregateResult == null) {
            // Usually occurs if reading from background without READ_HEALTH_DATA_IN_BACKGROUND:
            // preserve the latest today's Health Connect totals so the 3x1 widget never blanks out.
            return ActivityTelemetry(
                stepsToday = cachedForToday?.stepsToday ?: 0L,
                caloriesKcal = cachedForToday?.caloriesKcal ?: 0,
                distanceMeters = cachedForToday?.distanceMeters ?: 0.0,
                hasPermission = true,
                hasAllHealthPermissions = hasAllCorePerm,
                hasBackgroundPermission = hasBgPerm,
                supportsBackgroundRead = supportsBg,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                healthConnectStatus = HealthConnectStatus.AVAILABLE
            )
        }

        val steps = if (hasStepsPerm) {
            (aggregateResult[StepsRecord.COUNT_TOTAL] ?: 0L).coerceAtLeast(0L)
        } else {
            0L
        }

        val totalKcal = if (hasTotalCalPerm) {
            aggregateResult[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories
        } else {
            null
        }
        val activeKcal = if (hasActiveCalPerm) {
            aggregateResult[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories
        } else {
            null
        }
        val calories = resolveCaloriesKcal(
            totalCaloriesKcal = totalKcal,
            activeCaloriesKcal = activeKcal
        )

        val distanceMeters = if (hasDistancePerm) {
            (aggregateResult[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: 0.0).coerceAtLeast(0.0)
        } else {
            0.0
        }

        configRepository.saveCachedHealthActivity(
            dateKey = todayKey,
            stepsToday = steps,
            caloriesKcal = calories,
            distanceMeters = distanceMeters,
            updatedAtMillis = nowMillis
        )

        return ActivityTelemetry(
            stepsToday = steps,
            caloriesKcal = calories,
            distanceMeters = distanceMeters,
            hasPermission = true,
            hasAllHealthPermissions = hasAllCorePerm,
            hasBackgroundPermission = hasBgPerm,
            supportsBackgroundRead = supportsBg,
            hasStepSensor = hasSensor,
            dataSource = ActivityDataSource.HEALTH_CONNECT,
            healthConnectStatus = HealthConnectStatus.AVAILABLE
        )
    }

    internal fun resolveCaloriesKcal(
        totalCaloriesKcal: Double?,
        activeCaloriesKcal: Double?
    ): Int {
        val chosen = when {
            activeCaloriesKcal != null && activeCaloriesKcal > 0.0 -> activeCaloriesKcal
            totalCaloriesKcal != null && totalCaloriesKcal > 0.0 -> totalCaloriesKcal
            else -> 0.0
        }
        return chosen.roundToInt().coerceAtLeast(0)
    }
}
