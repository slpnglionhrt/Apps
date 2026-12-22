package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AlarmOff
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TelemetryFormatters
import com.example.model.AlarmTelemetry
import com.example.model.BatteryTelemetry
import com.example.model.ClockStyle
import com.example.model.LocationTelemetry
import com.example.model.MemoryTelemetry
import com.example.model.SolarTelemetry
import com.example.model.SystemTelemetry
import com.example.model.WidgetConfig
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LocationSolarCard(
    location: LocationTelemetry,
    solar: SolarTelemetry,
    config: WidgetConfig,
    onRequestLocationPermission: () -> Unit,
    onOpenManualCityDialog: () -> Unit,
    onUseLiveGps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val use24h = config.clockStyle == ClockStyle.STANDARD_24H
    val animatedSunProgress by animateFloatAsState(
        targetValue = solar.sunProgress.coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "sun_progress"
    )

    HudCard(modifier = modifier.testTag("location_solar_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (location.isLiveLocation) Icons.Outlined.MyLocation else Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "LOCATION & SOLAR",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            StatusPill(
                text = when {
                    location.isLiveLocation -> "Live GPS"
                    config.manualCityName != null -> "Manual City"
                    !location.hasLocationPermission -> "Permission Needed"
                    else -> "Waiting Fix"
                },
                active = location.isLiveLocation || config.manualCityName != null
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = location.cityName ?: "Location Not Set",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        val coordLine = buildString {
            if (!location.region.isNullOrBlank()) append("${location.region} · ")
            if (location.latitude != null && location.longitude != null) {
                append(String.format(Locale.US, "%.3f°, %.3f°", location.latitude, location.longitude))
            } else {
                append("Grant location or pin a city for accurate sunrise/sunset")
            }
        }
        Text(
            text = coordLine,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Solar Horizon Arc Canvas
        val primaryColor = MaterialTheme.colorScheme.primary
        val secondaryColor = MaterialTheme.colorScheme.secondary
        val trackColor = MaterialTheme.colorScheme.outline

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val horizPadding = 24.dp.toPx()
                val arcWidth = size.width - horizPadding * 2f
                val arcHeight = size.height * 1.42f
                val topLeft = Offset(horizPadding, size.height - arcHeight / 2f - 10.dp.toPx())

                // Horizon baseline
                drawLine(
                    color = trackColor.copy(alpha = 0.7f),
                    start = Offset(horizPadding - 8.dp.toPx(), size.height - 10.dp.toPx()),
                    end = Offset(size.width - horizPadding + 8.dp.toPx(), size.height - 10.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )

                // Full solar arc track
                drawArc(
                    color = trackColor.copy(alpha = 0.55f),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(arcWidth, arcHeight),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // Elapsed daylight arc
                if (solar.sunriseMillis != null && animatedSunProgress > 0f) {
                    drawArc(
                        brush = Brush.horizontalGradient(listOf(primaryColor, secondaryColor)),
                        startAngle = 180f,
                        sweepAngle = 180f * animatedSunProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(arcWidth, arcHeight),
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Sun orb marker along elliptical arc
                if (solar.sunriseMillis != null) {
                    val angleRad = PI * (1.0 - animatedSunProgress.toDouble())
                    val cx = topLeft.x + arcWidth / 2f + (arcWidth / 2f) * cos(angleRad).toFloat()
                    val cy = topLeft.y + arcHeight / 2f - (arcHeight / 2f) * sin(angleRad).toFloat()

                    drawCircle(
                        color = primaryColor.copy(alpha = 0.28f),
                        radius = 12.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = if (solar.isDaytime) primaryColor else secondaryColor,
                        radius = 5.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SolarMetricColumn(
                label = "Sunrise",
                value = TelemetryFormatters.formatSolarTimeWithAmPm(solar.sunriseMillis, use24h)
            )
            SolarMetricColumn(
                label = "Daylight",
                value = TelemetryFormatters.formatDaylightDuration(solar.daylightDurationMinutes),
                alignment = Alignment.CenterHorizontally
            )
            SolarMetricColumn(
                label = "Sunset",
                value = TelemetryFormatters.formatSolarTimeWithAmPm(solar.sunsetMillis, use24h),
                alignment = Alignment.End
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!location.hasLocationPermission) {
                FilledTonalButton(
                    onClick = onRequestLocationPermission,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("grant_location_button")
                ) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enable Live City", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else if (config.manualCityName != null) {
                FilledTonalButton(
                    onClick = onUseLiveGps,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("use_live_gps_button")
                ) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use Live GPS", maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onOpenManualCityDialog,
                modifier = Modifier
                    .weight(1f)
                    .testTag("set_manual_city_button")
            ) {
                Icon(Icons.Rounded.EditLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (config.manualCityName != null) "Change City" else "Pin City", maxLines = 1)
            }
        }
    }
}

@Composable
private fun SolarMetricColumn(
    label: String,
    value: String,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun AlarmStatusCard(
    alarm: AlarmTelemetry,
    onOpenSystemAlarms: () -> Unit,
    modifier: Modifier = Modifier
) {
    HudCard(modifier = modifier.testTag("alarm_status_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (alarm.isSet) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (alarm.isSet) Icons.Outlined.Alarm else Icons.Outlined.AlarmOff,
                        contentDescription = null,
                        tint = if (alarm.isSet) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column {
                    Text(
                        text = "NEXT ALARM",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (alarm.isSet) alarm.formattedShort else "Alarm Off / Not Set",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (alarm.isSet && alarm.relativeCountdown != null) {
                        Text(
                            text = "Rings ${alarm.relativeCountdown}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onOpenSystemAlarms,
                modifier = Modifier.testTag("open_alarms_button")
            ) {
                Text("Alarms")
            }
        }
    }
}

@Composable
fun BatteryChargingCard(
    battery: BatteryTelemetry,
    config: WidgetConfig,
    modifier: Modifier = Modifier
) {
    val use24h = config.clockStyle == ClockStyle.STANDARD_24H
    val animatedLevel by animateFloatAsState(
        targetValue = (battery.percent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(600),
        label = "battery_arc"
    )
    val ringColor = when {
        battery.isCharging -> MaterialTheme.colorScheme.primary
        battery.percent <= 20 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
    val trackColor = MaterialTheme.colorScheme.outline

    HudCard(modifier = modifier.testTag("battery_charging_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (battery.isCharging) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryStd,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "BATTERY & CHARGING",
                    style = MaterialTheme.typography.labelSmall,
                    color = ringColor
                )
            }
            StatusPill(
                text = if (battery.isCharging) "${battery.chargeSource.label} · ${battery.chargingSpeedLabel}" else "On Battery",
                active = battery.isCharging
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Live circular charge ring
            Box(
                modifier = Modifier.size(76.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val stroke = 7.dp.toPx()
                    drawArc(
                        color = trackColor.copy(alpha = 0.45f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedLevel,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${battery.percent}%",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (battery.isCharging) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Charging",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricKeyValueRow(
                    icon = Icons.Outlined.Smartphone,
                    label = "Est. Screen Time",
                    value = TelemetryFormatters.formatScreenTime(battery.estimatedScreenTimeMillis)?.let { "$it SoT" } ?: "--"
                )
                MetricKeyValueRow(
                    icon = Icons.Outlined.Thermostat,
                    label = "Temperature",
                    value = TelemetryFormatters.formatTemperature(battery, config.tempUnit)
                )
                MetricKeyValueRow(
                    icon = Icons.Rounded.Bolt,
                    label = "Voltage / Health",
                    value = String.format(Locale.US, "%.2fV · %s", battery.voltageVolts, battery.healthLabel)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Charging Speed & Estimated Completion strip
        Surface(
            color = if (battery.isCharging) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (battery.isCharging) {
                    val speedValue = buildString {
                        if (battery.chargingWatts != null && battery.chargingWatts > 0.2) {
                            append(String.format(Locale.US, "%.1f W", battery.chargingWatts))
                        }
                        if (battery.currentNowMa != null && battery.currentNowMa > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("${battery.currentNowMa} mA")
                        }
                        if (isEmpty()) append("${battery.chargeSource.label} Charging")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Charging Speed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = speedValue,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Estimated Completion",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (battery.isFull || battery.percent >= 100) {
                                "Fully Charged"
                            } else {
                                TelemetryFormatters.formatChargeEta(
                                    battery.estimatedRemainingMillis,
                                    battery.estimatedCompletionMillis,
                                    use24h
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                } else {
                    val estScreen = TelemetryFormatters.formatScreenTime(battery.estimatedScreenTimeMillis)
                    if (estScreen != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Estimated Screen-On Time",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$estScreen left",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    val drawText = battery.screenOnDrainMa?.let { "Based on ~$it mA active screen draw" }
                        ?: "Plug in a charger to display live Wattage, mA speed, and estimated full-charge time."
                    Text(
                        text = drawText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MemorySystemCard(
    memory: MemoryTelemetry,
    system: SystemTelemetry,
    modifier: Modifier = Modifier
) {
    val animatedUsedRatio by animateFloatAsState(
        targetValue = memory.usedPercent.coerceIn(0.02f, 1f),
        animationSpec = tween(600),
        label = "ram_bar"
    )

    val usedGb = TelemetryFormatters.bytesToGb(memory.usedBytes)
    val availGb = TelemetryFormatters.bytesToGb(memory.availableBytes)
    val totalGb = TelemetryFormatters.bytesToGb(memory.totalBytes)
    val usedMb = TelemetryFormatters.bytesToMb(memory.usedBytes)
    val availMb = TelemetryFormatters.bytesToMb(memory.availableBytes)

    HudCard(modifier = modifier.testTag("memory_system_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "MEMORY & SYSTEM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            StatusPill(
                text = if (memory.isLowMemory) "Low RAM" else "${(memory.usedPercent * 100).toInt()}% Used",
                active = !memory.isLowMemory
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Segmented RAM bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedUsedRatio)
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.secondary,
                                MaterialTheme.colorScheme.primary
                            )
                        )
                    )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Used RAM",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "%.2f GB", usedGb),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$usedMb MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "%.1f GB", totalGb),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Available",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = String.format(Locale.US, "%.2f GB", availGb),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "$availMb MB free",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "UT ${TelemetryFormatters.formatUptime(system.uptimeMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = TelemetryFormatters.formatStorageLine(system),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MetricKeyValueRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(22.dp)),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            content()
        }
    }
}

@Composable
private fun StatusPill(
    text: String,
    active: Boolean
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
