package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ActivityDataSource
import com.example.model.ClockStyle
import com.example.model.DistanceUnit
import com.example.model.FitnessAccentStyle
import com.example.model.MemoryUnit
import com.example.model.SurfaceStyle
import com.example.model.TelemetryLine
import com.example.model.TempUnit
import com.example.model.TextTone
import com.example.model.WidgetConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.auraHudDataStore: DataStore<Preferences> by preferencesDataStore(name = "aurahud_prefs")

data class CachedLocation(
    val cityName: String?,
    val region: String?,
    val latitude: Double?,
    val longitude: Double?,
    val updatedAtMillis: Long
)

data class CachedScreenDrain(
    val drainMa: Double?,
    val updatedAtMillis: Long
)

data class DailyStepState(
    val dateKey: String?,
    val baselineCounter: Long?,
    val lastCounter: Long?,
    val todayOffset: Long
)

data class CachedHealthActivity(
    val dateKey: String?,
    val stepsToday: Long,
    val caloriesKcal: Int,
    val distanceMeters: Double,
    val updatedAtMillis: Long
)

class WidgetConfigRepository(private val context: Context) {

    private object Keys {
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val MEMORY_UNIT = stringPreferencesKey("memory_unit")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        val SURFACE_STYLE = stringPreferencesKey("surface_style")
        val TEXT_TONE = stringPreferencesKey("text_tone")
        val FITNESS_SURFACE_STYLE = stringPreferencesKey("fitness_surface_style")
        val FITNESS_TEXT_TONE = stringPreferencesKey("fitness_text_tone")
        val FITNESS_ACCENT_STYLE = stringPreferencesKey("fitness_accent_style")
        val ACTIVITY_DATA_SOURCE = stringPreferencesKey("activity_data_source")
        val SHOW_CLOCK = booleanPreferencesKey("show_clock")
        val SHOW_LOCATION_SOLAR = booleanPreferencesKey("show_location_solar")
        val SHOW_ALARM = booleanPreferencesKey("show_alarm")
        val SHOW_BATTERY = booleanPreferencesKey("show_battery")
        val SHOW_MEMORY = booleanPreferencesKey("show_memory")
        val SHOW_UPTIME_STORAGE = booleanPreferencesKey("show_uptime_storage")
        val TELEMETRY_ORDER = stringPreferencesKey("telemetry_order")

        val MANUAL_CITY = stringPreferencesKey("manual_city")
        val MANUAL_LAT = doublePreferencesKey("manual_lat")
        val MANUAL_LON = doublePreferencesKey("manual_lon")
        val PREVIEW_WALLPAPER = stringPreferencesKey("preview_wallpaper")

        val CACHED_CITY = stringPreferencesKey("cached_city")
        val CACHED_REGION = stringPreferencesKey("cached_region")
        val CACHED_LAT = doublePreferencesKey("cached_lat")
        val CACHED_LON = doublePreferencesKey("cached_lon")
        val CACHED_UPDATED_AT = longPreferencesKey("cached_updated_at")
        val SCREEN_DRAIN_MA = doublePreferencesKey("screen_drain_ma")
        val SCREEN_DRAIN_UPDATED_AT = longPreferencesKey("screen_drain_updated_at")
        val STEPS_DATE_KEY = stringPreferencesKey("steps_date_key")
        val STEPS_BASELINE_COUNTER = longPreferencesKey("steps_baseline_counter")
        val STEPS_LAST_COUNTER = longPreferencesKey("steps_last_counter")
        val STEPS_TODAY_OFFSET = longPreferencesKey("steps_today_offset")
        val HC_DATE_KEY = stringPreferencesKey("hc_date_key")
        val HC_STEPS = longPreferencesKey("hc_steps")
        val HC_CALORIES = intPreferencesKey("hc_calories")
        val HC_DISTANCE_METERS = doublePreferencesKey("hc_distance_meters")
        val HC_UPDATED_AT = longPreferencesKey("hc_updated_at")
    }

    val configFlow: Flow<WidgetConfig> = context.auraHudDataStore.data
        .map { prefs -> prefs.toWidgetConfig() }
        .distinctUntilChanged()

    suspend fun getConfig(): WidgetConfig = context.auraHudDataStore.data.first().toWidgetConfig()

    suspend fun updateConfig(transform: (WidgetConfig) -> WidgetConfig) {
        context.auraHudDataStore.edit { prefs ->
            val current = prefs.toWidgetConfig()
            val updated = transform(current)
            prefs[Keys.CLOCK_STYLE] = updated.clockStyle.name
            prefs[Keys.TEMP_UNIT] = updated.tempUnit.name
            prefs[Keys.MEMORY_UNIT] = updated.memoryUnit.name
            prefs[Keys.DISTANCE_UNIT] = updated.distanceUnit.name
            prefs[Keys.SURFACE_STYLE] = updated.surfaceStyle.name
            prefs[Keys.TEXT_TONE] = updated.textTone.name
            prefs[Keys.FITNESS_SURFACE_STYLE] = updated.fitnessSurfaceStyle.name
            prefs[Keys.FITNESS_TEXT_TONE] = updated.fitnessTextTone.name
            prefs[Keys.FITNESS_ACCENT_STYLE] = updated.fitnessAccentStyle.name
            prefs[Keys.ACTIVITY_DATA_SOURCE] = updated.activityDataSource.name
            prefs[Keys.SHOW_CLOCK] = updated.showClock
            prefs[Keys.SHOW_LOCATION_SOLAR] = updated.showLocationSolar
            prefs[Keys.SHOW_ALARM] = updated.showAlarm
            prefs[Keys.SHOW_BATTERY] = updated.showBattery
            prefs[Keys.SHOW_MEMORY] = updated.showMemory
            prefs[Keys.SHOW_UPTIME_STORAGE] = updated.showUptimeStorage
            prefs[Keys.TELEMETRY_ORDER] = TelemetryLine.toStorageString(updated.telemetryOrder)

            if (updated.manualCityName != null && updated.manualLatitude != null && updated.manualLongitude != null) {
                prefs[Keys.MANUAL_CITY] = updated.manualCityName
                prefs[Keys.MANUAL_LAT] = updated.manualLatitude
                prefs[Keys.MANUAL_LON] = updated.manualLongitude
            } else {
                prefs.remove(Keys.MANUAL_CITY)
                prefs.remove(Keys.MANUAL_LAT)
                prefs.remove(Keys.MANUAL_LON)
            }

            if (updated.previewWallpaperUri != null) {
                prefs[Keys.PREVIEW_WALLPAPER] = updated.previewWallpaperUri
            } else {
                prefs.remove(Keys.PREVIEW_WALLPAPER)
            }
        }
    }

    suspend fun saveCachedLocation(
        cityName: String?,
        region: String?,
        latitude: Double,
        longitude: Double,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        context.auraHudDataStore.edit { prefs ->
            if (!cityName.isNullOrBlank()) prefs[Keys.CACHED_CITY] = cityName
            if (!region.isNullOrBlank()) prefs[Keys.CACHED_REGION] = region
            prefs[Keys.CACHED_LAT] = latitude
            prefs[Keys.CACHED_LON] = longitude
            prefs[Keys.CACHED_UPDATED_AT] = updatedAtMillis
        }
    }

    suspend fun getCachedLocation(): CachedLocation {
        val prefs = context.auraHudDataStore.data.first()
        return CachedLocation(
            cityName = prefs[Keys.CACHED_CITY],
            region = prefs[Keys.CACHED_REGION],
            latitude = prefs[Keys.CACHED_LAT],
            longitude = prefs[Keys.CACHED_LON],
            updatedAtMillis = prefs[Keys.CACHED_UPDATED_AT] ?: 0L
        )
    }

    suspend fun saveCachedScreenDrain(
        drainMa: Double,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        context.auraHudDataStore.edit { prefs ->
            prefs[Keys.SCREEN_DRAIN_MA] = drainMa
            prefs[Keys.SCREEN_DRAIN_UPDATED_AT] = updatedAtMillis
        }
    }

    suspend fun getCachedScreenDrain(): CachedScreenDrain {
        val prefs = context.auraHudDataStore.data.first()
        return CachedScreenDrain(
            drainMa = prefs[Keys.SCREEN_DRAIN_MA],
            updatedAtMillis = prefs[Keys.SCREEN_DRAIN_UPDATED_AT] ?: 0L
        )
    }

    suspend fun getDailyStepState(): DailyStepState {
        val prefs = context.auraHudDataStore.data.first()
        return DailyStepState(
            dateKey = prefs[Keys.STEPS_DATE_KEY],
            baselineCounter = prefs[Keys.STEPS_BASELINE_COUNTER],
            lastCounter = prefs[Keys.STEPS_LAST_COUNTER],
            todayOffset = prefs[Keys.STEPS_TODAY_OFFSET] ?: 0L
        )
    }

    suspend fun saveDailyStepState(state: DailyStepState) {
        context.auraHudDataStore.edit { prefs ->
            if (state.dateKey != null) {
                prefs[Keys.STEPS_DATE_KEY] = state.dateKey
            } else {
                prefs.remove(Keys.STEPS_DATE_KEY)
            }
            if (state.baselineCounter != null) {
                prefs[Keys.STEPS_BASELINE_COUNTER] = state.baselineCounter
            } else {
                prefs.remove(Keys.STEPS_BASELINE_COUNTER)
            }
            if (state.lastCounter != null) {
                prefs[Keys.STEPS_LAST_COUNTER] = state.lastCounter
            } else {
                prefs.remove(Keys.STEPS_LAST_COUNTER)
            }
            prefs[Keys.STEPS_TODAY_OFFSET] = state.todayOffset
        }
    }

    suspend fun getCachedHealthActivity(): CachedHealthActivity {
        val prefs = context.auraHudDataStore.data.first()
        return CachedHealthActivity(
            dateKey = prefs[Keys.HC_DATE_KEY],
            stepsToday = prefs[Keys.HC_STEPS] ?: 0L,
            caloriesKcal = prefs[Keys.HC_CALORIES] ?: 0,
            distanceMeters = prefs[Keys.HC_DISTANCE_METERS] ?: 0.0,
            updatedAtMillis = prefs[Keys.HC_UPDATED_AT] ?: 0L
        )
    }

    suspend fun saveCachedHealthActivity(
        dateKey: String,
        stepsToday: Long,
        caloriesKcal: Int,
        distanceMeters: Double,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        val safeSteps = stepsToday.coerceAtLeast(0L)
        val safeCalories = caloriesKcal.coerceAtLeast(0)
        val safeDistance = distanceMeters.coerceAtLeast(0.0)
        context.auraHudDataStore.edit { prefs ->
            val unchanged = prefs[Keys.HC_DATE_KEY] == dateKey &&
                prefs[Keys.HC_STEPS] == safeSteps &&
                prefs[Keys.HC_CALORIES] == safeCalories &&
                prefs[Keys.HC_DISTANCE_METERS] == safeDistance &&
                (prefs[Keys.HC_UPDATED_AT] ?: 0L) > 0L
            if (unchanged) return@edit
            prefs[Keys.HC_DATE_KEY] = dateKey
            prefs[Keys.HC_STEPS] = safeSteps
            prefs[Keys.HC_CALORIES] = safeCalories
            prefs[Keys.HC_DISTANCE_METERS] = safeDistance
            prefs[Keys.HC_UPDATED_AT] = updatedAtMillis
        }
    }

    private fun Preferences.toWidgetConfig(): WidgetConfig {
        return WidgetConfig(
            clockStyle = enumValueOrDefault(this[Keys.CLOCK_STYLE], ClockStyle.STANDARD_COLON),
            tempUnit = enumValueOrDefault(this[Keys.TEMP_UNIT], TempUnit.FAHRENHEIT),
            memoryUnit = enumValueOrDefault(this[Keys.MEMORY_UNIT], MemoryUnit.GB),
            distanceUnit = enumValueOrDefault(this[Keys.DISTANCE_UNIT], DistanceUnit.MILES),
            surfaceStyle = enumValueOrDefault(this[Keys.SURFACE_STYLE], SurfaceStyle.TRANSPARENT),
            textTone = enumValueOrDefault(this[Keys.TEXT_TONE], TextTone.PURE_WHITE),
            fitnessSurfaceStyle = enumValueOrDefault(this[Keys.FITNESS_SURFACE_STYLE], SurfaceStyle.FROSTED_GLASS),
            fitnessTextTone = enumValueOrDefault(this[Keys.FITNESS_TEXT_TONE], TextTone.PURE_WHITE),
            fitnessAccentStyle = enumValueOrDefault(this[Keys.FITNESS_ACCENT_STYLE], FitnessAccentStyle.VIVID),
            activityDataSource = enumValueOrDefault(this[Keys.ACTIVITY_DATA_SOURCE], ActivityDataSource.HEALTH_CONNECT),
            showClock = this[Keys.SHOW_CLOCK] ?: true,
            showLocationSolar = this[Keys.SHOW_LOCATION_SOLAR] ?: true,
            showAlarm = this[Keys.SHOW_ALARM] ?: true,
            showBattery = this[Keys.SHOW_BATTERY] ?: true,
            showMemory = this[Keys.SHOW_MEMORY] ?: true,
            showUptimeStorage = this[Keys.SHOW_UPTIME_STORAGE] ?: true,
            telemetryOrder = TelemetryLine.fromStorageString(this[Keys.TELEMETRY_ORDER]),
            manualCityName = this[Keys.MANUAL_CITY],
            manualLatitude = this[Keys.MANUAL_LAT],
            manualLongitude = this[Keys.MANUAL_LON],
            previewWallpaperUri = this[Keys.PREVIEW_WALLPAPER]
        )
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T {
        if (name == null) return default
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }
}
