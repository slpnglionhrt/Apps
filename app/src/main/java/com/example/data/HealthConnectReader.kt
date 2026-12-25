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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

object HealthConnectReader {

    private const val PROVIDER_PACKAGE_NAME = "com.google.android.apps.healthdata"
    internal const val MIN_SYNC_INTERVAL_MS = 30_000L
    internal const val MIN_UNGRANTED_CHECK_INTERVAL_MS = 5_000L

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

    private data class MemoryCacheEntry(
        val dateKey: String,
        val telemetry: ActivityTelemetry,
        val fetchedAtMillis: Long
    )

    private val syncMutex = Mutex()
    @Volatile
    private var memoryCache: MemoryCacheEntry? = null

    fun invalidateCache() {
        memoryCache = null
    }

    fun getStatus(context: Context): HealthConnectStatus {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return HealthConnectStatus.UNAVAILABLE
        }
        return getStatusApi26(context)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun getStatusApi26(context: Context): HealthConnectStatus {
        val status = runCatching {
            HealthConnectClient.getSdkStatus(context)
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
        nowMillis: Long = System.currentTimeMillis(),
        forceRefresh: Boolean = false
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
        return syncMutex.withLock {
            readTodayActivityApi26(
                context = context,
                configRepository = configRepository,
                nowMillis = nowMillis,
                hasSensor = hasSensor,
                forceRefresh = forceRefresh
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private suspend fun readTodayActivityApi26(
        context: Context,
        configRepository: WidgetConfigRepository,
        nowMillis: Long,
        hasSensor: Boolean,
        forceRefresh: Boolean
    ): ActivityTelemetry {
        val todayKey = ActivityTracker.todayDateKey(nowMillis)
        val memForToday = memoryCache?.takeIf { it.dateKey == todayKey }

        // Throttle Health Connect IPC so frequent UI telemetry ticks or styling changes
        // never trip Health Connect rate limits or clear valid synced totals.
        if (!forceRefresh && memForToday != null) {
            val ageMs = (nowMillis - memForToday.fetchedAtMillis).coerceAtLeast(0L)
            val cooldownMs = if (memForToday.telemetry.hasPermission) {
                MIN_SYNC_INTERVAL_MS
            } else {
                MIN_UNGRANTED_CHECK_INTERVAL_MS
            }
            if (ageMs < cooldownMs) {
                return memForToday.telemetry
            }
        }

        val cached = configRepository.getCachedHealthActivity()
        val cachedForToday = cached.takeIf { it.dateKey == todayKey && it.updatedAtMillis > 0L }

        val client = runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
            ?: return preserveFallbackOnTransientError(
                memForToday = memForToday?.telemetry,
                cachedForToday = cachedForToday,
                hasSensor = hasSensor,
                fallbackStatus = HealthConnectStatus.UNAVAILABLE
            )

        val supportsBg = runCatching {
            client.features.getFeatureStatus(
                HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND
            ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(memForToday?.telemetry?.supportsBackgroundRead ?: false)

        val grantedResult = runCatching {
            client.permissionController.getGrantedPermissions()
        }
        if (grantedResult.isFailure) {
            // Transient IPC / rate-limit failure checking permissions: NEVER reset synced
            // numbers or flip hasPermission to false when we already have today's synced data.
            val preserved = preserveFallbackOnTransientError(
                memForToday = memForToday?.telemetry,
                cachedForToday = cachedForToday,
                hasSensor = hasSensor,
                supportsBg = supportsBg,
                fallbackStatus = HealthConnectStatus.AVAILABLE
            )
            memoryCache = MemoryCacheEntry(todayKey, preserved, nowMillis)
            return preserved
        }

        val granted = grantedResult.getOrThrow()
        val hasStepsPerm = READ_STEPS_PERMISSION in granted
        val hasTotalCalPerm = READ_TOTAL_CALORIES_PERMISSION in granted
        val hasActiveCalPerm = READ_ACTIVE_CALORIES_PERMISSION in granted
        val hasDistancePerm = READ_DISTANCE_PERMISSION in granted
        val hasAnyCorePerm = hasStepsPerm || hasTotalCalPerm || hasActiveCalPerm || hasDistancePerm
        val hasAllCorePerm = granted.containsAll(FOREGROUND_PERMISSIONS)
        val hasBgPerm = READ_BACKGROUND_PERMISSION in granted

        if (!hasAnyCorePerm) {
            val ungranted = ActivityTelemetry(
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
            memoryCache = MemoryCacheEntry(todayKey, ungranted, nowMillis)
            return ungranted
        }

        val metrics = buildSet<AggregateMetric<*>> {
            if (hasStepsPerm) add(StepsRecord.COUNT_TOTAL)
            if (hasTotalCalPerm) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
            if (hasActiveCalPerm) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (hasDistancePerm) add(DistanceRecord.DISTANCE_TOTAL)
        }

        val zone = ZoneId.systemDefault()
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        val startOfDayInstant = startOfDayInstantApi26(nowMillis, zone)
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
            // Usually occurs if reading from background without READ_HEALTH_DATA_IN_BACKGROUND
            // or during transient Health Connect rate limiting: preserve latest today's totals.
            val preserved = ActivityTelemetry(
                stepsToday = memForToday?.telemetry?.takeIf { it.hasPermission }?.stepsToday
                    ?: cachedForToday?.stepsToday ?: 0L,
                caloriesKcal = memForToday?.telemetry?.takeIf { it.hasPermission }?.caloriesKcal
                    ?: cachedForToday?.caloriesKcal ?: 0,
                distanceMeters = memForToday?.telemetry?.takeIf { it.hasPermission }?.distanceMeters
                    ?: cachedForToday?.distanceMeters ?: 0.0,
                hasPermission = true,
                hasAllHealthPermissions = hasAllCorePerm,
                hasBackgroundPermission = hasBgPerm,
                supportsBackgroundRead = supportsBg,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                healthConnectStatus = HealthConnectStatus.AVAILABLE
            )
            memoryCache = MemoryCacheEntry(todayKey, preserved, nowMillis)
            return preserved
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

        val fresh = ActivityTelemetry(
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
        memoryCache = MemoryCacheEntry(todayKey, fresh, nowMillis)
        return fresh
    }

    @RequiresApi(Build.VERSION_CODES.O)
    internal fun startOfDayInstantApi26(
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Instant {
        return Instant.ofEpochMilli(nowMillis)
            .atZone(zone)
            .toLocalDate()
            .atStartOfDay(zone)
            .toInstant()
    }

    internal fun preserveFallbackOnTransientError(
        memForToday: ActivityTelemetry?,
        cachedForToday: CachedHealthActivity?,
        hasSensor: Boolean,
        supportsBg: Boolean = memForToday?.supportsBackgroundRead ?: false,
        fallbackStatus: HealthConnectStatus = HealthConnectStatus.AVAILABLE
    ): ActivityTelemetry {
        if (memForToday != null && memForToday.hasPermission) {
            return memForToday
        }
        if (cachedForToday != null && cachedForToday.updatedAtMillis > 0L) {
            return ActivityTelemetry(
                stepsToday = cachedForToday.stepsToday,
                caloriesKcal = cachedForToday.caloriesKcal,
                distanceMeters = cachedForToday.distanceMeters,
                hasPermission = true,
                hasAllHealthPermissions = memForToday?.hasAllHealthPermissions ?: true,
                hasBackgroundPermission = memForToday?.hasBackgroundPermission ?: false,
                supportsBackgroundRead = supportsBg,
                hasStepSensor = hasSensor,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                healthConnectStatus = fallbackStatus
            )
        }
        return ActivityTelemetry(
            stepsToday = 0L,
            caloriesKcal = 0,
            distanceMeters = 0.0,
            hasPermission = false,
            hasAllHealthPermissions = false,
            hasBackgroundPermission = false,
            supportsBackgroundRead = supportsBg,
            hasStepSensor = hasSensor,
            dataSource = ActivityDataSource.HEALTH_CONNECT,
            healthConnectStatus = fallbackStatus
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
