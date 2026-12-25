package com.example.ui

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityTracker
import com.example.data.HealthConnectReader
import com.example.data.TelemetryReader
import com.example.data.WidgetConfigRepository
import com.example.model.ActivityDataSource
import com.example.model.ClockStyle
import com.example.model.DistanceUnit
import com.example.model.FitnessAccentStyle
import com.example.model.MemoryUnit
import com.example.model.SurfaceStyle
import com.example.model.TelemetryLine
import com.example.model.TelemetrySnapshot
import com.example.model.TempUnit
import com.example.model.TextTone
import com.example.model.WidgetConfig
import com.example.model.WidgetSizeTier
import com.example.widget.AuraFitnessWidgetProvider
import com.example.widget.AuraHudWidgetProvider
import com.example.widget.WidgetUpdateWorker
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AuraHudUiState(
    val snapshot: TelemetrySnapshot? = null,
    val config: WidgetConfig = WidgetConfig(),
    val selectedPreviewTier: WidgetSizeTier = WidgetSizeTier.EXPANDED,
    val nowMillis: Long = System.currentTimeMillis(),
    val activeWidgetCount: Int = 0,
    val isRefreshing: Boolean = false,
    val isSearchingCity: Boolean = false,
    val citySearchError: String? = null,
    val statusBanner: String? = null
)

class AuraHudViewModel(application: Application) : AndroidViewModel(application) {

    private val configRepository = WidgetConfigRepository(application)
    private val telemetryReader = TelemetryReader(application, configRepository)
    private var stepSensorListener: SensorEventListener? = null
    @Volatile
    private var hasLoadedInitialConfig = false
    private var hasHandledFirstResume = false

    private val _uiState = MutableStateFlow(AuraHudUiState())
    val uiState: StateFlow<AuraHudUiState> = _uiState.asStateFlow()

    init {
        WidgetUpdateWorker.schedulePeriodic(application)
        observeConfig()
        registerLiveStepSensor()
        startLiveTelemetryLoop()
        startClockLoop()
    }

    private fun registerLiveStepSensor() {
        unregisterLiveStepSensor()
        val app = getApplication<Application>()
        if (!ActivityTracker.hasActivityPermission(app)) return
        val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val rawCounter = event?.values?.firstOrNull()?.toLong() ?: return
                val currentConfig = _uiState.value.config
                if (currentConfig.activityDataSource != ActivityDataSource.DEVICE_SENSOR) return
                viewModelScope.launch {
                    val activity = ActivityTracker.recordLiveSensorCounter(app, configRepository, rawCounter)
                    _uiState.update { state ->
                        val currentSnap = state.snapshot ?: return@update state
                        state.copy(snapshot = currentSnap.copy(activity = activity))
                    }
                    withContext(Dispatchers.IO) {
                        WidgetUpdater.pushFitnessSnapshotToWidgets(app, activity, currentConfig)
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (runCatching { sensorManager.registerListener(listener, stepSensor, SensorManager.SENSOR_DELAY_UI) }.getOrDefault(false)) {
            stepSensorListener = listener
        }
    }

    private fun unregisterLiveStepSensor() {
        val listener = stepSensorListener ?: return
        stepSensorListener = null
        val sensorManager = getApplication<Application>().getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        runCatching { sensorManager?.unregisterListener(listener) }
    }

    override fun onCleared() {
        unregisterLiveStepSensor()
        super.onCleared()
    }

    private fun observeConfig() {
        viewModelScope.launch {
            var previousConfig: WidgetConfig? = null
            configRepository.configFlow.collect { config ->
                val prev = previousConfig
                previousConfig = config
                hasLoadedInitialConfig = true

                _uiState.update { it.copy(config = config) }

                val dataSourceChanged = prev != null && prev.activityDataSource != config.activityDataSource
                val locationOverrideChanged = prev != null && (
                    prev.manualCityName != config.manualCityName ||
                        prev.manualLatitude != config.manualLatitude ||
                        prev.manualLongitude != config.manualLongitude
                    )
                val currentSnapshot = _uiState.value.snapshot

                if (prev == null || currentSnapshot == null || dataSourceChanged || locationOverrideChanged) {
                    refreshNow(
                        requestFreshLocation = false,
                        pushToWidgets = true,
                        forceActivityRefresh = prev == null || dataSourceChanged
                    )
                } else {
                    // Pure appearance, layout, or unit update (including 3x1 Metric Icon Accents,
                    // surface, typography, and distance units): re-render home widgets immediately
                    // from the current snapshot without re-querying Health Connect.
                    withContext(Dispatchers.IO) {
                        WidgetUpdater.pushSnapshotToWidgets(getApplication(), currentSnapshot, config)
                    }
                }
            }
        }
    }

    private fun startClockLoop() {
        viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(nowMillis = System.currentTimeMillis()) }
                delay(1000L)
            }
        }
    }

    private fun startLiveTelemetryLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(2500L)
                if (!hasLoadedInitialConfig) continue
                val cfg = _uiState.value.config
                val snapshot = telemetryReader.captureSnapshot(
                    config = cfg,
                    requestFreshLocation = false,
                    forceActivityRefresh = false
                )
                val count = queryActiveWidgetCount()
                _uiState.update {
                    it.copy(
                        snapshot = snapshot,
                        activeWidgetCount = count
                    )
                }
            }
        }
    }

    private fun queryActiveWidgetCount(): Int {
        val ctx = getApplication<Application>()
        val manager = AppWidgetManager.getInstance(ctx)
        val hudIds = manager.getAppWidgetIds(ComponentName(ctx, AuraHudWidgetProvider::class.java))
        val fitnessIds = manager.getAppWidgetIds(ComponentName(ctx, AuraFitnessWidgetProvider::class.java))
        return hudIds.size + fitnessIds.size
    }

    fun onAppResumed() {
        if (!hasHandledFirstResume) {
            hasHandledFirstResume = true
            return
        }
        if (!hasLoadedInitialConfig) return
        if (_uiState.value.config.activityDataSource == ActivityDataSource.HEALTH_CONNECT) {
            refreshNow(
                requestFreshLocation = false,
                pushToWidgets = true,
                forceActivityRefresh = true
            )
        }
    }

    fun refreshNow(
        requestFreshLocation: Boolean = true,
        pushToWidgets: Boolean = true,
        forceActivityRefresh: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            if (forceActivityRefresh) {
                HealthConnectReader.invalidateCache()
            }
            val cfg = configRepository.getConfig()
            val snapshot = telemetryReader.captureSnapshot(
                config = cfg,
                requestFreshLocation = requestFreshLocation,
                forceActivityRefresh = forceActivityRefresh
            )
            val count = queryActiveWidgetCount()
            _uiState.update {
                it.copy(
                    snapshot = snapshot,
                    activeWidgetCount = count,
                    isRefreshing = false
                )
            }
            if (pushToWidgets) {
                withContext(Dispatchers.IO) {
                    WidgetUpdater.pushSnapshotToWidgets(getApplication(), snapshot, cfg)
                }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            viewModelScope.launch {
                // Clear manual override when user actively grants live location
                configRepository.updateConfig {
                    it.copy(manualCityName = null, manualLatitude = null, manualLongitude = null)
                }
                refreshNow(requestFreshLocation = true, pushToWidgets = true)
            }
        } else {
            _uiState.update {
                it.copy(statusBanner = "Location denied. You can still set a manual city for sunrise & sunset.")
            }
        }
    }

    fun onActivityPermissionResult(granted: Boolean) {
        if (granted) {
            registerLiveStepSensor()
            refreshNow(requestFreshLocation = false, pushToWidgets = true, forceActivityRefresh = true)
            _uiState.update {
                it.copy(statusBanner = "Device step sensor enabled for your 3×1 Activity widget.")
            }
        } else {
            _uiState.update {
                it.copy(statusBanner = "Physical activity permission is needed to use the device step sensor.")
            }
        }
    }

    fun onHealthConnectPermissionsResult(grantedPermissions: Set<String>) {
        val hasCore = grantedPermissions.any { it in HealthConnectReader.FOREGROUND_PERMISSIONS }
        val hasBg = HealthConnectReader.READ_BACKGROUND_PERMISSION in grantedPermissions
        HealthConnectReader.invalidateCache()
        refreshNow(requestFreshLocation = false, pushToWidgets = true, forceActivityRefresh = true)
        val message = when {
            hasCore && hasBg -> "Health Connect linked with background widget sync."
            hasCore -> "Health Connect connected for your 3×1 Activity widget."
            else -> "Health Connect access not granted. You can grant it anytime or switch to Device Sensor."
        }
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun searchAndSetManualCity(cityQuery: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingCity = true, citySearchError = null) }
            val resolved = telemetryReader.resolveCityByName(cityQuery)
            if (resolved != null) {
                val (name, lat, lon) = resolved
                configRepository.updateConfig {
                    it.copy(
                        manualCityName = name,
                        manualLatitude = lat,
                        manualLongitude = lon
                    )
                }
                _uiState.update {
                    it.copy(
                        isSearchingCity = false,
                        citySearchError = null,
                        statusBanner = "City pinned to $name"
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isSearchingCity = false,
                        citySearchError = "Could not find \"$cityQuery\". Try including state or country."
                    )
                }
            }
        }
    }

    fun clearManualCity() {
        viewModelScope.launch {
            configRepository.updateConfig {
                it.copy(manualCityName = null, manualLatitude = null, manualLongitude = null)
            }
            refreshNow(requestFreshLocation = true, pushToWidgets = true)
        }
    }

    fun selectPreviewTier(tier: WidgetSizeTier) {
        _uiState.update { it.copy(selectedPreviewTier = tier) }
    }

    fun setClockStyle(style: ClockStyle) = updateConfigAndWidgets { it.copy(clockStyle = style) }
    fun setTempUnit(unit: TempUnit) = updateConfigAndWidgets { it.copy(tempUnit = unit) }
    fun setMemoryUnit(unit: MemoryUnit) = updateConfigAndWidgets { it.copy(memoryUnit = unit) }
    fun setDistanceUnit(unit: DistanceUnit) = updateConfigAndWidgets { it.copy(distanceUnit = unit) }
    fun setSurfaceStyle(style: SurfaceStyle) = updateConfigAndWidgets { it.copy(surfaceStyle = style) }
    fun setTextTone(tone: TextTone) = updateConfigAndWidgets { it.copy(textTone = tone) }
    fun setFitnessSurfaceStyle(style: SurfaceStyle) = updateConfigAndWidgets { it.copy(fitnessSurfaceStyle = style) }
    fun setFitnessTextTone(tone: TextTone) = updateConfigAndWidgets { it.copy(fitnessTextTone = tone) }
    fun setFitnessAccentStyle(style: FitnessAccentStyle) = updateConfigAndWidgets { it.copy(fitnessAccentStyle = style) }
    fun setActivityDataSource(source: ActivityDataSource) {
        updateConfigAndWidgets { it.copy(activityDataSource = source) }
        if (source == ActivityDataSource.DEVICE_SENSOR) {
            registerLiveStepSensor()
        }
    }
    fun setShowClock(show: Boolean) = updateConfigAndWidgets { it.copy(showClock = show) }
    fun setShowLocationSolar(show: Boolean) = updateConfigAndWidgets { it.copy(showLocationSolar = show) }
    fun setShowAlarm(show: Boolean) = updateConfigAndWidgets { it.copy(showAlarm = show) }
    fun setShowBattery(show: Boolean) = updateConfigAndWidgets { it.copy(showBattery = show) }
    fun setShowMemory(show: Boolean) = updateConfigAndWidgets { it.copy(showMemory = show) }
    fun setShowUptimeStorage(show: Boolean) = updateConfigAndWidgets { it.copy(showUptimeStorage = show) }
    fun setPreviewWallpaperUri(uri: String?) = updateConfigAndWidgets { it.copy(previewWallpaperUri = uri) }

    fun moveTelemetryLine(fromIndex: Int, toIndex: Int) = updateConfigAndWidgets { config ->
        val ordered = TelemetryLine.normalize(config.telemetryOrder).toMutableList()
        if (fromIndex in ordered.indices && toIndex in ordered.indices && fromIndex != toIndex) {
            val moved = ordered.removeAt(fromIndex)
            ordered.add(toIndex, moved)
        }
        config.copy(telemetryOrder = ordered)
    }

    fun resetTelemetryOrder() = updateConfigAndWidgets { config ->
        config.copy(telemetryOrder = TelemetryLine.DEFAULT_ORDER)
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun clearCitySearchError() {
        _uiState.update { it.copy(citySearchError = null) }
    }

    private fun updateConfigAndWidgets(transform: (WidgetConfig) -> WidgetConfig) {
        viewModelScope.launch {
            configRepository.updateConfig(transform)
        }
    }
}
