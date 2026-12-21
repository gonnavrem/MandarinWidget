package io.github.gonnavrem.mandarinwidget

import android.app.Application
import android.content.Context
import io.github.gonnavrem.mandarinwidget.data.db.MandarinDatabaseHelper
import io.github.gonnavrem.mandarinwidget.data.prefs.SettingsStore
import io.github.gonnavrem.mandarinwidget.data.repository.MandarinRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val databaseHelper: MandarinDatabaseHelper = MandarinDatabaseHelper(appContext)
    val settingsStore: SettingsStore = SettingsStore(appContext)
    val repository: MandarinRepository = MandarinRepository(
        context = appContext,
        dbHelper = databaseHelper,
        settingsStore = settingsStore
    )
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}

class MandarinApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch {
            container.repository.ensureSeeded()
        }
    }

    companion object {
        fun from(context: Context): MandarinApplication {
            return context.applicationContext as MandarinApplication
        }
    }
}
