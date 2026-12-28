package com.example.mymangadexreader.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.repository.Result as RepoResult
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

internal fun shouldRetryUpdateCheck(failed: Boolean, canLogIn: Boolean, attempt: Int): Boolean =
    failed && canLogIn && attempt < 2

class ChapterUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        var failed = false
        try {
            TokenManager.init(applicationContext)
            AppPreferences.init(applicationContext)
            LanguagePreference.init()
            UpdateNotificationManager.init(applicationContext)
            UpdateNotificationManager.checkForUpdates(applicationContext) { result ->
                if (result is RepoResult.Error) failed = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
        val canLogIn = TokenManager.isLoggedIn() || TokenManager.hasSavedCredentials()
        return if (shouldRetryUpdateCheck(failed, canLogIn, runAttemptCount)) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "mangadex_chapter_update_check"

        fun schedule(context: Context, enabled: Boolean, intervalHours: Long) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            val safeHours = intervalHours.coerceAtLeast(1L)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<ChapterUpdateWorker>(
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
