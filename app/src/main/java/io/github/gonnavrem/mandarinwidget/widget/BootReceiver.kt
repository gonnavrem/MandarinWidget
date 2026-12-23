package io.github.gonnavrem.mandarinwidget.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.gonnavrem.mandarinwidget.MandarinApplication
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val container = MandarinApplication.from(context).container
        container.applicationScope.launch {
            try {
                container.repository.ensureSeededBlocking()
                val instances = container.repository.getAllWidgetInstances()
                WidgetRotationWorker.syncSchedule(context, instances)
                MandarinWidgetProvider.updateAllWidgets(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
