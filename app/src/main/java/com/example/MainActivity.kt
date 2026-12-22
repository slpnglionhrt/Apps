package com.example

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.ui.AuraHudApp
import com.example.ui.theme.AuraHudTheme
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val launchedFromWidgetConfigure =
            intent?.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE &&
                appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID

        if (launchedFromWidgetConfigure) {
            val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            setResult(Activity.RESULT_OK, resultValue)
            lifecycleScope.launch {
                WidgetUpdater.updateWidgetById(
                    context = applicationContext,
                    appWidgetId = appWidgetId,
                    requestFreshLocation = false
                )
            }
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            AuraHudTheme(darkTheme = true) {
                AuraHudApp(openToCustomize = launchedFromWidgetConfigure)
            }
        }
    }
}
