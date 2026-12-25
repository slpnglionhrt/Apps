package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.ActivityTracker
import com.example.data.TelemetryFormatters
import com.example.data.TelemetryReader
import com.example.data.WidgetConfigRepository
import com.example.model.ActivityTelemetry
import com.example.model.ClockStyle
import com.example.model.DistanceUnit
import com.example.model.FitnessAccentStyle
import com.example.model.SurfaceStyle
import com.example.model.TelemetryLine
import com.example.model.TelemetrySnapshot
import com.example.model.TextTone
import com.example.model.WidgetConfig

internal data class WidgetDimensionProfile(
    val braceHeightDp: Float,
    val braceWidthDp: Float,
    val solarTextSp: Float,
    val primaryStatRowHeightDp: Float,
    val secondaryStatRowHeightDp: Float,
    val useWeightedStatRows: Boolean = false
)

private data class RenderedStatLine(
    val text: String,
    val color: Int,
    val isPrimary: Boolean
)

object WidgetUpdater {

    private const val NOOP_REQUEST_CODE = 9001

    internal val STAT_SLOT_IDS = intArrayOf(
        R.id.widget_stat_slot_0,
        R.id.widget_stat_slot_1,
        R.id.widget_stat_slot_2,
        R.id.widget_stat_slot_3,
        R.id.widget_stat_slot_4,
        R.id.widget_stat_slot_5
    )

    fun hasAnyActiveWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val hudIds = manager.getAppWidgetIds(ComponentName(context, AuraHudWidgetProvider::class.java))
        val fitnessIds = manager.getAppWidgetIds(ComponentName(context, AuraFitnessWidgetProvider::class.java))
        return hudIds.isNotEmpty() || fitnessIds.isNotEmpty()
    }

    fun pushSnapshotToWidgets(
        context: Context,
        snapshot: TelemetrySnapshot,
        config: WidgetConfig
    ) {
        cancelLegacyLaunchPendingIntents(context)
        val manager = AppWidgetManager.getInstance(context)
        val hudIds = manager.getAppWidgetIds(ComponentName(context, AuraHudWidgetProvider::class.java))
        val fitnessIds = manager.getAppWidgetIds(ComponentName(context, AuraFitnessWidgetProvider::class.java))

        if (hudIds.isEmpty() && fitnessIds.isEmpty()) {
            WidgetUpdateWorker.cancelAll(context)
            return
        }

        for (appWidgetId in hudIds) {
            updateSingleWidget(context, manager, appWidgetId, snapshot, config)
        }
        for (appWidgetId in fitnessIds) {
            val fitnessViews = buildFitnessRemoteViews(context, snapshot.activity, config)
            manager.updateAppWidget(appWidgetId, fitnessViews)
        }

        if (hudIds.isNotEmpty()) {
            WidgetUpdateWorker.syncAdaptiveSchedule(
                context = context,
                isActivelyCharging = snapshot.battery.isCharging && !snapshot.battery.isFull
            )
        } else {
            WidgetUpdateWorker.schedulePeriodic(context)
        }
    }

    fun pushFitnessSnapshotToWidgets(
        context: Context,
        activity: ActivityTelemetry,
        config: WidgetConfig
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val fitnessIds = manager.getAppWidgetIds(ComponentName(context, AuraFitnessWidgetProvider::class.java))
        if (fitnessIds.isEmpty()) {
            if (!hasAnyActiveWidgets(context)) {
                WidgetUpdateWorker.cancelAll(context)
            }
            return
        }
        for (appWidgetId in fitnessIds) {
            val fitnessViews = buildFitnessRemoteViews(context, activity, config)
            manager.updateAppWidget(appWidgetId, fitnessViews)
        }
        WidgetUpdateWorker.schedulePeriodic(context)
    }

    suspend fun updateAllWidgets(
        context: Context,
        requestFreshLocation: Boolean = false,
        forceActivityRefresh: Boolean = false
    ) {
        cancelLegacyLaunchPendingIntents(context)
        val manager = AppWidgetManager.getInstance(context)
        val hudIds = manager.getAppWidgetIds(ComponentName(context, AuraHudWidgetProvider::class.java))
        val fitnessIds = manager.getAppWidgetIds(ComponentName(context, AuraFitnessWidgetProvider::class.java))

        if (hudIds.isEmpty() && fitnessIds.isEmpty()) {
            WidgetUpdateWorker.cancelAll(context)
            return
        }

        val repo = WidgetConfigRepository(context)
        val config = repo.getConfig()

        if (hudIds.isNotEmpty()) {
            val reader = TelemetryReader(context, repo)
            val snapshot = reader.captureSnapshot(
                config = config,
                requestFreshLocation = requestFreshLocation,
                forceActivityRefresh = forceActivityRefresh
            )
            pushSnapshotToWidgets(context, snapshot, config)
        } else {
            val activity = ActivityTracker.readActivity(
                context = context,
                configRepository = repo,
                dataSource = config.activityDataSource,
                forceRefresh = forceActivityRefresh
            )
            pushFitnessSnapshotToWidgets(context, activity, config)
        }
    }

    suspend fun updateFitnessWidgets(
        context: Context,
        forceActivityRefresh: Boolean = false
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val fitnessIds = manager.getAppWidgetIds(ComponentName(context, AuraFitnessWidgetProvider::class.java))
        if (fitnessIds.isEmpty()) {
            if (!hasAnyActiveWidgets(context)) {
                WidgetUpdateWorker.cancelAll(context)
            }
            return
        }
        val repo = WidgetConfigRepository(context)
        val config = repo.getConfig()
        val activity = ActivityTracker.readActivity(
            context = context,
            configRepository = repo,
            dataSource = config.activityDataSource,
            forceRefresh = forceActivityRefresh
        )
        pushFitnessSnapshotToWidgets(context, activity, config)
    }

    suspend fun updateFitnessWidgetById(context: Context, appWidgetId: Int) {
        val manager = AppWidgetManager.getInstance(context)
        val repo = WidgetConfigRepository(context)
        val config = repo.getConfig()
        val activity = ActivityTracker.readActivity(context, repo, config.activityDataSource)
        val fitnessViews = buildFitnessRemoteViews(context, activity, config)
        manager.updateAppWidget(appWidgetId, fitnessViews)
    }

    suspend fun updateWidgetById(
        context: Context,
        appWidgetId: Int,
        requestFreshLocation: Boolean = false
    ) {
        cancelLegacyLaunchPendingIntents(context)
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
                braceHeightDp = 18f, braceWidthDp = 8f, solarTextSp = 10.5f,
                primaryStatRowHeightDp = 15.5f, secondaryStatRowHeightDp = 14.5f
            )
            val wideProfile = WidgetDimensionProfile(
                braceHeightDp = 28f, braceWidthDp = 10f, solarTextSp = 11.5f,
                primaryStatRowHeightDp = 18f, secondaryStatRowHeightDp = 17f,
                useWeightedStatRows = true
            )
            val balancedProfile = WidgetDimensionProfile(
                braceHeightDp = 38f, braceWidthDp = 13f, solarTextSp = 13.5f,
                primaryStatRowHeightDp = 19.5f, secondaryStatRowHeightDp = 18.5f
            )
            val largeProfile = WidgetDimensionProfile(
                braceHeightDp = 46f, braceWidthDp = 16f, solarTextSp = 15.5f,
                primaryStatRowHeightDp = 22f, secondaryStatRowHeightDp = 20.5f
            )
            val xlProfile = WidgetDimensionProfile(
                braceHeightDp = 54f, braceWidthDp = 18f, solarTextSp = 17.5f,
                primaryStatRowHeightDp = 24f, secondaryStatRowHeightDp = 22.5f
            )

            RemoteViews(
                mapOf(
                    SizeF(110f, 72f) to buildRemoteViews(context, R.layout.widget_aurahud_compact, snapshot, config, compactProfile, isCompact = true),
                    SizeF(220f, 100f) to buildRemoteViews(context, R.layout.widget_aurahud_wide, snapshot, config, wideProfile, isCompact = false),
                    SizeF(220f, 175f) to buildRemoteViews(context, R.layout.widget_aurahud_standard, snapshot, config, balancedProfile, isCompact = false),
                    SizeF(240f, 250f) to buildRemoteViews(context, R.layout.widget_aurahud_expanded, snapshot, config, largeProfile, isCompact = false),
                    SizeF(300f, 340f) to buildRemoteViews(context, R.layout.widget_aurahud_expanded, snapshot, config, xlProfile, isCompact = false)
                )
            )
        } else {
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 260)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 280)
            val (layoutRes, isCompact) = when {
                minWidth < 200 -> R.layout.widget_aurahud_compact to true
                minHeight < 165 -> R.layout.widget_aurahud_wide to false
                minHeight < 245 -> R.layout.widget_aurahud_standard to false
                else -> R.layout.widget_aurahud_expanded to false
            }
            val defaultProfile = WidgetDimensionProfile(
                braceHeightDp = 44f, braceWidthDp = 15f, solarTextSp = 15f,
                primaryStatRowHeightDp = 21f, secondaryStatRowHeightDp = 19.5f,
                useWeightedStatRows = layoutRes == R.layout.widget_aurahud_wide
            )
            buildRemoteViews(context, layoutRes, snapshot, config, defaultProfile, isCompact)
        }

        manager.updateAppWidget(appWidgetId, remoteViews)
    }

    internal fun buildRemoteViews(
        context: Context,
        layoutRes: Int,
        snapshot: TelemetrySnapshot,
        config: WidgetConfig,
        profile: WidgetDimensionProfile,
        isCompact: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)

        // Surface background
        val bgRes = surfaceBackgroundRes(config.surfaceStyle)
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

        // Scale brace dimensions on API 31+ without disabling native TextView auto-sizing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setViewLayoutHeight(R.id.widget_brace_left, profile.braceHeightDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutWidth(R.id.widget_brace_left, profile.braceWidthDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.widget_brace_right, profile.braceHeightDp, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutWidth(R.id.widget_brace_right, profile.braceWidthDp, TypedValue.COMPLEX_UNIT_DIP)
        }

        // Clock (auto-updates every minute natively with zero battery drain)
        val showClock = config.showClock && config.clockStyle != ClockStyle.HIDDEN
        views.setViewVisibility(R.id.widget_clock, if (showClock) View.VISIBLE else View.GONE)
        if (showClock) {
            val (fmt12, fmt24) = when (config.clockStyle) {
                ClockStyle.STANDARD_COLON -> "hh:mm" to "HH:mm"
                ClockStyle.STANDARD_12H -> "h:mm" to "h:mm"
                ClockStyle.STANDARD_24H -> "HH:mm" to "HH:mm"
                ClockStyle.COMPACT_NO_COLON -> "hhmm" to "HHmm"
                ClockStyle.HIDDEN -> "hh:mm" to "HH:mm"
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
            views.setTextViewTextSize(R.id.widget_sunrise, TypedValue.COMPLEX_UNIT_SP, profile.solarTextSp)
            views.setTextViewTextSize(R.id.widget_sunset, TypedValue.COMPLEX_UNIT_SP, profile.solarTextSp)
            views.setTextColor(R.id.widget_sunrise, secondaryColor)
            views.setTextColor(R.id.widget_sunset, secondaryColor)
            views.setInt(R.id.widget_brace_left, "setColorFilter", secondaryColor)
            views.setInt(R.id.widget_brace_right, "setColorFilter", secondaryColor)
        } else {
            views.setViewVisibility(R.id.widget_city, View.GONE)
            views.setViewVisibility(R.id.widget_solar_container, View.GONE)
        }

        // Build bottom telemetry rows in the user's chosen order (charging detail stays under Battery)
        val renderedLines = buildList {
            for (line in TelemetryLine.normalize(config.telemetryOrder)) {
                when (line) {
                    TelemetryLine.ALARM -> {
                        if (config.showAlarm) {
                            add(
                                RenderedStatLine(
                                    text = TelemetryFormatters.formatAlarmLine(snapshot.alarm),
                                    color = primaryColor,
                                    isPrimary = true
                                )
                            )
                        }
                    }
                    TelemetryLine.UPTIME -> {
                        if (config.showUptimeStorage) {
                            add(
                                RenderedStatLine(
                                    text = TelemetryFormatters.formatUptimeLine(snapshot.system),
                                    color = secondaryColor,
                                    isPrimary = false
                                )
                            )
                        }
                    }
                    TelemetryLine.BATTERY -> {
                        if (config.showBattery) {
                            add(
                                RenderedStatLine(
                                    text = TelemetryFormatters.formatBatteryHeadline(snapshot.battery, config.tempUnit),
                                    color = primaryColor,
                                    isPrimary = true
                                )
                            )
                            val chargingText = TelemetryFormatters.formatChargingDetails(snapshot.battery, use24h)
                            if (chargingText != null) {
                                add(
                                    RenderedStatLine(
                                        text = chargingText,
                                        color = accentChargeColor,
                                        isPrimary = false
                                    )
                                )
                            }
                        }
                    }
                    TelemetryLine.STORAGE -> {
                        if (config.showUptimeStorage) {
                            add(
                                RenderedStatLine(
                                    text = TelemetryFormatters.formatStorageLine(snapshot.system),
                                    color = secondaryColor,
                                    isPrimary = false
                                )
                            )
                        }
                    }
                    TelemetryLine.MEMORY -> {
                        if (config.showMemory) {
                            val memText = if (isCompact) {
                                TelemetryFormatters.formatMemoryCompact(snapshot.memory, config.memoryUnit)
                            } else {
                                TelemetryFormatters.formatMemoryLine(snapshot.memory, config.memoryUnit)
                            }
                            add(
                                RenderedStatLine(
                                    text = memText,
                                    color = secondaryColor,
                                    isPrimary = false
                                )
                            )
                        }
                    }
                }
            }
        }

        for (index in STAT_SLOT_IDS.indices) {
            val slotId = STAT_SLOT_IDS[index]
            val item = renderedLines.getOrNull(index)
            if (item != null) {
                views.setViewVisibility(slotId, View.VISIBLE)
                views.setTextViewText(slotId, item.text)
                views.setTextColor(slotId, item.color)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !profile.useWeightedStatRows) {
                    val rowHeight = if (item.isPrimary) {
                        profile.primaryStatRowHeightDp
                    } else {
                        profile.secondaryStatRowHeightDp
                    }
                    views.setViewLayoutHeight(slotId, rowHeight, TypedValue.COMPLEX_UNIT_DIP)
                }
            } else {
                views.setViewVisibility(slotId, View.GONE)
                views.setTextViewText(slotId, "")
            }
        }

        // Explicitly bind a silent, no-op broadcast PendingIntent to the root and all primary
        // telemetry views. This both overrides any launcher fallback that opens the app when a
        // widget has no PendingIntent AND overwrites any cached click listener during reapply(),
        // while keeping native long-press (resize/move/remove) fully intact.
        val noOpPendingIntent = buildNoOpPendingIntent(context)
        val nonInteractiveViewIds = intArrayOf(
            R.id.widget_root,
            R.id.widget_clock,
            R.id.widget_city,
            R.id.widget_solar_container
        ) + STAT_SLOT_IDS
        for (viewId in nonInteractiveViewIds) {
            views.setOnClickPendingIntent(viewId, noOpPendingIntent)
        }
        return views
    }

    internal fun buildFitnessRemoteViews(
        context: Context,
        activity: ActivityTelemetry,
        config: WidgetConfig
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_fitness_3x1)

        val bgRes = surfaceBackgroundRes(config.fitnessSurfaceStyle)
        views.setInt(R.id.fitness_widget_root, "setBackgroundResource", bgRes)

        val primaryColor = when (config.fitnessTextTone) {
            TextTone.PURE_WHITE -> Color.parseColor("#FFFFFFFF")
            TextTone.WARM_IVORY -> Color.parseColor("#FFFFF4DF")
            TextTone.INK_DARK -> Color.parseColor("#FF14211D")
        }
        val secondaryColor = when (config.fitnessTextTone) {
            TextTone.PURE_WHITE -> Color.parseColor("#E6FFFFFF")
            TextTone.WARM_IVORY -> Color.parseColor("#E6F6E5C5")
            TextTone.INK_DARK -> Color.parseColor("#D91A2A25")
        }
        val dividerColor = when (config.fitnessTextTone) {
            TextTone.INK_DARK -> Color.parseColor("#3314211D")
            else -> Color.parseColor("#38FFFFFF")
        }
        val isDarkText = config.fitnessTextTone == TextTone.INK_DARK
        val (stepsTint, caloriesTint, distanceTint) = when (config.fitnessAccentStyle) {
            FitnessAccentStyle.VIVID -> if (isDarkText) {
                Triple(Color.parseColor("#FF16794B"), Color.parseColor("#FFB55E00"), Color.parseColor("#FF1A6FA8"))
            } else {
                Triple(Color.parseColor("#FF6BE2A8"), Color.parseColor("#FFF4B860"), Color.parseColor("#FF7CCBF7"))
            }
            FitnessAccentStyle.MONOCHROME -> Triple(secondaryColor, secondaryColor, secondaryColor)
            FitnessAccentStyle.BOTANICAL -> if (isDarkText) {
                Triple(Color.parseColor("#FF1D6B4A"), Color.parseColor("#FF3C7A57"), Color.parseColor("#FF2A6F68"))
            } else {
                Triple(Color.parseColor("#FF80E2B5"), Color.parseColor("#FFA6E3A1"), Color.parseColor("#FF79D8C8"))
            }
            FitnessAccentStyle.SUNSET -> if (isDarkText) {
                Triple(Color.parseColor("#FFB34B2E"), Color.parseColor("#FFB55E00"), Color.parseColor("#FF9E6B15"))
            } else {
                Triple(Color.parseColor("#FFFF9B7A"), Color.parseColor("#FFF4B860"), Color.parseColor("#FFFFD57E"))
            }
        }

        val stepsText = if (activity.hasPermission) {
            TelemetryFormatters.formatStepsCount(activity.stepsToday)
        } else {
            "--"
        }
        val caloriesText = if (activity.hasPermission) {
            TelemetryFormatters.formatCaloriesValue(activity.caloriesKcal)
        } else {
            "--"
        }
        val distanceText = if (activity.hasPermission) {
            TelemetryFormatters.formatDistanceValue(activity.distanceMeters, config.distanceUnit)
        } else {
            "--"
        }
        val distanceLabel = when (config.distanceUnit) {
            DistanceUnit.MILES -> context.getString(R.string.activity_label_miles)
            DistanceUnit.KILOMETERS -> context.getString(R.string.activity_label_km)
        }

        views.setTextViewText(R.id.fitness_steps_value, stepsText)
        views.setTextViewText(R.id.fitness_calories_value, caloriesText)
        views.setTextViewText(R.id.fitness_distance_value, distanceText)
        views.setTextViewText(R.id.fitness_steps_label, context.getString(R.string.activity_label_steps))
        views.setTextViewText(R.id.fitness_calories_label, context.getString(R.string.activity_label_calories))
        views.setTextViewText(R.id.fitness_distance_label, distanceLabel)

        views.setTextColor(R.id.fitness_steps_value, primaryColor)
        views.setTextColor(R.id.fitness_calories_value, primaryColor)
        views.setTextColor(R.id.fitness_distance_value, primaryColor)
        views.setTextColor(R.id.fitness_steps_label, secondaryColor)
        views.setTextColor(R.id.fitness_calories_label, secondaryColor)
        views.setTextColor(R.id.fitness_distance_label, secondaryColor)

        views.setInt(R.id.fitness_steps_icon, "setColorFilter", stepsTint)
        views.setInt(R.id.fitness_calories_icon, "setColorFilter", caloriesTint)
        views.setInt(R.id.fitness_distance_icon, "setColorFilter", distanceTint)
        views.setInt(R.id.fitness_divider_1, "setBackgroundColor", dividerColor)
        views.setInt(R.id.fitness_divider_2, "setBackgroundColor", dividerColor)

        // Bind silent no-op broadcast PendingIntent so tapping the 3x1 widget does not launch the app
        val noOpPendingIntent = buildNoOpPendingIntent(context)
        val nonInteractiveIds = intArrayOf(
            R.id.fitness_widget_root,
            R.id.fitness_steps_col,
            R.id.fitness_calories_col,
            R.id.fitness_distance_col,
            R.id.fitness_steps_value,
            R.id.fitness_calories_value,
            R.id.fitness_distance_value
        )
        for (viewId in nonInteractiveIds) {
            views.setOnClickPendingIntent(viewId, noOpPendingIntent)
        }
        return views
    }

    internal fun surfaceBackgroundRes(style: SurfaceStyle): Int = when (style) {
        SurfaceStyle.TRANSPARENT -> R.drawable.widget_bg_transparent
        SurfaceStyle.FROSTED_GLASS -> R.drawable.widget_bg_frosted
        SurfaceStyle.OBSIDIAN -> R.drawable.widget_bg_obsidian
        SurfaceStyle.LIGHT_GLASS -> R.drawable.widget_bg_light_frosted
    }

    internal fun buildNoOpPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, AuraHudWidgetProvider::class.java).apply {
            action = AuraHudWidgetProvider.ACTION_WIDGET_NOOP
        }
        return PendingIntent.getBroadcast(
            context,
            NOOP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelLegacyLaunchPendingIntents(context: Context) {
        val legacyFlags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        val requestCodes = intArrayOf(0, 1, 100, 1000, 1001, 1002, 2000, 2001)
        val intents = listOf(
            Intent(context, MainActivity::class.java),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        )
        for (intent in intents) {
            for (code in requestCodes) {
                runCatching {
                    PendingIntent.getActivity(context, code, intent, legacyFlags)?.cancel()
                }
            }
        }
    }
}
