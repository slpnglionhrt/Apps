package com.example.ui

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TelemetryReader
import com.example.data.WidgetConfigRepository
import com.example.model.ClockStyle
import com.example.model.MemoryUnit
import com.example.model.SurfaceStyle
import com.example.model.TelemetryLine
import com.example.model.TelemetrySnapshot
import com.example.model.TempUnit
import com.example.model.TextTone
import com.example.model.WidgetConfig
import com.example.model.WidgetSizeTier
import com.example.widget.AuraHudWidgetProvider
import com.example.widget.WidgetUpdateWorker
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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

    private val _uiState = MutableStateFlow(AuraHudUiState())
    val uiState: StateFlow<AuraHudUiState> = _uiState.asStateFlow()

    init {
        WidgetUpdateWorker.schedulePeriodic(application)
        observeConfig()
        startLiveTelemetryLoop()
        startClockLoop()
    }

    private fun observeConfig() {
        viewModelScope.launch {
            configRepository.configFlow.collect { config ->
                _uiState.update { it.copy(config = config) }
                refreshNow(requestFreshLocation = false, pushToWidgets = true)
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
                val cfg = _uiState.value.config
                val snapshot = telemetryReader.captureSnapshot(cfg, requestFreshLocation = false)
                val count = queryActiveWidgetCount()
                _uiState.update {
                    it.copy(
                        snapshot = snapshot,
                        activeWidgetCount = count
                    )
                }
                delay(2500L)
            }
        }
    }

    private fun queryActiveWidgetCount(): Int {
        val ctx = getApplication<Application>()
        val manager = AppWidgetManager.getInstance(ctx)
        val ids = manager.getAppWidgetIds(ComponentName(ctx, AuraHudWidgetProvider::class.java))
        return ids.size
    }

    fun refreshNow(requestFreshLocation: Boolean = true, pushToWidgets: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val cfg = configRepository.getConfig()
            val snapshot = telemetryReader.captureSnapshot(cfg, requestFreshLocation)
            val count = queryActiveWidgetCount()
            _uiState.update {
                it.copy(
                    snapshot = snapshot,
                    activeWidgetCount = count,
                    isRefreshing = false
                )
            }
            if (pushToWidgets) {
                WidgetUpdater.updateAllWidgets(getApplication(), requestFreshLocation = false)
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
                WidgetUpdater.updateAllWidgets(getApplication(), requestFreshLocation = false)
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
    fun setSurfaceStyle(style: SurfaceStyle) = updateConfigAndWidgets { it.copy(surfaceStyle = style) }
    fun setTextTone(tone: TextTone) = updateConfigAndWidgets { it.copy(textTone = tone) }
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
            WidgetUpdater.updateAllWidgets(getApplication(), requestFreshLocation = false)
        }
    }
}
