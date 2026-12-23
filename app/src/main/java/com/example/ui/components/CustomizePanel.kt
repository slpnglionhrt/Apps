package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ActivityDataSource
import com.example.model.ActivityTelemetry
import com.example.model.ClockStyle
import com.example.model.DistanceUnit
import com.example.model.FitnessAccentStyle
import com.example.model.MemoryUnit
import com.example.model.SurfaceStyle
import com.example.model.TelemetryLine
import com.example.model.TempUnit
import com.example.model.TextTone
import com.example.model.WidgetConfig

@Composable
fun CustomizePanel(
    config: WidgetConfig,
    activity: ActivityTelemetry,
    onClockStyleChange: (ClockStyle) -> Unit,
    onTempUnitChange: (TempUnit) -> Unit,
    onMemoryUnitChange: (MemoryUnit) -> Unit,
    onDistanceUnitChange: (DistanceUnit) -> Unit,
    onSurfaceStyleChange: (SurfaceStyle) -> Unit,
    onTextToneChange: (TextTone) -> Unit,
    onFitnessSurfaceStyleChange: (SurfaceStyle) -> Unit,
    onFitnessTextToneChange: (TextTone) -> Unit,
    onFitnessAccentStyleChange: (FitnessAccentStyle) -> Unit,
    onActivityDataSourceChange: (ActivityDataSource) -> Unit,
    onShowClockChange: (Boolean) -> Unit,
    onShowLocationSolarChange: (Boolean) -> Unit,
    onShowAlarmChange: (Boolean) -> Unit,
    onShowBatteryChange: (Boolean) -> Unit,
    onShowMemoryChange: (Boolean) -> Unit,
    onShowUptimeStorageChange: (Boolean) -> Unit,
    onMoveTelemetryLine: (fromIndex: Int, toIndex: Int) -> Unit,
    onResetTelemetryOrder: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HudCard {
            Text(
                text = "PRIMARY HUD APPEARANCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(12.dp))

            OptionLabel("Widget Backdrop")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SurfaceStyle.entries.forEach { style ->
                    FilterChip(
                        selected = config.surfaceStyle == style,
                        onClick = { onSurfaceStyleChange(style) },
                        label = { Text(style.label) },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("surface_${style.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OptionLabel("Typography Tone")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextTone.entries.forEach { tone ->
                    FilterChip(
                        selected = config.textTone == tone,
                        onClick = { onTextToneChange(tone) },
                        label = { Text(tone.label) },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("tone_${tone.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OptionLabel("Clock Format")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClockStyle.entries.forEach { style ->
                    FilterChip(
                        selected = config.clockStyle == style,
                        onClick = { onClockStyleChange(style) },
                        label = { Text("${style.label} (${style.example})") },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("clock_${style.name.lowercase()}")
                    )
                }
            }
        }

        HudCard(modifier = Modifier.testTag("fitness_appearance_card")) {
            Text(
                text = "3×1 ACTIVITY WIDGET APPEARANCE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = "Styled independently from your primary home widget.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )

            Fitness3x1PreviewStage(
                activity = activity,
                config = config
            )

            Spacer(modifier = Modifier.height(14.dp))
            OptionLabel("Activity Surface")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SurfaceStyle.entries.forEach { style ->
                    FilterChip(
                        selected = config.fitnessSurfaceStyle == style,
                        onClick = { onFitnessSurfaceStyleChange(style) },
                        label = { Text(style.label) },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("fitness_surface_${style.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OptionLabel("Activity Typography")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextTone.entries.forEach { tone ->
                    FilterChip(
                        selected = config.fitnessTextTone == tone,
                        onClick = { onFitnessTextToneChange(tone) },
                        label = { Text(tone.label) },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("fitness_tone_${tone.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OptionLabel("Metric Icon Accents")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FitnessAccentStyle.entries.forEach { accent ->
                    FilterChip(
                        selected = config.fitnessAccentStyle == accent,
                        onClick = { onFitnessAccentStyleChange(accent) },
                        label = { Text(accent.label) },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("fitness_accent_${accent.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OptionLabel("Activity Data Source")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActivityDataSource.entries.forEach { source ->
                    FilterChip(
                        selected = config.activityDataSource == source,
                        onClick = { onActivityDataSourceChange(source) },
                        label = { Text(source.label) },
                        colors = selectedChipColors(),
                        modifier = Modifier.testTag("activity_source_${source.name.lowercase()}")
                    )
                }
            }
        }

        val orderedLines = TelemetryLine.normalize(config.telemetryOrder)
        val isCustomOrder = orderedLines != TelemetryLine.DEFAULT_ORDER
        HudCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BOTTOM LINE ORDER",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (isCustomOrder) {
                    TextButton(
                        onClick = onResetTelemetryOrder,
                        modifier = Modifier.testTag("reset_line_order_button")
                    ) {
                        Text("Reset")
                    }
                }
            }
            Text(
                text = "Reorder the bottom telemetry rows on your widget. Charging speed stays directly beneath Battery.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )

            orderedLines.forEachIndexed { index, line ->
                val isLineEnabled = when (line) {
                    TelemetryLine.ALARM -> config.showAlarm
                    TelemetryLine.UPTIME -> config.showUptimeStorage
                    TelemetryLine.BATTERY -> config.showBattery
                    TelemetryLine.STORAGE -> config.showUptimeStorage
                    TelemetryLine.MEMORY -> config.showMemory
                }
                TelemetryOrderRow(
                    position = index + 1,
                    line = line,
                    isEnabled = isLineEnabled,
                    canMoveUp = index > 0,
                    canMoveDown = index < orderedLines.lastIndex,
                    onMoveUp = { onMoveTelemetryLine(index, index - 1) },
                    onMoveDown = { onMoveTelemetryLine(index, index + 1) }
                )
                if (index < orderedLines.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                }
            }
        }

        HudCard {
            Text(
                text = "TELEMETRY UNITS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Battery Temperature", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TempUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = config.tempUnit == unit,
                            onClick = { onTempUnitChange(unit) },
                            label = { Text(unit.symbol) },
                            colors = selectedChipColors(),
                            modifier = Modifier.testTag("temp_${unit.name.lowercase()}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Memory Readout", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = config.memoryUnit == unit,
                            onClick = { onMemoryUnitChange(unit) },
                            label = { Text(unit.label) },
                            colors = selectedChipColors(),
                            modifier = Modifier.testTag("memory_${unit.name.lowercase()}")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Activity Distance", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DistanceUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = config.distanceUnit == unit,
                            onClick = { onDistanceUnitChange(unit) },
                            label = { Text(unit.shortLabel) },
                            colors = selectedChipColors(),
                            modifier = Modifier.testTag("distance_${unit.name.lowercase()}")
                        )
                    }
                }
            }
        }

        HudCard {
            Text(
                text = "WIDGET MODULES",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(8.dp))

            ModuleToggleRow(
                title = "Display Clock",
                subtitle = "Ultra-thin live TextClock header",
                checked = config.showClock,
                onCheckedChange = onShowClockChange,
                tag = "toggle_clock"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ModuleToggleRow(
                title = "City & Sunrise / Sunset",
                subtitle = "Real-time location with curly-braced solar times",
                checked = config.showLocationSolar,
                onCheckedChange = onShowLocationSolarChange,
                tag = "toggle_location_solar"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ModuleToggleRow(
                title = "Alarm Status",
                subtitle = "Shows next scheduled alarm or Alarm Not Set",
                checked = config.showAlarm,
                onCheckedChange = onShowAlarmChange,
                tag = "toggle_alarm"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ModuleToggleRow(
                title = "Battery, Temp & Charging ETA",
                subtitle = "Live % & temp, plus Watts & completion time while charging",
                checked = config.showBattery,
                onCheckedChange = onShowBatteryChange,
                tag = "toggle_battery"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ModuleToggleRow(
                title = "RAM Usage & Available",
                subtitle = "Shows live used memory and available free RAM",
                checked = config.showMemory,
                onCheckedChange = onShowMemoryChange,
                tag = "toggle_memory"
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ModuleToggleRow(
                title = "Uptime & Storage",
                subtitle = "Device uptime (UT) and free internal storage (SD)",
                checked = config.showUptimeStorage,
                onCheckedChange = onShowUptimeStorageChange,
                tag = "toggle_uptime_storage"
            )
        }
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun ModuleToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun TelemetryOrderRow(
    position: Int,
    line: TelemetryLine,
    isEnabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(
                    if (isEnabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = position.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = if (isEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Icon(
            imageVector = line.icon(),
            contentDescription = null,
            tint = if (isEnabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isEnabled) line.label else "${line.label} (Hidden)",
                style = MaterialTheme.typography.titleSmall,
                color = if (isEnabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = line.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.testTag("move_up_${line.name.lowercase()}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Move ${line.label} up"
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.testTag("move_down_${line.name.lowercase()}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Move ${line.label} down"
                )
            }
        }
    }
}

private fun TelemetryLine.icon(): ImageVector = when (this) {
    TelemetryLine.ALARM -> Icons.Outlined.Alarm
    TelemetryLine.UPTIME -> Icons.Outlined.Schedule
    TelemetryLine.BATTERY -> Icons.Outlined.BatteryChargingFull
    TelemetryLine.STORAGE -> Icons.Outlined.Storage
    TelemetryLine.MEMORY -> Icons.Outlined.Memory
}

@Composable
private fun selectedChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
)
