package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TelemetryFormatters
import com.example.model.ClockStyle
import com.example.model.SurfaceStyle
import com.example.model.TelemetryLine
import com.example.model.TelemetrySnapshot
import com.example.model.TextTone
import com.example.model.WidgetConfig
import com.example.model.WidgetSizeTier
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LiveWidgetPreviewStage(
    snapshot: TelemetrySnapshot?,
    config: WidgetConfig,
    nowMillis: Long,
    selectedTier: WidgetSizeTier,
    onSelectTier: (WidgetSizeTier) -> Unit,
    onPickWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var customBackdrop by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(config.previewWallpaperUri) {
        val uriString = config.previewWallpaperUri
        customBackdrop = if (uriString.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(uriString)
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }.getOrNull()
            }
        }
    }

    val previewHeight by animateDpAsState(
        targetValue = when (selectedTier) {
            WidgetSizeTier.COMPACT -> 214.dp
            WidgetSizeTier.WIDE -> 196.dp
            WidgetSizeTier.STANDARD -> 302.dp
            WidgetSizeTier.EXPANDED -> 386.dp
            WidgetSizeTier.XLARGE -> 456.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "widget_preview_height"
    )

    val previewMaxWidth by animateDpAsState(
        targetValue = when (selectedTier) {
            WidgetSizeTier.COMPACT -> 228.dp
            else -> 440.dp
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "widget_preview_width"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tier size pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WidgetSizeTier.entries.forEach { tier ->
                val isSelected = tier == selectedTier
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectTier(tier) },
                    label = {
                        Text(
                            text = "${tier.label} · ${tier.cellsLabel}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("tier_${tier.name.lowercase()}")
                )
            }
        }

        // Atmospheric wallpaper stage with resizable widget preview frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(28.dp))
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
        ) {
            // Backdrop: Custom Photo Picker wallpaper OR atmospheric sunlit forest scene
            if (customBackdrop != null) {
                Image(
                    bitmap = customBackdrop!!.asImageBitmap(),
                    contentDescription = "Selected preview wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = 0.22f))
                )
            } else {
                AtmosphericForestBackdrop(modifier = Modifier.matchParentSize())
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Resizable widget frame with corner resize dots
                Box(
                    modifier = Modifier
                        .widthIn(max = previewMaxWidth)
                        .fillMaxWidth()
                        .height(previewHeight)
                        .testTag("live_widget_preview_frame")
                ) {
                    WidgetPreviewSurface(
                        snapshot = snapshot,
                        config = config,
                        nowMillis = nowMillis,
                        tier = selectedTier,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle resize frame border + corner handles
                    ResizeCornerHandles(
                        modifier = Modifier.matchParentSize(),
                        handleColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Stage bottom bar: wallpaper test controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live ${selectedTier.cellsLabel} preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (customBackdrop != null) {
                            TextButton(
                                onClick = onResetWallpaper,
                                modifier = Modifier.testTag("reset_wallpaper_button")
                            ) {
                                Text(
                                    text = "Default Scene",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                        TextButton(
                            onClick = onPickWallpaper,
                            modifier = Modifier.testTag("pick_wallpaper_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Test Wallpaper",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetPreviewSurface(
    snapshot: TelemetrySnapshot?,
    config: WidgetConfig,
    nowMillis: Long,
    tier: WidgetSizeTier,
    modifier: Modifier = Modifier
) {
    val bgColor = when (config.surfaceStyle) {
        SurfaceStyle.TRANSPARENT -> Color.Transparent
        SurfaceStyle.FROSTED_GLASS -> Color(0x6E0E1916)
        SurfaceStyle.OBSIDIAN -> Color(0xDE0B1412)
        SurfaceStyle.LIGHT_GLASS -> Color(0xD8F2F6F4)
    }
    val borderColor = when (config.surfaceStyle) {
        SurfaceStyle.TRANSPARENT -> Color.White.copy(alpha = 0.14f)
        SurfaceStyle.FROSTED_GLASS -> Color.White.copy(alpha = 0.22f)
        SurfaceStyle.OBSIDIAN -> Color(0x45B9E0CE)
        SurfaceStyle.LIGHT_GLASS -> Color.White.copy(alpha = 0.55f)
    }

    val primaryText = when (config.textTone) {
        TextTone.PURE_WHITE -> Color.White
        TextTone.WARM_IVORY -> Color(0xFFFFF4DF)
        TextTone.INK_DARK -> Color(0xFF14211D)
    }
    val secondaryText = when (config.textTone) {
        TextTone.PURE_WHITE -> Color.White.copy(alpha = 0.92f)
        TextTone.WARM_IVORY -> Color(0xFFF6E5C5).copy(alpha = 0.92f)
        TextTone.INK_DARK -> Color(0xFF1A2A25).copy(alpha = 0.86f)
    }
    val chargeAccent = when (config.textTone) {
        TextTone.INK_DARK -> Color(0xFF9C5700)
        else -> Color(0xFFF4B860)
    }
    val textShadow = if (config.textTone == TextTone.INK_DARK) {
        Shadow(color = Color.White.copy(alpha = 0.45f), offset = Offset(0f, 1f), blurRadius = 4f)
    } else {
        Shadow(color = Color.Black.copy(alpha = 0.72f), offset = Offset(0f, 2f), blurRadius = 8f)
    }

    val use24h = config.clockStyle == ClockStyle.STANDARD_24H
    val clockText = TelemetryFormatters.formatClock(nowMillis, config.clockStyle)
    val cityText = snapshot?.location?.cityName ?: if (snapshot?.location?.hasLocationPermission == false) {
        "Enable live city"
    } else {
        "Locating city…"
    }

    val sunrisePair = snapshot?.let { TelemetryFormatters.formatSolarSummary(it.solar, use24h) }
        ?: ("Sunrise --:--" to "Sunset --:--")
    val alarmLine = snapshot?.let { TelemetryFormatters.formatAlarmLine(it.alarm) } ?: "Alarm Not Set"
    val batteryLine = snapshot?.let { TelemetryFormatters.formatBatteryHeadline(it.battery, config.tempUnit) }
        ?: "Battery --% --°F"
    val chargingLine = snapshot?.let { TelemetryFormatters.formatChargingDetails(it.battery, use24h) }
    val memoryLine = snapshot?.let {
        if (tier == WidgetSizeTier.COMPACT) {
            TelemetryFormatters.formatMemoryCompact(it.memory, config.memoryUnit)
        } else {
            TelemetryFormatters.formatMemoryLine(it.memory, config.memoryUnit)
        }
    } ?: "RAM: -- / --"
    val storageLine = snapshot?.let { TelemetryFormatters.formatStorageLine(it.system) } ?: ""
    val uptimeLine = snapshot?.let { TelemetryFormatters.formatUptimeLine(it.system) } ?: ""

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        when (tier) {
            WidgetSizeTier.EXPANDED, WidgetSizeTier.XLARGE -> {
                val isXl = tier == WidgetSizeTier.XLARGE
                val citySize = if (isXl) 40f else 34f
                val solarSize = if (isXl) 16.5f else 15f
                val statsSize = if (isXl) 15.5f else 14.5f
                val braceHeight = if (isXl) 54.dp else 46.dp

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (config.showClock && config.clockStyle != ClockStyle.HIDDEN) {
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val charFactor = if (clockText.contains(':')) 2.85f else 2.45f
                                val widthFitSp = (maxWidth.value / charFactor).coerceIn(48f, if (isXl) 142f else 120f)
                                Text(
                                    text = clockText,
                                    style = TextStyle(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontSize = widthFitSp.sp,
                                        lineHeight = widthFitSp.sp,
                                        letterSpacing = (-2.5).sp,
                                        color = primaryText,
                                        shadow = textShadow
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        if (config.showLocationSolar) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cityText,
                                style = TextStyle(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.ExtraLight,
                                    fontSize = citySize.sp,
                                    color = primaryText.copy(alpha = 0.96f),
                                    shadow = textShadow
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Spacer(modifier = Modifier.weight(0.22f))
                                SolarBraceBlock(
                                    sunriseText = sunrisePair.first,
                                    sunsetText = sunrisePair.second,
                                    textColor = secondaryText,
                                    textShadow = textShadow,
                                    braceHeight = braceHeight,
                                    fontSizeSp = solarSize
                                )
                                Spacer(modifier = Modifier.weight(0.78f))
                            }
                        }
                    }

                    TelemetryHudStack(
                        config = config,
                        alarmLine = alarmLine,
                        batteryLine = batteryLine,
                        chargingLine = chargingLine,
                        memoryLine = memoryLine,
                        storageLine = storageLine,
                        uptimeLine = uptimeLine,
                        primaryColor = primaryText,
                        secondaryColor = secondaryText,
                        chargeAccent = chargeAccent,
                        textShadow = textShadow,
                        fontSizeSp = statsSize,
                        alignEnd = true
                    )
                }
            }

            WidgetSizeTier.STANDARD -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (config.showClock && config.clockStyle != ClockStyle.HIDDEN) {
                                Text(
                                    text = clockText,
                                    style = TextStyle(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.ExtraLight,
                                        fontSize = 62.sp,
                                        lineHeight = 62.sp,
                                        letterSpacing = (-1.5).sp,
                                        color = primaryText,
                                        shadow = textShadow
                                    ),
                                    maxLines = 1
                                )
                            }
                            if (config.showLocationSolar) {
                                Text(
                                    text = cityText,
                                    style = TextStyle(
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Light,
                                        fontSize = 26.sp,
                                        color = primaryText,
                                        shadow = textShadow
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (config.showLocationSolar) {
                            Spacer(modifier = Modifier.height(6.dp))
                            SolarBraceBlock(
                                sunriseText = sunrisePair.first,
                                sunsetText = sunrisePair.second,
                                textColor = secondaryText,
                                textShadow = textShadow,
                                braceHeight = 40.dp,
                                fontSizeSp = 14f
                            )
                        }
                    }

                    TelemetryHudStack(
                        config = config,
                        alarmLine = alarmLine,
                        batteryLine = batteryLine,
                        chargingLine = chargingLine,
                        memoryLine = memoryLine,
                        storageLine = storageLine,
                        uptimeLine = uptimeLine,
                        primaryColor = primaryText,
                        secondaryColor = secondaryText,
                        chargeAccent = chargeAccent,
                        textShadow = textShadow,
                        fontSizeSp = 13f,
                        alignEnd = true
                    )
                }
            }

            WidgetSizeTier.WIDE -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (config.showClock && config.clockStyle != ClockStyle.HIDDEN) {
                            Text(
                                text = clockText,
                                style = TextStyle(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.ExtraLight,
                                    fontSize = 48.sp,
                                    lineHeight = 48.sp,
                                    color = primaryText,
                                    shadow = textShadow
                                ),
                                maxLines = 1
                            )
                        }
                        if (config.showLocationSolar) {
                            Text(
                                text = cityText,
                                style = TextStyle(
                                    fontFamily = OutfitFontFamily,
                                    fontWeight = FontWeight.Light,
                                    fontSize = 19.sp,
                                    color = primaryText,
                                    shadow = textShadow
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SolarBraceBlock(
                                sunriseText = sunrisePair.first,
                                sunsetText = sunrisePair.second,
                                textColor = secondaryText,
                                textShadow = textShadow,
                                braceHeight = 32.dp,
                                fontSizeSp = 12.5f
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1.15f),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        TelemetryHudStack(
                            config = config,
                            alarmLine = alarmLine,
                            batteryLine = batteryLine,
                            chargingLine = chargingLine,
                            memoryLine = memoryLine,
                            storageLine = storageLine,
                            uptimeLine = uptimeLine,
                            primaryColor = primaryText,
                            secondaryColor = secondaryText,
                            chargeAccent = chargeAccent,
                            textShadow = textShadow,
                            fontSizeSp = 12f,
                            alignEnd = true
                        )
                    }
                }
            }

            WidgetSizeTier.COMPACT -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center
                ) {
                    if (config.showClock && config.clockStyle != ClockStyle.HIDDEN) {
                        Text(
                            text = clockText,
                            style = TextStyle(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.ExtraLight,
                                fontSize = 38.sp,
                                lineHeight = 40.sp,
                                color = primaryText,
                                shadow = textShadow
                            ),
                            maxLines = 1
                        )
                    }
                    if (config.showLocationSolar) {
                        Text(
                            text = cityText,
                            style = TextStyle(
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Light,
                                fontSize = 16.sp,
                                color = primaryText,
                                shadow = textShadow
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sr = TelemetryFormatters.formatSolarTime(snapshot?.solar?.sunriseMillis, use24h)
                        val ss = TelemetryFormatters.formatSolarTime(snapshot?.solar?.sunsetMillis, use24h)
                        Text(
                            text = "{ ↑$sr  ↓$ss }",
                            style = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 12.sp,
                                color = secondaryText,
                                shadow = textShadow
                            ),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    TelemetryHudStack(
                        config = config.copy(showUptimeStorage = false),
                        alarmLine = alarmLine,
                        batteryLine = batteryLine,
                        chargingLine = chargingLine,
                        memoryLine = memoryLine,
                        storageLine = "",
                        uptimeLine = "",
                        primaryColor = primaryText,
                        secondaryColor = secondaryText,
                        chargeAccent = chargeAccent,
                        textShadow = textShadow,
                        fontSizeSp = 11f,
                        alignEnd = false
                    )
                }
            }
        }
    }
}

@Composable
private fun SolarBraceBlock(
    sunriseText: String,
    sunsetText: String,
    textColor: Color,
    textShadow: Shadow,
    braceHeight: Dp,
    fontSizeSp: Float,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CurlyBraceIcon(isLeft = true, color = textColor, height = braceHeight)
        Column(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = sunriseText,
                style = TextStyle(
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = fontSizeSp.sp,
                    color = textColor,
                    shadow = textShadow
                ),
                maxLines = 1
            )
            Text(
                text = sunsetText,
                style = TextStyle(
                    fontFamily = PlusJakartaFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = fontSizeSp.sp,
                    color = textColor,
                    shadow = textShadow
                ),
                maxLines = 1
            )
        }
        CurlyBraceIcon(isLeft = false, color = textColor, height = braceHeight)
    }
}

@Composable
private fun CurlyBraceIcon(
    isLeft: Boolean,
    color: Color,
    height: Dp
) {
    Canvas(modifier = Modifier.size(width = 12.dp, height = height)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (isLeft) {
                moveTo(w * 0.9f, h * 0.04f)
                cubicTo(w * 0.55f, h * 0.04f, w * 0.48f, h * 0.12f, w * 0.48f, h * 0.22f)
                lineTo(w * 0.48f, h * 0.36f)
                cubicTo(w * 0.48f, h * 0.45f, w * 0.28f, h * 0.49f, w * 0.10f, h * 0.50f)
                cubicTo(w * 0.28f, h * 0.51f, w * 0.48f, h * 0.55f, w * 0.48f, h * 0.64f)
                lineTo(w * 0.48f, h * 0.78f)
                cubicTo(w * 0.48f, h * 0.88f, w * 0.55f, h * 0.96f, w * 0.9f, h * 0.96f)
            } else {
                moveTo(w * 0.1f, h * 0.04f)
                cubicTo(w * 0.45f, h * 0.04f, w * 0.52f, h * 0.12f, w * 0.52f, h * 0.22f)
                lineTo(w * 0.52f, h * 0.36f)
                cubicTo(w * 0.52f, h * 0.45f, w * 0.72f, h * 0.49f, w * 0.90f, h * 0.50f)
                cubicTo(w * 0.72f, h * 0.51f, w * 0.52f, h * 0.55f, w * 0.52f, h * 0.64f)
                lineTo(w * 0.52f, h * 0.78f)
                cubicTo(w * 0.52f, h * 0.88f, w * 0.45f, h * 0.96f, w * 0.1f, h * 0.96f)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun TelemetryHudStack(
    config: WidgetConfig,
    alarmLine: String,
    batteryLine: String,
    chargingLine: String?,
    memoryLine: String,
    storageLine: String,
    uptimeLine: String,
    primaryColor: Color,
    secondaryColor: Color,
    chargeAccent: Color,
    textShadow: Shadow,
    fontSizeSp: Float,
    alignEnd: Boolean
) {
    val alignment = if (alignEnd) Alignment.End else Alignment.Start
    val textAlign = if (alignEnd) TextAlign.End else TextAlign.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        TelemetryLine.normalize(config.telemetryOrder).forEach { line ->
            when (line) {
                TelemetryLine.ALARM -> {
                    if (config.showAlarm) {
                        Text(
                            text = alarmLine,
                            style = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = fontSizeSp.sp,
                                color = primaryColor,
                                shadow = textShadow
                            ),
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TelemetryLine.UPTIME -> {
                    if (config.showUptimeStorage && uptimeLine.isNotBlank()) {
                        Text(
                            text = uptimeLine,
                            style = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = (fontSizeSp - 0.8f).sp,
                                color = secondaryColor.copy(alpha = 0.88f),
                                shadow = textShadow
                            ),
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TelemetryLine.BATTERY -> {
                    if (config.showBattery) {
                        Text(
                            text = batteryLine,
                            style = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = fontSizeSp.sp,
                                color = primaryColor,
                                shadow = textShadow
                            ),
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!chargingLine.isNullOrBlank()) {
                            Text(
                                text = chargingLine,
                                style = TextStyle(
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (fontSizeSp - 0.8f).sp,
                                    color = chargeAccent,
                                    shadow = textShadow
                                ),
                                textAlign = textAlign,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                TelemetryLine.STORAGE -> {
                    if (config.showUptimeStorage && storageLine.isNotBlank()) {
                        Text(
                            text = storageLine,
                            style = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = (fontSizeSp - 0.8f).sp,
                                color = secondaryColor.copy(alpha = 0.88f),
                                shadow = textShadow
                            ),
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TelemetryLine.MEMORY -> {
                    if (config.showMemory) {
                        Text(
                            text = memoryLine,
                            style = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = (fontSizeSp - 0.5f).sp,
                                color = secondaryColor,
                                shadow = textShadow
                            ),
                            textAlign = textAlign,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AtmosphericForestBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        // Deep botanical forest canopy gradient
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF162822),
                    Color(0xFF233F34),
                    Color(0xFF2B4D3E),
                    Color(0xFF13221C)
                )
            )
        )
        // Warm golden sunlit mist breaking through the center canyon
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xB8E6D7A8),
                    Color(0x55A7C49B),
                    Color.Transparent
                ),
                center = Offset(size.width * 0.52f, size.height * 0.44f),
                radius = size.maxDimension * 0.58f
            ),
            radius = size.maxDimension * 0.62f,
            center = Offset(size.width * 0.52f, size.height * 0.44f)
        )
        // Diagonal sunbeam shaft
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x33FFF1C9),
                    Color.Transparent
                ),
                start = Offset(size.width * 0.62f, 0f),
                end = Offset(size.width * 0.28f, size.height)
            ),
            start = Offset(size.width * 0.60f, 0f),
            end = Offset(size.width * 0.30f, size.height),
            strokeWidth = size.width * 0.24f
        )
        // Soft silhouetted foreground valley layers
        val leftSlope = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, size.height * 0.58f)
            quadraticTo(size.width * 0.24f, size.height * 0.72f, size.width * 0.52f, size.height)
            close()
        }
        drawPath(leftSlope, color = Color(0x8A0D1C16))

        val rightSlope = Path().apply {
            moveTo(size.width, size.height)
            lineTo(size.width, size.height * 0.48f)
            quadraticTo(size.width * 0.72f, size.height * 0.76f, size.width * 0.34f, size.height)
            close()
        }
        drawPath(rightSlope, color = Color(0x990B1712))
    }
}

@Composable
private fun ResizeCornerHandles(
    handleColor: Color,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        val dotSize = 7.dp
        Surface(
            shape = CircleShape,
            color = handleColor,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(dotSize)
        ) {}
        Surface(
            shape = CircleShape,
            color = handleColor,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(dotSize)
        ) {}
        Surface(
            shape = CircleShape,
            color = handleColor,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(dotSize)
        ) {}
        Surface(
            shape = CircleShape,
            color = handleColor,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(dotSize)
        ) {}
    }
}
