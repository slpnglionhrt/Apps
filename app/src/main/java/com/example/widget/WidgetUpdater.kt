package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.provider.AlarmClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.TelemetryFormatters
import com.example.data.TelemetryReader
import com.example.data.WidgetConfigRepository
import com.example.model.ClockStyle
import com.example.model.SurfaceStyle
import com.example.model.TelemetrySnapshot
import com.example.model.TextTone
import com.example.model.WidgetConfig

private data class WidgetDimensionProfile(
    val braceHeightDp: Float,
    val braceWidthDp: Float,
    val primaryStatRowHeightDp: Float,
    val secondaryStatRowHeightDp: Float,
    val useWeightedStatRows: Boolean = false
)

object WidgetUpdater {

    suspend fun updateAllWidgets(
        context: Context,
        requestFreshLocation: Boolean = false
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, AuraHudWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) {
            WidgetUpdateWorker.cancelAll(context)
            return
        }

        val repo = WidgetConfigRepository(context)
        val config = repo.getConfig()
        val reader = TelemetryReader(context, repo)
        val snapshot = reader.captureSnapshot(config, requestFreshLocation)

        for (appWidgetId in ids) {
            updateSingleWidget(context, manager, appWidgetId, snapshot, config)
        }

        WidgetUpdateWorker.syncAdaptiveSchedule(
            context = context,
            isActivelyCharging = snapshot.battery.isCharging && !snapshot.battery.isFull
        )
    }

    suspend fun updateWidgetById(
        context: Context,
        appWidgetId: Int,
        requestFreshLocation: Boolean = false
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val repo = WidgetConfigRepository(context)
        val config = repo.getConfig()
        val reader = TelemetryReader(context, repo)
        val snapshot = reader.captureSnapshot(config, requestFreshLocation)
        updateSingleWidget(context, manager, appWidgetId, snapshot, config)
        WidgetUpdateWorker.syncAdaptiveSchedule(
            context = context,
            isActivelyCharging = snapshot.battery.isCharging && !snapshot.battery.isFull
        )
    }

    fun updateSingleWidget(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: TelemetrySnapshot,
        config: WidgetConfig
    ) {
        val remoteViews = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Let native TextView autoSizeTextType scale every line to fit width & height with ZERO truncation,
            // while switching layout geometry and gently scaling row/brace heights across resize buckets.
            val compactProfile = WidgetDimensionProfile(
                braceHeightDp = 18f, braceWidthDp = 8f,
                primaryStatRowHeightDp = 14f, secondaryStatRowHeightDp = 13f
            )
            val wideProfile = WidgetDimensionProfile(
                braceHeightDp = 26f, braceWidthDp = 10f,
                primaryStatRowHeightDp = 16f, secondaryStatRowHeightDp = 15f,
                useWeightedStatRows = true
            )
            val balancedProfile = WidgetDimensionProfile(
                braceHeightDp = 36f, braceWidthDp = 13f,
                primaryStatRowHeightDp = 17f, secondaryStatRowHeightDp = 16f
            )
            val largeProfile = WidgetDimensionProfile(
                braceHeightDp = 46f, braceWidthDp = 16f,
                primaryStatRowHeightDp = 19f, secondaryStatRowHeightDp = 18f
            )
            val xlProfile = WidgetDimensionProfile(
                braceHeightDp = 56f, braceWidthDp = 19f,
                primaryStatRowHeightDp = 21f, secondaryStatRowHeightDp = 19.5f
            )

            RemoteViews(
                mapOf(
                    SizeF(110f, 72f) to buildRemoteViews(context, R.layout.widget_hud_compact, snapshot, config, compactProfile, isCompact = true),
                    SizeF(220f, 100f) to buildRemoteViews(context, R.layout.widget_hud_wide, snapshot, config, wideProfile, isCompact = false),
                    SizeF(220f, 175f) to buildRemoteViews(context, R.layout.widget_hud_standard, snapshot, config, balancedProfile, isCompact = false),
                    SizeF(240f, 250f) to buildRemoteViews(context, R.layout.widget_hud_expanded, snapshot, config, largeProfile, isCompact = false),
                    SizeF(300f, 340f) to buildRemoteViews(context, R.layout.widget_hud_expanded, snapshot, config, xlProfile, isCompact = false)
                )
            )
        } else {
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 260)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 280)
            val (layoutRes, isCompact) = when {
                minWidth < 200 -> R.layout.widget_hud_compact to true
                minHeight < 165 -> R.layout.widget_hud_wide to false
                minHeight < 245 -> R.layout.widget_hud_standard to false
                else -> R.layout.widget_hud_expanded to false
            }
            val defaultProfile = WidgetDimensionProfile(
                braceHeightDp = 44f, braceWidthDp = 15f,
                primaryStatRowHeightDp = 18f, secondaryStatRowHeightDp = 17f,
                useWeightedStatRows = layoutRes == R.layout.widget_hud_wide
            )
            buildRemoteViews(context, layoutRes, snapshot, config, defaultProfile, isCompact)
        }

        manager.updateAppWidget(appWidgetId, remoteViews)
    }

    private fun buildRemoteViews(
        context: Context,
        layoutRes: Int,
        snapshot: TelemetrySnapshot,
        config: WidgetConfig,
        profile: WidgetDimensionProfile,
        isCompact: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)

        // Surface background
        val bgRes = when (config.surfaceStyle) {
            SurfaceStyle.TRANSPARENT -> R.drawable.widget_bg_transparent
            SurfaceStyle.FROSTED_GLASS -> R.drawable.widget_bg_frosted
            SurfaceStyle.OBSIDIAN -> R.drawable.widget_bg_obsidian
        }
        views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

        // Text colors
        val primaryColor = when (config.textTone) {
            TextTone.PURE_WHITE -> Color.parseColor("#FFFFFFFF")
            TextTone.WARM_IVORY -> Color.parseColor("#FFFFF4DF")
            TextTone.INK_DARK -> Color.parseColor("#FF14211D")
        }
        val secondaryColor = when (config.textTone) {
            TextTone.PURE_WHITE -> Color.parseColor("#F0FFFFFF")
            TextTone.WARM_IVORY -> Color.parseColor("#EBF6E5C5")
            TextTone.INK_DARK -> Color.parseColor("#D91A2A25")
        }
        val accentChargeColor = when (config.textTone) {
            TextTone.INK_DARK -> Color.parseColor("#FF9C5700")
            else -> Color.parseColor("#FFF4B860")
        }

        // Scale brace & telemetry row heights on API 31+ without disabling native TextView auto-sizing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setViewLayoutHeight(R.id.widget_brace_left, profile.braceHeightDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutWidth(R.id.widget_brace_left, profile.braceWidthDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_brace_right, profile.braceHeightDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutWidth(R.id.widget_brace_right, profile.braceWidthDp, TypedValue.COMPLEX_UNIT_DIP)

            if (!profile.useWeightedStatRows) {
                views.setViewLayoutHeight(R.id.widget_alarm, profile.primaryStatRowHeightDp, TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutHeight(R.id.widget_battery, profile.primaryStatRowHeightDp, TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutHeight(R.id.widget_charging_detail, profile.secondaryStatRowHeightDp, TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutHeight(R.id.widget_memory, profile.secondaryStatRowHeightDp, TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutHeight(R.id.widget_uptime_storage, profile.secondaryStatRowHeightDp, TypedValue.COMPLEX_UNIT_DIP)
            }
        }

        // Clock (auto-updates every minute natively with zero battery drain)
        val showClock = config.showClock && config.clockStyle != ClockStyle.HIDDEN
        views.setViewVisibility(R.id.widget_clock, if (showClock) View.VISIBLE else View.GONE)
        if (showClock) {
            val (fmt12, fmt24) = when (config.clockStyle) {
                ClockStyle.MINIMAL_NO_COLON -> "hhmm" to "HHmm"
                ClockStyle.STANDARD_12H -> "h:mm" to "h:mm"
                ClockStyle.STANDARD_24H -> "HH:mm" to "HH:mm"
                ClockStyle.HIDDEN -> "hhmm" to "HHmm"
            }
            views.setCharSequence(R.id.widget_clock, "setFormat12Hour", fmt12)
            views.setCharSequence(R.id.widget_clock, "setFormat24Hour", fmt24)
            views.setTextColor(R.id.widget_clock, primaryColor)
        }

        // City & Sunrise/Sunset
        val use24h = config.clockStyle == ClockStyle.STANDARD_24H
        if (config.showLocationSolar) {
            views.setViewVisibility(R.id.widget_city, View.VISIBLE)
            views.setViewVisibility(R.id.widget_solar_container, View.VISIBLE)

            val cityText = snapshot.location.cityName ?: if (!snapshot.location.hasLocationPermission) {
                context.getString(R.string.location_permission_needed)
            } else {
                context.getString(R.string.location_resolving)
            }
            views.setTextViewText(R.id.widget_city, cityText)
            views.setTextColor(R.id.widget_city, primaryColor)

            if (isCompact) {
                val sr = TelemetryFormatters.formatSolarTime(snapshot.solar.sunriseMillis, use24h)
                val ss = TelemetryFormatters.formatSolarTime(snapshot.solar.sunsetMillis, use24h)
                views.setTextViewText(R.id.widget_sunrise, "↑$sr")
                views.setTextViewText(R.id.widget_sunset, "↓$ss")
            } else {
                val (sunriseLine, sunsetLine) = TelemetryFormatters.formatSolarSummary(snapshot.solar, use24h)
                views.setTextViewText(R.id.widget_sunrise, sunriseLine)
                views.setTextViewText(R.id.widget_sunset, sunsetLine)
            }
            views.setTextColor(R.id.widget_sunrise, secondaryColor)
            views.setTextColor(R.id.widget_sunset, secondaryColor)
            views.setInt(R.id.widget_brace_left, "setColorFilter", secondaryColor)
            views.setInt(R.id.widget_brace_right, "setColorFilter", secondaryColor)
        } else {
            views.setViewVisibility(R.id.widget_city, View.GONE)
            views.setViewVisibility(R.id.widget_solar_container, View.GONE)
        }

        // Alarm
        if (config.showAlarm) {
            views.setViewVisibility(R.id.widget_alarm, View.VISIBLE)
            views.setTextViewText(R.id.widget_alarm, TelemetryFormatters.formatAlarmLine(snapshot.alarm))
            views.setTextColor(R.id.widget_alarm, primaryColor)
        } else {
            views.setViewVisibility(R.id.widget_alarm, View.GONE)
        }

        // Battery & Charging Speed / ETA
        if (config.showBattery) {
            views.setViewVisibility(R.id.widget_battery, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_battery,
                TelemetryFormatters.formatBatteryHeadline(snapshot.battery, config.tempUnit)
            )
            views.setTextColor(R.id.widget_battery, primaryColor)

            val chargingText = TelemetryFormatters.formatChargingDetails(snapshot.battery, use24h)
            if (chargingText != null) {
                views.setViewVisibility(R.id.widget_charging_detail, View.VISIBLE)
                views.setTextViewText(R.id.widget_charging_detail, chargingText)
                views.setTextColor(R.id.widget_charging_detail, accentChargeColor)
            } else {
                views.setViewVisibility(R.id.widget_charging_detail, View.GONE)
            }
        } else {
            views.setViewVisibility(R.id.widget_battery, View.GONE)
            views.setViewVisibility(R.id.widget_charging_detail, View.GONE)
        }

        // Memory Usage & Available
        if (config.showMemory) {
            views.setViewVisibility(R.id.widget_memory, View.VISIBLE)
            val memText = if (isCompact) {
                TelemetryFormatters.formatMemoryCompact(snapshot.memory, config.memoryUnit)
            } else {
                TelemetryFormatters.formatMemoryLine(snapshot.memory, config.memoryUnit)
            }
            views.setTextViewText(R.id.widget_memory, memText)
            views.setTextColor(R.id.widget_memory, secondaryColor)
        } else {
            views.setViewVisibility(R.id.widget_memory, View.GONE)
        }

        // Uptime & Storage (optional; always visible when enabled since auto-sizing prevents overflow)
        if (config.showUptimeStorage) {
            views.setViewVisibility(R.id.widget_uptime_storage, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_uptime_storage,
                TelemetryFormatters.formatUptimeAndStorage(snapshot.system)
            )
            views.setTextColor(R.id.widget_uptime_storage, secondaryColor)
        } else {
            views.setViewVisibility(R.id.widget_uptime_storage, View.GONE)
        }

        // Tap widget -> open AuraHUD Studio
        val openStudioIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openStudioPending = PendingIntent.getActivity(
            context,
            1001,
            openStudioIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openStudioPending)

        // Tap Alarm -> open system Alarms (fallback to MainActivity if no alarm app)
        val alarmIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val resolvedAlarmIntent = if (alarmIntent.resolveActivity(context.packageManager) != null) {
            alarmIntent
        } else {
            openStudioIntent
        }
        val alarmPending = PendingIntent.getActivity(
            context,
            1002,
            resolvedAlarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_alarm, alarmPending)

        return views
    }
}
