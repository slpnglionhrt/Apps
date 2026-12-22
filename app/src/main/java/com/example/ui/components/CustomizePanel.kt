package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ClockStyle
import com.example.model.MemoryUnit
import com.example.model.SurfaceStyle
import com.example.model.TempUnit
import com.example.model.TextTone
import com.example.model.WidgetConfig

@Composable
fun CustomizePanel(
    config: WidgetConfig,
    onClockStyleChange: (ClockStyle) -> Unit,
    onTempUnitChange: (TempUnit) -> Unit,
    onMemoryUnitChange: (MemoryUnit) -> Unit,
    onSurfaceStyleChange: (SurfaceStyle) -> Unit,
    onTextToneChange: (TextTone) -> Unit,
    onShowClockChange: (Boolean) -> Unit,
    onShowLocationSolarChange: (Boolean) -> Unit,
    onShowAlarmChange: (Boolean) -> Unit,
    onShowBatteryChange: (Boolean) -> Unit,
    onShowMemoryChange: (Boolean) -> Unit,
    onShowUptimeStorageChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HudCard {
            Text(
                text = "APPEARANCE & SURFACE",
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
private fun selectedChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
)
