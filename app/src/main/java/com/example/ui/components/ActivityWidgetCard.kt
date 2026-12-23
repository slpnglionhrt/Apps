package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ActivityTracker
import com.example.data.TelemetryFormatters
import com.example.model.ActivityDataSource
import com.example.model.ActivityTelemetry
import com.example.model.DistanceUnit
import com.example.model.FitnessAccentStyle
import com.example.model.HealthConnectStatus
import com.example.model.SurfaceStyle
import com.example.model.TextTone
import com.example.model.WidgetConfig
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily

@Composable
fun FitnessWidgetPreviewCard(
    activity: ActivityTelemetry,
    config: WidgetConfig,
    onPinFitnessWidget: () -> Unit,
    onConnectHealthConnect: () -> Unit,
    onInstallHealthConnect: () -> Unit,
    onRequestDeviceSensorPermission: () -> Unit,
    onSwitchToDeviceSensor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHealthConnect = config.activityDataSource == ActivityDataSource.HEALTH_CONNECT

    HudCard(modifier = modifier.testTag("fitness_widget_preview_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "3×1 ACTIVITY BAR WIDGET",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Steps, Calories & Distance",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = "${config.activityDataSource.label} · 3×1",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Fitness3x1PreviewStage(
            activity = activity,
            config = config
        )

        val statusHint = when {
            isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UPDATE_REQUIRED ->
                "Install or update Google Health Connect to sync daily steps, calories, and distance."
            isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UNAVAILABLE ->
                "Health Connect is not available on this device. Switch to the built-in device step sensor instead."
            isHealthConnect && !activity.hasPermission ->
                "Connect Google Health Connect to display your synced steps, calories burned, and distance."
            isHealthConnect && activity.hasPermission && activity.supportsBackgroundRead && !activity.hasBackgroundPermission ->
                "Health Connect is linked. Allow background sync so the 3×1 widget updates automatically."
            !isHealthConnect && !activity.hasPermission ->
                "Grant physical activity access to read your device's hardware step counter."
            !isHealthConnect && !activity.hasStepSensor ->
                "No hardware step sensor detected on this device."
            else -> null
        }

        if (statusHint != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = statusHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UPDATE_REQUIRED -> {
                    OutlinedButton(
                        onClick = onInstallHealthConnect,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("install_health_connect_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_install_health_connect),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UNAVAILABLE -> {
                    OutlinedButton(
                        onClick = onSwitchToDeviceSensor,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("switch_device_sensor_button")
                    ) {
                        Text(
                            text = "Use Device Sensor",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                isHealthConnect && !activity.hasPermission -> {
                    OutlinedButton(
                        onClick = onConnectHealthConnect,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("connect_health_connect_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_connect_health_connect),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                isHealthConnect && activity.supportsBackgroundRead && !activity.hasBackgroundPermission -> {
                    OutlinedButton(
                        onClick = onConnectHealthConnect,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("enable_bg_health_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_enable_bg_health),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                !isHealthConnect && !activity.hasPermission -> {
                    OutlinedButton(
                        onClick = onRequestDeviceSensorPermission,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("grant_activity_permission_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_grant_activity),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onPinFitnessWidget,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("pin_fitness_widget_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.AddToHomeScreen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.pin_fitness_widget_button),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun Fitness3x1PreviewStage(
    activity: ActivityTelemetry,
    config: WidgetConfig,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF162822),
                        Color(0xFF28483B),
                        Color(0xFF14241E)
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Fitness3x1PreviewSurface(
            activity = activity,
            config = config,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .height(68.dp)
                .testTag("fitness_3x1_preview_surface")
        )
    }
}

@Composable
fun Fitness3x1PreviewSurface(
    activity: ActivityTelemetry,
    config: WidgetConfig,
    modifier: Modifier = Modifier
) {
    val bgColor = when (config.fitnessSurfaceStyle) {
        SurfaceStyle.TRANSPARENT -> Color.Transparent
        SurfaceStyle.FROSTED_GLASS -> Color(0x6E0E1916)
        SurfaceStyle.OBSIDIAN -> Color(0xDE0B1412)
        SurfaceStyle.LIGHT_GLASS -> Color(0xD8F2F6F4)
    }
    val borderColor = when (config.fitnessSurfaceStyle) {
        SurfaceStyle.TRANSPARENT -> Color.White.copy(alpha = 0.16f)
        SurfaceStyle.FROSTED_GLASS -> Color.White.copy(alpha = 0.24f)
        SurfaceStyle.OBSIDIAN -> Color(0x45B9E0CE)
        SurfaceStyle.LIGHT_GLASS -> Color.White.copy(alpha = 0.58f)
    }
    val primaryText = when (config.fitnessTextTone) {
        TextTone.PURE_WHITE -> Color.White
        TextTone.WARM_IVORY -> Color(0xFFFFF4DF)
        TextTone.INK_DARK -> Color(0xFF14211D)
    }
    val secondaryText = when (config.fitnessTextTone) {
        TextTone.PURE_WHITE -> Color.White.copy(alpha = 0.88f)
        TextTone.WARM_IVORY -> Color(0xFFF6E5C5).copy(alpha = 0.88f)
        TextTone.INK_DARK -> Color(0xFF1A2A25).copy(alpha = 0.84f)
    }
    val isDarkText = config.fitnessTextTone == TextTone.INK_DARK
    val dividerColor = if (isDarkText) {
        Color(0x3314211D)
    } else {
        Color(0x38FFFFFF)
    }
    val (stepsAccent, caloriesAccent, distanceAccent) = when (config.fitnessAccentStyle) {
        FitnessAccentStyle.VIVID -> if (isDarkText) {
            Triple(Color(0xFF16794B), Color(0xFFB55E00), Color(0xFF1A6FA8))
        } else {
            Triple(Color(0xFF6BE2A8), Color(0xFFF4B860), Color(0xFF7CCBF7))
        }
        FitnessAccentStyle.MONOCHROME -> Triple(secondaryText, secondaryText, secondaryText)
        FitnessAccentStyle.BOTANICAL -> if (isDarkText) {
            Triple(Color(0xFF1D6B4A), Color(0xFF3C7A57), Color(0xFF2A6F68))
        } else {
            Triple(Color(0xFF80E2B5), Color(0xFFA6E3A1), Color(0xFF79D8C8))
        }
        FitnessAccentStyle.SUNSET -> if (isDarkText) {
            Triple(Color(0xFFB34B2E), Color(0xFFB55E00), Color(0xFF9E6B15))
        } else {
            Triple(Color(0xFFFF9B7A), Color(0xFFF4B860), Color(0xFFFFD57E))
        }
    }
    val textShadow = if (isDarkText) {
        Shadow(color = Color.White.copy(alpha = 0.4f), offset = Offset(0f, 1f), blurRadius = 3f)
    } else {
        Shadow(color = Color.Black.copy(alpha = 0.65f), offset = Offset(0f, 1f), blurRadius = 6f)
    }

    val stepsValue = if (activity.hasPermission) TelemetryFormatters.formatStepsCount(activity.stepsToday) else "--"
    val caloriesValue = if (activity.hasPermission) TelemetryFormatters.formatCaloriesValue(activity.caloriesKcal) else "--"
    val distanceValue = if (activity.hasPermission) {
        TelemetryFormatters.formatDistanceValue(activity.distanceMeters, config.distanceUnit)
    } else {
        "--"
    }
    val distanceLabel = if (config.distanceUnit == DistanceUnit.MILES) {
        stringResource(R.string.activity_label_miles)
    } else {
        stringResource(R.string.activity_label_km)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FitnessPreviewColumn(
            value = stepsValue,
            label = stringResource(R.string.activity_label_steps),
            icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
            iconTint = stepsAccent,
            primaryColor = primaryText,
            secondaryColor = secondaryText,
            shadow = textShadow,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(28.dp)
                .background(dividerColor)
        )
        FitnessPreviewColumn(
            value = caloriesValue,
            label = stringResource(R.string.activity_label_calories),
            icon = Icons.Outlined.LocalFireDepartment,
            iconTint = caloriesAccent,
            primaryColor = primaryText,
            secondaryColor = secondaryText,
            shadow = textShadow,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(28.dp)
                .background(dividerColor)
        )
        FitnessPreviewColumn(
            value = distanceValue,
            label = distanceLabel,
            icon = Icons.Outlined.Route,
            iconTint = distanceAccent,
            primaryColor = primaryText,
            secondaryColor = secondaryText,
            shadow = textShadow,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FitnessPreviewColumn(
    value: String,
    label: String,
    icon: ImageVector,
    iconTint: Color,
    primaryColor: Color,
    secondaryColor: Color,
    shadow: Shadow,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            style = TextStyle(
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 19.sp,
                color = primaryColor,
                shadow = shadow
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.6.sp,
                    color = secondaryColor,
                    shadow = shadow
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun ActivityTelemetryCard(
    activity: ActivityTelemetry,
    config: WidgetConfig,
    onConnectHealthConnect: () -> Unit,
    onInstallHealthConnect: () -> Unit,
    onRequestDeviceSensorPermission: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHealthConnect = config.activityDataSource == ActivityDataSource.HEALTH_CONNECT
    val goalProgress = (activity.stepsToday.toFloat() / ActivityTracker.DAILY_STEP_GOAL.toFloat())
        .coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = if (activity.hasPermission) goalProgress else 0f,
        animationSpec = tween(600),
        label = "steps_goal_progress"
    )

    val isReady = if (isHealthConnect) {
        activity.healthConnectStatus == HealthConnectStatus.AVAILABLE && activity.hasPermission
    } else {
        activity.hasPermission && activity.hasStepSensor
    }

    HudCard(modifier = modifier.testTag("activity_telemetry_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isHealthConnect) Icons.Outlined.FavoriteBorder else Icons.AutoMirrored.Outlined.DirectionsWalk,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "DAILY ACTIVITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isReady) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                val pillLabel = when {
                    isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UPDATE_REQUIRED -> "Update Health Connect"
                    isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UNAVAILABLE -> "HC Unavailable"
                    isHealthConnect && !activity.hasPermission -> "Connect Health"
                    isHealthConnect -> "Health Connect"
                    !activity.hasPermission -> "Permission Needed"
                    !activity.hasStepSensor -> "No Step Sensor"
                    else -> "Device Sensor"
                }
                Text(
                    text = pillLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isReady) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ActivityMetricTile(
                label = "Steps Today",
                value = if (activity.hasPermission) TelemetryFormatters.formatStepsCount(activity.stepsToday) else "--",
                accent = MaterialTheme.colorScheme.secondary,
                alignment = Alignment.Start
            )
            ActivityMetricTile(
                label = "Calories",
                value = if (activity.hasPermission) "${TelemetryFormatters.formatCaloriesValue(activity.caloriesKcal)} kcal" else "--",
                accent = MaterialTheme.colorScheme.primary,
                alignment = Alignment.CenterHorizontally
            )
            ActivityMetricTile(
                label = "Distance",
                value = if (activity.hasPermission) {
                    TelemetryFormatters.formatDistanceWithUnit(activity.distanceMeters, config.distanceUnit)
                } else {
                    "--"
                },
                accent = MaterialTheme.colorScheme.tertiary,
                alignment = Alignment.End
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress.coerceAtLeast(if (activity.stepsToday > 0) 0.03f else 0f))
                    .height(10.dp)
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

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Daily goal: ${TelemetryFormatters.formatStepsCount(ActivityTracker.DAILY_STEP_GOAL)} steps",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (activity.hasPermission) "${(goalProgress * 100).toInt()}%" else "--",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        when {
            isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.UPDATE_REQUIRED -> {
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = onInstallHealthConnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("telemetry_install_health_connect_button")
                ) {
                    Text(stringResource(R.string.action_install_health_connect))
                }
            }
            isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.AVAILABLE && !activity.hasPermission -> {
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = onConnectHealthConnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("telemetry_connect_health_button")
                ) {
                    Text(stringResource(R.string.action_connect_health_connect))
                }
            }
            isHealthConnect && activity.healthConnectStatus == HealthConnectStatus.AVAILABLE && activity.hasPermission -> {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activity.supportsBackgroundRead && !activity.hasBackgroundPermission) {
                        TextButton(
                            onClick = onConnectHealthConnect,
                            modifier = Modifier.testTag("telemetry_bg_health_button")
                        ) {
                            Text(stringResource(R.string.action_enable_bg_health))
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    TextButton(
                        onClick = onOpenHealthConnectSettings,
                        modifier = Modifier.testTag("open_health_connect_settings_button")
                    ) {
                        Text("Health Connect Settings")
                    }
                }
            }
            !isHealthConnect && !activity.hasPermission -> {
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = onRequestDeviceSensorPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("telemetry_grant_activity_button")
                ) {
                    Text(stringResource(R.string.action_grant_activity))
                }
            }
        }
    }
}

@Composable
private fun ActivityMetricTile(
    label: String,
    value: String,
    accent: Color,
    alignment: Alignment.Horizontal
) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = accent
        )
    }
}
