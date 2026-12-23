package io.github.gonnavrem.mandarinwidget.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.gonnavrem.mandarinwidget.MandarinApplication
import io.github.gonnavrem.mandarinwidget.domain.model.WidgetInstanceState
import java.util.concurrent.TimeUnit

class WidgetRotationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val repository = MandarinApplication.from(applicationContext).container.repository
        repository.ensureSeededBlocking()

        val instances = repository.getAllWidgetInstances()
        if (!WidgetInteractionLogic.requiresPeriodicRotation(instances)) {
            WorkManager.getInstance(applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            return Result.success()
        }

        val now = System.currentTimeMillis()
        for (instance in instances) {
            if (WidgetInteractionLogic.isRotationDue(instance.config, instance.lastRotatedAt, now)) {
                repository.rotateWidgetWord(instance.widgetId, now)
                MandarinWidgetProvider.updateWidget(applicationContext, instance.widgetId)
            }
        }

        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "mandarin_widget_rotation"
        private const val CHECK_INTERVAL_MINUTES = 15L

        fun syncSchedule(context: Context, instances: List<WidgetInstanceState>) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (WidgetInteractionLogic.requiresPeriodicRotation(instances)) {
                val request = PeriodicWorkRequestBuilder<WidgetRotationWorker>(
                    CHECK_INTERVAL_MINUTES,
                    TimeUnit.MINUTES
                ).build()
                workManager.enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } else {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
