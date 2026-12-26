package com.example.mymangadexreader.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.DownloadStatus
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result as RepoResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Not "dl_tmp_": versions up to 0.1.2 could leave truncated pages there that look complete. */
internal fun downloadTempDir(cacheDir: File, chapterId: String): File =
    File(cacheDir, "dl_parts_$chapterId")

/** [outFile] only appears once the whole page is on disk, so an interrupted page is fetched again. */
internal fun downloadPageFile(client: OkHttpClient, url: String, outFile: File) {
    val request = Request.Builder().url(url).build()
    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            throw IllegalStateException("HTTP ${response.code}")
        }
        val body = response.body ?: throw IllegalStateException("Empty body")
        // Unique name: a paused worker may still be writing this page when its successor starts.
        val partFile = File.createTempFile(outFile.name, ".part", outFile.absoluteFile.parentFile)
        try {
            partFile.outputStream().use { out ->
                body.byteStream().copyTo(out)
            }
            if (!partFile.renameTo(outFile) && !outFile.exists()) throw IOException("Cannot save ${outFile.name}")
        } finally {
            partFile.delete()
        }
    }
}

private const val MAX_DOWNLOAD_ATTEMPTS = 5

/** [httpCode] is the chapter request's error status, or null for network and page errors. [attempt] starts at 0. */
internal fun shouldRetryDownload(httpCode: Int?, attempt: Int): Boolean {
    val permanent = httpCode != null && httpCode in 400..499 && httpCode !in setOf(401, 408, 429)
    return !permanent && attempt + 1 < MAX_DOWNLOAD_ATTEMPTS
}

class ChapterDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun doWork(): Result {
        val chapterId = inputData.getString(KEY_CHAPTER_ID) ?: return Result.failure()
        val chapterTitle = inputData.getString(KEY_CHAPTER_TITLE) ?: "Chapter"
        val mangaId = inputData.getString(KEY_MANGA_ID) ?: ""
        val mangaTitle = inputData.getString(KEY_MANGA_TITLE) ?: "Manga"
        val useDataSaver = inputData.getBoolean(KEY_DATA_SAVER, false)

        TokenManager.init(applicationContext)
        AppPreferences.init(applicationContext)
        DownloadManager.init(applicationContext)

        DownloadManager.updateDownloadProgress(
            chapterId = chapterId,
            mangaId = mangaId,
            mangaTitle = mangaTitle,
            chapterTitle = chapterTitle,
            downloadedPages = 0,
            totalPages = 0,
            status = DownloadStatus.DOWNLOADING
        )

        val targetDir = DownloadManager.chapterDir(chapterId)
        val tempDir = downloadTempDir(applicationContext.cacheDir, chapterId).apply {
            if (!exists()) mkdirs()
        }

        return try {
            val pagesResult = MangaRepository.getChapterPages(chapterId)
            if (pagesResult !is RepoResult.Success) {
                DownloadManager.updateDownloadProgress(
                    chapterId = chapterId,
                    mangaId = mangaId,
                    mangaTitle = mangaTitle,
                    chapterTitle = chapterTitle,
                    downloadedPages = 0,
                    totalPages = 0,
                    status = DownloadStatus.FAILED,
                    errorMessage = (pagesResult as? RepoResult.Error)?.message ?: "Không lấy được danh sách trang"
                )
                return retryOrFail((pagesResult as? RepoResult.Error)?.code)
            }
            val atHome = pagesResult.data
            val files = if (useDataSaver && atHome.chapter.dataSaver.isNotEmpty()) {
                atHome.chapter.dataSaver
            } else {
                atHome.chapter.data
            }
            val qualityPath = if (useDataSaver && atHome.chapter.dataSaver.isNotEmpty()) {
                "data-saver"
            } else {
                "data"
            }
            if (files.isEmpty()) {
                DownloadManager.updateDownloadProgress(
                    chapterId = chapterId,
                    mangaId = mangaId,
                    mangaTitle = mangaTitle,
                    chapterTitle = chapterTitle,
                    downloadedPages = 0,
                    totalPages = 0,
                    status = DownloadStatus.FAILED,
                    errorMessage = "Chương không có trang nào"
                )
                return Result.failure()
            }

            var totalBytes = 0L
            files.forEachIndexed { index, fileName ->
                if (isStopped) {
                    DownloadManager.updateDownloadProgress(
                        chapterId = chapterId,
                        mangaId = mangaId,
                        mangaTitle = mangaTitle,
                        chapterTitle = chapterTitle,
                        downloadedPages = index,
                        totalPages = files.size,
                        status = DownloadStatus.PAUSED
                    )
                    return Result.retry()
                }
                val outFile = File(tempDir, String.format(Locale.US, "page_%04d.img", index))
                if (outFile.exists() && outFile.length() > 0L) {
                    totalBytes += outFile.length()
                } else {
                    val url = "${atHome.baseUrl}/$qualityPath/${atHome.chapter.hash}/$fileName"
                    downloadPageFile(downloadClient, url, outFile)
                    // The download itself blocks, so a cancel during it only shows up here.
                    currentCoroutineContext().ensureActive()
                    totalBytes += outFile.length()
                }
                setProgress(workDataOf(KEY_PROGRESS_DONE to (index + 1), KEY_PROGRESS_TOTAL to files.size))
                DownloadManager.updateDownloadProgress(
                    chapterId = chapterId,
                    mangaId = mangaId,
                    mangaTitle = mangaTitle,
                    chapterTitle = chapterTitle,
                    downloadedPages = index + 1,
                    totalPages = files.size,
                    status = DownloadStatus.DOWNLOADING
                )
            }

            targetDir.deleteRecursively()
            targetDir.mkdirs()
            tempDir.listFiles { file -> file.extension == "img" }?.forEach { file ->
                file.copyTo(File(targetDir, file.name), overwrite = true)
            }
            tempDir.deleteRecursively()

            currentCoroutineContext().ensureActive()
            DownloadManager.saveMetadata(
                DownloadedChapterInfo(
                    chapterId = chapterId,
                    mangaId = mangaId,
                    mangaTitle = mangaTitle,
                    chapterTitle = chapterTitle,
                    pageCount = files.size,
                    totalBytes = totalBytes
                )
            )
            Result.success()
        } catch (e: Exception) {
            if (!isStopped) {
                DownloadManager.updateDownloadProgress(
                    chapterId = chapterId,
                    mangaId = mangaId,
                    mangaTitle = mangaTitle,
                    chapterTitle = chapterTitle,
                    downloadedPages = 0,
                    totalPages = 0,
                    status = DownloadStatus.FAILED,
                    errorMessage = e.localizedMessage ?: "Lỗi tải xuống"
                )
            }
            retryOrFail(httpCode = null)
        }
    }

    private fun retryOrFail(httpCode: Int?): Result =
        if (shouldRetryDownload(httpCode, runAttemptCount)) Result.retry() else Result.failure()

    companion object {
        private const val KEY_CHAPTER_ID = "chapter_id"
        private const val KEY_CHAPTER_TITLE = "chapter_title"
        private const val KEY_MANGA_ID = "manga_id"
        private const val KEY_MANGA_TITLE = "manga_title"
        private const val KEY_DATA_SAVER = "data_saver"
        const val KEY_PROGRESS_DONE = "downloaded"
        const val KEY_PROGRESS_TOTAL = "total"

        private fun uniqueWorkName(chapterId: String) = "download_chapter_$chapterId"

        fun enqueue(
            context: Context,
            chapterId: String,
            chapterTitle: String,
            mangaId: String,
            mangaTitle: String,
            dataSaver: Boolean,
            wifiOnly: Boolean = AppPreferences.downloadWifiOnly,
            chargingOnly: Boolean = AppPreferences.downloadChargingOnly,
            replaceExisting: Boolean = false
        ) {
            DownloadManager.init(context)
            DownloadManager.markQueued(chapterId, mangaId, mangaTitle, chapterTitle)

            val data = Data.Builder()
                .putString(KEY_CHAPTER_ID, chapterId)
                .putString(KEY_CHAPTER_TITLE, chapterTitle)
                .putString(KEY_MANGA_ID, mangaId)
                .putString(KEY_MANGA_TITLE, mangaTitle)
                .putBoolean(KEY_DATA_SAVER, dataSaver)
                .build()

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .build()

            val request = OneTimeWorkRequestBuilder<ChapterDownloadWorker>()
                .setInputData(data)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                uniqueWorkName(chapterId),
                if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun pause(
            context: Context,
            chapterId: String,
            mangaId: String,
            mangaTitle: String,
            chapterTitle: String,
            downloadedPages: Int,
            totalPages: Int
        ) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueWorkName(chapterId))
            DownloadManager.updateDownloadProgress(
                chapterId = chapterId,
                mangaId = mangaId,
                mangaTitle = mangaTitle,
                chapterTitle = chapterTitle,
                downloadedPages = downloadedPages,
                totalPages = totalPages,
                status = DownloadStatus.PAUSED
            )
        }

        fun cancel(context: Context, chapterId: String) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueWorkName(chapterId))
            downloadTempDir(context.applicationContext.cacheDir, chapterId).deleteRecursively()
            DownloadManager.deleteChapter(chapterId)
        }
    }
}
