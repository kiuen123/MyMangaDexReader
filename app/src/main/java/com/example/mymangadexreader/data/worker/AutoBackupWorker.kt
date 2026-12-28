package com.example.mymangadexreader.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.AutoBackupManager
import com.example.mymangadexreader.data.AutoBackupResult
import java.util.concurrent.TimeUnit

internal fun shouldRetryBackup(result: AutoBackupResult, attempt: Int): Boolean =
    result is AutoBackupResult.Failed && attempt < 2

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        AppPreferences.init(applicationContext)
        if (!AppPreferences.autoBackupEnabled) return Result.success()
        val result = AutoBackupManager.backUpNow(applicationContext)
        return if (shouldRetryBackup(result, runAttemptCount)) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "mangadex_auto_backup"

        fun schedule(context: Context, enabled: Boolean, intervalHours: Long) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val safeHours = intervalHours.coerceAtLeast(1L)
            val constraints = Constraints.Builder()
                .setRequiresStorageNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
                safeHours,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
