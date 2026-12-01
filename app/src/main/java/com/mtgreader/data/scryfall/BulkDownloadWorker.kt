package com.mtgreader.data.scryfall

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.mtgreader.MtgReaderApp
import com.mtgreader.R
import com.mtgreader.data.OfflineDataInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Downloads Scryfall "default_cards" bulk data and imports it into the local database. */
class BulkDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val container = (context.applicationContext as MtgReaderApp).container

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching { setForeground(foregroundInfo(0)) }
        try {
            val bulk = container.scryfall.bulkData() ?: return@withContext Result.failure(workDataOf(KEY_ERROR to "No bulk data listed"))
            val generation = container.settings.lastOfflineGeneration() + 1
            var lastReported = -1
            val count = container.scryfall.openStream(bulk.downloadUri).use { response ->
                val total = bulk.size.takeIf { it > 0 } ?: response.body!!.contentLength()
                val stream = CountingInputStream(response.body!!.byteStream()) { read ->
                    if (total > 0) {
                        val pct = (read * 100 / total).toInt().coerceIn(0, 99)
                        if (pct != lastReported) {
                            lastReported = pct
                            runBlocking {
                                setProgress(workDataOf(KEY_PROGRESS to pct))
                                runCatching { setForeground(foregroundInfo(pct)) }
                            }
                        }
                    }
                }
                BulkImporter.import(stream, generation) { batch -> container.db.cardDao().upsertAll(batch) }
            }
            if (count == 0) return@withContext Result.failure(workDataOf(KEY_ERROR to "Bulk file contained no cards"))
            container.db.cardDao().deleteBulkExcept(generation)
            container.settings.setOfflineData(
                OfflineDataInfo(generation, bulk.updatedAt, count, System.currentTimeMillis()),
            )
            container.cards.invalidateIndex()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Download failed")))
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(0)

    private fun foregroundInfo(progress: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Card data download", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("Downloading offline card data")
            .setContentText("$progress%")
            .setProgress(100, progress, progress == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val WORK_NAME = "offline-card-data"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        private const val CHANNEL_ID = "bulk_download"
        private const val NOTIFICATION_ID = 42

        fun enqueue(context: Context, wifiOnly: Boolean) {
            val request = OneTimeWorkRequestBuilder<BulkDownloadWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .setRequiresStorageNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
