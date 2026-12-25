package com.example.ui

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.HealthConnectReader
import com.example.model.ActivityDataSource
import com.example.model.ActivityTelemetry
import com.example.model.HealthConnectStatus
import com.example.ui.components.ActivityTelemetryCard
import com.example.ui.components.AlarmStatusCard
import com.example.ui.components.BatteryChargingCard
import com.example.ui.components.CustomizePanel
import com.example.ui.components.FitnessWidgetPreviewCard
import com.example.ui.components.LiveWidgetPreviewStage
import com.example.ui.components.LocationSolarCard
import com.example.ui.components.MemorySystemCard
import com.example.widget.AuraFitnessWidgetProvider
import com.example.widget.AuraHudWidgetProvider
import kotlinx.coroutines.launch

private enum class HudTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    STUDIO(R.string.tab_studio, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TELEMETRY(R.string.tab_telemetry, Icons.Filled.Sensors, Icons.Outlined.Sensors),
    CUSTOMIZE(R.string.tab_customize, Icons.Filled.Tune, Icons.Outlined.Tune)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuraHudApp(
    openToCustomize: Boolean = false,
    viewModel: AuraHudViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var currentTab by rememberSaveable {
        mutableStateOf(if (openToCustomize) HudTab.CUSTOMIZE else HudTab.STUDIO)
    }
    var showPinInstructionsDialog by rememberSaveable { mutableStateOf(false) }
    var showManualCityDialog by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = currentTab != HudTab.STUDIO) {
        currentTab = HudTab.STUDIO
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onLocationPermissionResult(granted)
    }

    val activityPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onActivityPermissionResult(granted)
    }

    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { grantedPermissions ->
        viewModel.onHealthConnectPermissionsResult(grantedPermissions)
    }

    val onRequestActivityPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            activityPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            viewModel.onActivityPermissionResult(true)
        }
    }

    val onInstallHealthConnect: () -> Unit = {
        runCatching {
            context.startActivity(HealthConnectReader.buildInstallOrUpdateIntent())
        }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("Open Google Play Store to install or update Health Connect.")
            }
        }
    }

    val onOpenHealthConnectSettings: () -> Unit = {
        runCatching {
            context.startActivity(HealthConnectReader.buildOpenHealthConnectSettingsIntent())
        }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("Open Settings → Health Connect to manage permissions.")
            }
        }
    }

    val onConnectHealthConnect: () -> Unit = {
        when (HealthConnectReader.getStatus(context)) {
            HealthConnectStatus.AVAILABLE -> {
                val permissions = HealthConnectReader.getPermissionsToRequest(context)
                runCatching {
                    healthConnectPermissionLauncher.launch(permissions)
                }.onFailure {
                    onOpenHealthConnectSettings()
                }
            }
            HealthConnectStatus.UPDATE_REQUIRED -> onInstallHealthConnect()
            HealthConnectStatus.UNAVAILABLE -> {
                scope.launch {
                    snackbarHostState.showSnackbar("Health Connect is unavailable on this device. Switch to Device Sensor in Customize.")
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.setPreviewWallpaperUri(uri.toString())
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    val onPinWidgetClick: () -> Unit = {
        val pinned = requestPinAuraHudWidget(context)
        if (pinned) {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.pin_widget_requested))
            }
        } else {
            showPinInstructionsDialog = true
        }
    }

    val onPinFitnessWidgetClick: () -> Unit = {
        val pinned = requestPinFitnessWidget(context)
        if (pinned) {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.pin_fitness_widget_requested))
            }
        } else {
            showPinInstructionsDialog = true
        }
    }

    val onOpenAlarms: () -> Unit = {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("No system Clock app found to open alarms.")
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                val subtitle = if (uiState.activeWidgetCount > 0) {
                                    "${uiState.activeWidgetCount} active home widget${if (uiState.activeWidgetCount > 1) "s" else ""}"
                                } else {
                                    "Resizable Home Telemetry HUD"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("auto_sync_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Eco,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Auto-Sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        HudTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        HudTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        when (currentTab) {
                            HudTab.STUDIO -> {
                                // Location permission gentle prompt banner if needed
                                val loc = uiState.snapshot?.location
                                if (loc != null && !loc.hasLocationPermission && uiState.config.manualCityName == null) {
                                    item(key = "location_banner") {
                                        LocationAccessCallout(
                                            onGrantClick = {
                                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                            },
                                            onManualClick = { showManualCityDialog = true }
                                        )
                                    }
                                }

                                item(key = "preview_stage") {
                                    LiveWidgetPreviewStage(
                                        snapshot = uiState.snapshot,
                                        config = uiState.config,
                                        nowMillis = uiState.nowMillis,
                                        selectedTier = uiState.selectedPreviewTier,
                                        onSelectTier = viewModel::selectPreviewTier,
                                        onPickWallpaper = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onResetWallpaper = { viewModel.setPreviewWallpaperUri(null) }
                                    )
                                }

                                item(key = "pin_cta") {
                                    Button(
                                        onClick = onPinWidgetClick,
                                        shape = RoundedCornerShape(18.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .testTag("pin_widget_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.AddToHomeScreen,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(R.string.pin_widget_button),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                }

                                item(key = "fitness_3x1_preview") {
                                    FitnessWidgetPreviewCard(
                                        activity = uiState.snapshot?.activity ?: ActivityTelemetry(),
                                        config = uiState.config,
                                        onPinFitnessWidget = onPinFitnessWidgetClick,
                                        onConnectHealthConnect = onConnectHealthConnect,
                                        onInstallHealthConnect = onInstallHealthConnect,
                                        onRequestDeviceSensorPermission = onRequestActivityPermission,
                                        onSwitchToDeviceSensor = {
                                            viewModel.setActivityDataSource(ActivityDataSource.DEVICE_SENSOR)
                                        }
                                    )
                                }

                                val snap = uiState.snapshot
                                if (snap != null) {
                                    item(key = "studio_battery") {
                                        BatteryChargingCard(
                                            battery = snap.battery,
                                            config = uiState.config
                                        )
                                    }
                                    item(key = "studio_alarm") {
                                        AlarmStatusCard(
                                            alarm = snap.alarm,
                                            onOpenSystemAlarms = onOpenAlarms
                                        )
                                    }
                                }
                            }

                            HudTab.TELEMETRY -> {
                                val snap = uiState.snapshot
                                if (snap == null) {
                                    item(key = "loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 48.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                } else {
                                    item(key = "activity") {
                                        ActivityTelemetryCard(
                                            activity = snap.activity,
                                            config = uiState.config,
                                            onConnectHealthConnect = onConnectHealthConnect,
                                            onInstallHealthConnect = onInstallHealthConnect,
                                            onRequestDeviceSensorPermission = onRequestActivityPermission,
                                            onOpenHealthConnectSettings = onOpenHealthConnectSettings
                                        )
                                    }
                                    item(key = "loc_solar") {
                                        LocationSolarCard(
                                            location = snap.location,
                                            solar = snap.solar,
                                            config = uiState.config,
                                            onRequestLocationPermission = {
                                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                            },
                                            onOpenManualCityDialog = { showManualCityDialog = true },
                                            onUseLiveGps = viewModel::clearManualCity
                                        )
                                    }
                                    item(key = "alarm") {
                                        AlarmStatusCard(
                                            alarm = snap.alarm,
                                            onOpenSystemAlarms = onOpenAlarms
                                        )
                                    }
                                    item(key = "battery") {
                                        BatteryChargingCard(
                                            battery = snap.battery,
                                            config = uiState.config
                                        )
                                    }
                                    item(key = "memory") {
                                        MemorySystemCard(
                                            memory = snap.memory,
                                            system = snap.system
                                        )
                                    }
                                }
                            }

                            HudTab.CUSTOMIZE -> {
                                item(key = "customize_preview") {
                                    LiveWidgetPreviewStage(
                                        snapshot = uiState.snapshot,
                                        config = uiState.config,
                                        nowMillis = uiState.nowMillis,
                                        selectedTier = uiState.selectedPreviewTier,
                                        onSelectTier = viewModel::selectPreviewTier,
                                        onPickWallpaper = {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onResetWallpaper = { viewModel.setPreviewWallpaperUri(null) }
                                    )
                                }
                                item(key = "customize_controls") {
                                    CustomizePanel(
                                        config = uiState.config,
                                        activity = uiState.snapshot?.activity ?: ActivityTelemetry(),
                                        onClockStyleChange = viewModel::setClockStyle,
                                        onTempUnitChange = viewModel::setTempUnit,
                                        onMemoryUnitChange = viewModel::setMemoryUnit,
                                        onDistanceUnitChange = viewModel::setDistanceUnit,
                                        onSurfaceStyleChange = viewModel::setSurfaceStyle,
                                        onTextToneChange = viewModel::setTextTone,
                                        onFitnessSurfaceStyleChange = viewModel::setFitnessSurfaceStyle,
                                        onFitnessTextToneChange = viewModel::setFitnessTextTone,
                                        onFitnessAccentStyleChange = viewModel::setFitnessAccentStyle,
                                        onActivityDataSourceChange = viewModel::setActivityDataSource,
                                        onShowClockChange = viewModel::setShowClock,
                                        onShowLocationSolarChange = viewModel::setShowLocationSolar,
                                        onShowAlarmChange = viewModel::setShowAlarm,
                                        onShowBatteryChange = viewModel::setShowBattery,
                                        onShowMemoryChange = viewModel::setShowMemory,
                                        onShowUptimeStorageChange = viewModel::setShowUptimeStorage,
                                        onMoveTelemetryLine = viewModel::moveTelemetryLine,
                                        onResetTelemetryOrder = viewModel::resetTelemetryOrder
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinInstructionsDialog) {
        AlertDialog(
            onDismissRequest = { showPinInstructionsDialog = false },
            icon = { Icon(Icons.Rounded.Widgets, contentDescription = null) },
            title = { Text(stringResource(R.string.pin_widget_manual_title)) },
            text = { Text(stringResource(R.string.pin_widget_manual_body)) },
            confirmButton = {
                TextButton(
                    onClick = { showPinInstructionsDialog = false },
                    modifier = Modifier.testTag("pin_dialog_dismiss")
                ) {
                    Text(stringResource(R.string.action_got_it))
                }
            }
        )
    }

    if (showManualCityDialog) {
        ManualCityDialog(
            initialCity = uiState.config.manualCityName.orEmpty(),
            isSearching = uiState.isSearchingCity,
            errorMessage = uiState.citySearchError,
            onDismiss = {
                viewModel.clearCitySearchError()
                showManualCityDialog = false
            },
            onConfirm = { query ->
                viewModel.searchAndSetManualCity(query) {
                    showManualCityDialog = false
                }
            }
        )
    }
}

@Composable
private fun LocationAccessCallout(
    onGrantClick: () -> Unit,
    onManualClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Column {
                    Text(
                        text = "Enable Real-Time City & Solar Times",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Allow approximate location for automatic city name, sunrise, and sunset — or pin a city manually.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onGrantClick,
                    modifier = Modifier.testTag("banner_enable_location_button")
                ) {
                    Text(stringResource(R.string.action_grant_location))
                }
                TextButton(
                    onClick = onManualClick,
                    modifier = Modifier.testTag("banner_manual_city_button")
                ) {
                    Text(stringResource(R.string.action_set_manual_city))
                }
            }
        }
    }
}

@Composable
private fun ManualCityDialog(
    initialCity: String,
    isSearching: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var cityInput by rememberSaveable { mutableStateOf(initialCity) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pin a City") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a city name (e.g., Garden Grove, CA or Tokyo) to calculate exact local sunrise and sunset.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text("City name") },
                    singleLine = true,
                    isError = errorMessage != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_city_input")
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(cityInput) },
                enabled = !isSearching && cityInput.isNotBlank(),
                modifier = Modifier.testTag("manual_city_save_button")
            ) {
                if (isSearching) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Save City")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun requestPinAuraHudWidget(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val appWidgetManager = AppWidgetManager.getInstance(context)
    if (!appWidgetManager.isRequestPinAppWidgetSupported) return false

    val provider = ComponentName(context, AuraHudWidgetProvider::class.java)
    val callbackIntent = Intent(context, AuraHudWidgetProvider::class.java).apply {
        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
    }
    val successCallback = PendingIntent.getBroadcast(
        context,
        2001,
        callbackIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return appWidgetManager.requestPinAppWidget(provider, null, successCallback)
}

private fun requestPinFitnessWidget(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    val appWidgetManager = AppWidgetManager.getInstance(context)
    if (!appWidgetManager.isRequestPinAppWidgetSupported) return false

    val provider = ComponentName(context, AuraFitnessWidgetProvider::class.java)
    val callbackIntent = Intent(context, AuraFitnessWidgetProvider::class.java).apply {
        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
    }
    val successCallback = PendingIntent.getBroadcast(
        context,
        2002,
        callbackIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    return appWidgetManager.requestPinAppWidget(provider, null, successCallback)
}
