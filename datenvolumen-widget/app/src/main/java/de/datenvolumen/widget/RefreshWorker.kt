package de.datenvolumen.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Fragt den Verbrauch ab und zeichnet danach alle Widgets neu. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val store = Store(applicationContext)
        store.loading = true
        UsageWidget.updateAll(applicationContext)
        try {
            store.lastUsage = Fetcher(applicationContext).fetch()
            store.lastError = null
        } catch (e: Exception) {
            store.lastError = e.message ?: "Unbekannter Fehler"
        } finally {
            store.loading = false
            UsageWidget.updateAll(applicationContext)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "datenvolumen-periodic"
        private const val NOW = "datenvolumen-now"

        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Alle 30 Minuten im Hintergrund aktualisieren. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        }

        /** Sofort aktualisieren (Tipp aufs Widget). */
        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>().build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
