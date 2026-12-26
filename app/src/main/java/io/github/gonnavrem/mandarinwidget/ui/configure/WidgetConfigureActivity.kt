package io.github.gonnavrem.mandarinwidget.ui.configure

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.gonnavrem.mandarinwidget.MandarinApplication
import io.github.gonnavrem.mandarinwidget.ui.studio.WidgetStudioScreen
import io.github.gonnavrem.mandarinwidget.ui.studio.WidgetStudioViewModel
import io.github.gonnavrem.mandarinwidget.ui.theme.MandarinWidgetTheme
import io.github.gonnavrem.mandarinwidget.widget.MandarinWidgetProvider

/**
 * Launcher and Lock Screen widget configuration entry point (`APPWIDGET_CONFIGURE`).
 * Reuses [WidgetStudioScreen] so newly placed or reconfigured widgets match Studio 1:1.
 */
class WidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var studioViewModel: WidgetStudioViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val cancelResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, cancelResult)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val appContext = applicationContext
        val repository = MandarinApplication.from(this).container.repository
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return WidgetStudioViewModel(
                    repository = repository,
                    initialConfigureWidgetId = appWidgetId,
                    resolveWidgetSizeDp = { widgetId ->
                        MandarinWidgetProvider.resolveActiveWidgetPortraitSize(appContext, widgetId)
                    },
                    resolvePortraitScreenSizeDp = {
                        MandarinWidgetProvider.resolvePortraitScreenSizeDp(appContext)
                    }
                ) as T
            }
        }
        val viewModel = ViewModelProvider(this, factory)[WidgetStudioViewModel::class.java]
        studioViewModel = viewModel

        enableEdgeToEdge()
        setContent {
            MandarinWidgetTheme {
                WidgetStudioScreen(
                    viewModel = viewModel,
                    onConfigureComplete = {
                        val okResult = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        setResult(RESULT_OK, okResult)
                        finish()
                    },
                    onConfigureCancel = {
                        finish()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        studioViewModel?.refreshActiveWidgetSize()
    }
}
