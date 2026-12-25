package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ChargeSource
import com.example.model.LocationTelemetry
import com.example.model.MemoryTelemetry
import com.example.model.SolarTelemetry
import com.example.model.SystemTelemetry
import com.example.model.TelemetrySnapshot
import com.example.model.WidgetConfig
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

class TelemetryReader(
    private val context: Context,
    private val configRepository: WidgetConfigRepository
) {

    fun hasLocationPermission(): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    suspend fun captureSnapshot(
        config: WidgetConfig,
        requestFreshLocation: Boolean = false,
        forceActivityRefresh: Boolean = false
    ): TelemetrySnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val location = readLocation(config, requestFreshLocation)
        val solar = if (location.latitude != null && location.longitude != null) {
            SolarCalculator.calculate(location.latitude, location.longitude, now)
        } else {
            SolarTelemetry(
                sunriseMillis = null,
                sunsetMillis = null,
                solarNoonMillis = null,
                daylightDurationMinutes = null,
                sunProgress = 0f,
                isDaytime = true
            )
        }
        val alarm = readAlarm(now)
        val battery = readBattery(now)
        val memory = readMemory()
        val system = readSystem()
        val activity = ActivityTracker.readActivity(
            context = context,
            configRepository = configRepository,
            dataSource = config.activityDataSource,
            nowMillis = now,
            forceRefresh = forceActivityRefresh
        )

        TelemetrySnapshot(
            location = location,
            solar = solar,
            alarm = alarm,
            battery = battery,
            memory = memory,
            system = system,
            activity = activity,
            capturedAtMillis = now
        )
    }

    suspend fun resolveCityByName(query: String): Triple<String, Double, Double>? = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || !Geocoder.isPresent()) return@withContext null
        val addresses = geocodeName(trimmed)
        val match = addresses.firstOrNull() ?: return@withContext null
        val displayName = match.locality
            ?: match.subAdminArea
            ?: match.adminArea
            ?: match.featureName
            ?: trimmed
        Triple(displayName, match.latitude, match.longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun readLocation(config: WidgetConfig, requestFreshLocation: Boolean): LocationTelemetry {
        val hasPerm = hasLocationPermission()
        val cached = configRepository.getCachedLocation()

        // Honor an explicitly pinned manual city until the user switches back to live GPS
        if (config.manualCityName != null && config.manualLatitude != null && config.manualLongitude != null) {
            return LocationTelemetry(
                cityName = config.manualCityName,
                region = "Pinned city",
                latitude = config.manualLatitude,
                longitude = config.manualLongitude,
                isLiveLocation = false,
                hasLocationPermission = hasPerm,
                updatedAtMillis = System.currentTimeMillis()
            )
        }

        if (hasPerm) {
            val liveLoc = fetchAndroidLocation(requestFreshLocation)
            if (liveLoc != null) {
                val lat = liveLoc.latitude
                val lon = liveLoc.longitude
                val shouldGeocode = cached.cityName.isNullOrBlank() ||
                    cached.latitude == null || cached.longitude == null ||
                    abs(cached.latitude - lat) > 0.015 || abs(cached.longitude - lon) > 0.015 ||
                    (System.currentTimeMillis() - cached.updatedAtMillis) > 30 * 60_000L

                val (city, region) = if (shouldGeocode) {
                    reverseGeocode(lat, lon) ?: (cached.cityName to cached.region)
                } else {
                    cached.cityName to cached.region
                }

                val resolvedCity = city ?: String.format(Locale.US, "%.2f°, %.2f°", lat, lon)
                configRepository.saveCachedLocation(
                    cityName = resolvedCity,
                    region = region,
                    latitude = lat,
                    longitude = lon
                )
                return LocationTelemetry(
                    cityName = resolvedCity,
                    region = region,
                    latitude = lat,
                    longitude = lon,
                    isLiveLocation = true,
                    hasLocationPermission = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            }
        }

        // Fallback to manual override if configured
        if (config.manualCityName != null && config.manualLatitude != null && config.manualLongitude != null) {
            return LocationTelemetry(
                cityName = config.manualCityName,
                region = "Pinned city",
                latitude = config.manualLatitude,
                longitude = config.manualLongitude,
                isLiveLocation = false,
                hasLocationPermission = hasPerm,
                updatedAtMillis = System.currentTimeMillis()
            )
        }

        // Fallback to last cached real GPS location if we ever captured one
        if (cached.latitude != null && cached.longitude != null) {
            return LocationTelemetry(
                cityName = cached.cityName,
                region = cached.region,
                latitude = cached.latitude,
                longitude = cached.longitude,
                isLiveLocation = hasPerm,
                hasLocationPermission = hasPerm,
                updatedAtMillis = cached.updatedAtMillis
            )
        }

        return LocationTelemetry(
            cityName = null,
            region = null,
            latitude = null,
            longitude = null,
            isLiveLocation = false,
            hasLocationPermission = hasPerm,
            updatedAtMillis = 0L
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchAndroidLocation(requestFresh: Boolean): Location? {
        // 1. Try FusedLocationProviderClient (Play Services)
        val fusedResult = runCatching {
            val client = LocationServices.getFusedLocationProviderClient(context)
            if (requestFresh) {
                withTimeoutOrNull(4000L) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val cts = CancellationTokenSource()
                        cont.invokeOnCancellation { cts.cancel() }
                        client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                            .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    }
                }
            } else {
                null
            } ?: withTimeoutOrNull(2000L) {
                suspendCancellableCoroutine<Location?> { cont ->
                    client.lastLocation
                        .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
        }.getOrNull()

        if (fusedResult != null) return fusedResult

        // 2. Fallback to Android LocationManager (works on AOSP / emulators without Play Services)
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = lm.getProviders(true)
        var best: Location? = null
        for (provider in providers) {
            val candidate = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || candidate.time > best.time) {
                best = candidate
            }
        }
        return best
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): Pair<String?, String?>? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(3500L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(lat, lon, 1) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocation(lat, lon, 1).orEmpty() }.getOrDefault(emptyList())
        }

        val addr = addresses.firstOrNull() ?: return null
        val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea ?: addr.featureName
        val region = listOfNotNull(addr.adminArea, addr.countryCode)
            .filter { it.isNotBlank() && it != city }
            .joinToString(", ")
            .ifBlank { null }
        return city to region
    }

    private suspend fun geocodeName(query: String): List<Address> {
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4000L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocationName(query, 3) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            } ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            runCatching { geocoder.getFromLocationName(query, 3).orEmpty() }.getOrDefault(emptyList())
        }
    }

    fun readAlarm(nowMillis: Long = System.currentTimeMillis()): AlarmTelemetry {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nextAlarm = runCatching { alarmManager?.nextAlarmClock }.getOrNull()
        val triggerMillis = nextAlarm?.triggerTime

        if (triggerMillis == null || triggerMillis <= 0L) {
            return AlarmTelemetry(
                isSet = false,
                triggerTimeMillis = null,
                formattedShort = "Not Set",
                relativeCountdown = null
            )
        }

        val formatter = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
        return AlarmTelemetry(
            isSet = true,
            triggerTimeMillis = triggerMillis,
            formattedShort = formatter.format(Date(triggerMillis)),
            relativeCountdown = TelemetryFormatters.formatRelativeCountdown(triggerMillis, nowMillis)
        )
    }

    suspend fun readBattery(nowMillis: Long = System.currentTimeMillis()): BatteryTelemetry {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0

        val tempTenthsC = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) ?: 250
        val tempC = tempTenthsC / 10f
        val tempF = (tempC * 9f / 5f) + 32f

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = if (voltageMv > 100) voltageMv / 1000f else voltageMv.toFloat()

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL || (isCharging && percent >= 100)

        val chargeSource = when {
            (plugged and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> ChargeSource.AC
            (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> ChargeSource.USB
            (plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> ChargeSource.WIRELESS
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                (plugged and BatteryManager.BATTERY_PLUGGED_DOCK) != 0 -> ChargeSource.DOCK
            isCharging -> ChargeSource.OTHER
            else -> ChargeSource.NONE
        }

        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            else -> "Normal"
        }

        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val rawCurrentMicroA = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?: Int.MIN_VALUE
        val rawAvgMicroA = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
            ?: Int.MIN_VALUE

        val nowMa = normalizeCurrentMa(rawCurrentMicroA)
        val avgMa = normalizeCurrentMa(rawAvgMicroA)
        val currentMa: Int? = nowMa ?: avgMa

        val watts: Double? = if (isCharging && currentMa != null && currentMa > 0 && voltageV > 0f) {
            (currentMa.toDouble() * voltageV.toDouble()) / 1000.0
        } else {
            null
        }

        val chargingSpeedLabel = when {
            !isCharging -> "Discharging"
            isFull -> "Full"
            watts != null && watts >= 25.0 -> "Super Fast"
            watts != null && watts >= 14.0 -> "Fast"
            watts != null && watts >= 7.5 -> "Standard"
            watts != null && watts > 0.5 -> "Slow"
            chargeSource == ChargeSource.AC -> "Fast AC"
            chargeSource == ChargeSource.WIRELESS -> "Wireless"
            chargeSource == ChargeSource.USB -> "USB"
            else -> "Charging"
        }

        val chargeCounterRaw = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?: Int.MIN_VALUE
        val remainingMah: Double? = when {
            chargeCounterRaw > 20_000 -> chargeCounterRaw / 1000.0
            chargeCounterRaw in 1..20_000 -> chargeCounterRaw.toDouble()
            percent > 0 -> DEFAULT_BATTERY_CAPACITY_MAH * (percent / 100.0)
            else -> null
        }

        var remainingMillis: Long? = null
        if (isCharging && !isFull && batteryManager != null) {
            // 1. Android 9+ system charge-time-remaining estimator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val osRemaining = runCatching { batteryManager.computeChargeTimeRemaining() }.getOrDefault(-1L)
                if (osRemaining > 0L) {
                    remainingMillis = osRemaining
                }
            }
            // 2. Hardware Charge Counter + Current Draw fallback estimation
            if (remainingMillis == null && currentMa != null && currentMa > 50 && percent in 1..99) {
                val toFullMah = if (chargeCounterRaw > 20_000) {
                    val currentMah = chargeCounterRaw / 1000.0
                    val fullCapacityMah = currentMah / (percent / 100.0)
                    (fullCapacityMah - currentMah).coerceAtLeast(0.0)
                } else {
                    DEFAULT_BATTERY_CAPACITY_MAH * ((100 - percent) / 100.0)
                }
                // Account for CC-CV taper above 80% (~1.18x factor)
                val hoursRemaining = (toFullMah / currentMa.toDouble()) * 1.18
                val estMs = (hoursRemaining * 3_600_000.0).toLong()
                if (estMs in 60_000L..(24L * 3_600_000L)) {
                    remainingMillis = estMs
                }
            }
        }

        val completionMillis = remainingMillis?.let { nowMillis + it }

        // Estimate remaining active screen-on time (SoT) using hardware charge counter + smoothed active draw
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenOn = powerManager?.isInteractive ?: true
        val cachedDrain = configRepository.getCachedScreenDrain()
        val validCachedDrain = cachedDrain.drainMa?.takeIf { it in MIN_SCREEN_DRAIN_MA..MAX_SCREEN_DRAIN_MA }

        val activeSampleMa = if (!isCharging && isScreenOn) {
            when {
                avgMa != null && avgMa in 120..2500 -> avgMa.toDouble()
                nowMa != null && nowMa in 120..2500 -> nowMa.toDouble()
                else -> null
            }
        } else {
            null
        }

        val effectiveDrainMa: Double = if (activeSampleMa != null) {
            val blended = if (validCachedDrain != null) {
                (0.25 * activeSampleMa + 0.75 * validCachedDrain)
            } else {
                (0.70 * activeSampleMa + 0.30 * BASELINE_SCREEN_DRAIN_MA)
            }.coerceIn(MIN_SCREEN_DRAIN_MA, MAX_SCREEN_DRAIN_MA)

            if (nowMillis - cachedDrain.updatedAtMillis >= DRAIN_PERSIST_INTERVAL_MS) {
                configRepository.saveCachedScreenDrain(blended, nowMillis)
            }
            blended
        } else {
            validCachedDrain ?: BASELINE_SCREEN_DRAIN_MA
        }

        val estimatedScreenTimeMillis: Long? = if (percent > 0 && remainingMah != null && remainingMah > 0.0) {
            val hours = remainingMah / effectiveDrainMa
            (hours * 3_600_000.0).toLong().coerceIn(60_000L, 48L * 3_600_000L)
        } else {
            null
        }

        return BatteryTelemetry(
            percent = percent,
            tempCelsius = tempC,
            tempFahrenheit = tempF,
            voltageVolts = voltageV,
            isCharging = isCharging,
            isFull = isFull,
            chargeSource = chargeSource,
            currentNowMa = currentMa,
            chargingWatts = watts,
            chargingSpeedLabel = chargingSpeedLabel,
            estimatedRemainingMillis = remainingMillis,
            estimatedCompletionMillis = completionMillis,
            healthLabel = healthLabel,
            estimatedScreenTimeMillis = estimatedScreenTimeMillis,
            screenOnDrainMa = effectiveDrainMa.roundToInt()
        )
    }

    private fun normalizeCurrentMa(raw: Int): Int? {
        if (raw == Int.MIN_VALUE || raw == 0) return null
        val absVal = abs(raw)
        return if (absVal > 10_000) absVal / 1000 else absVal
    }

    private companion object {
        const val DEFAULT_BATTERY_CAPACITY_MAH = 4500.0
        const val BASELINE_SCREEN_DRAIN_MA = 550.0
        const val MIN_SCREEN_DRAIN_MA = 160.0
        const val MAX_SCREEN_DRAIN_MA = 2400.0
        const val DRAIN_PERSIST_INTERVAL_MS = 30_000L
    }

    fun readMemory(): MemoryTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val total = info.totalMem.coerceAtLeast(1L)
        val avail = info.availMem.coerceIn(0L, total)
        val used = (total - avail).coerceAtLeast(0L)
        val usedPct = (used.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        return MemoryTelemetry(
            totalBytes = total,
            availableBytes = avail,
            usedBytes = used,
            usedPercent = usedPct,
            isLowMemory = info.lowMemory
        )
    }

    fun readSystem(): SystemTelemetry {
        val uptime = SystemClock.elapsedRealtime()
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorage = stat?.totalBytes ?: 0L
        val availStorage = stat?.availableBytes ?: 0L
        val usedStorage = (totalStorage - availStorage).coerceAtLeast(0L)
        return SystemTelemetry(
            uptimeMillis = uptime,
            storageTotalBytes = totalStorage,
            storageAvailableBytes = availStorage,
            storageUsedBytes = usedStorage
        )
    }
}
