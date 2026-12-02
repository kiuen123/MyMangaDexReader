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
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result as RepoResult
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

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

        DownloadManager.markDownloading(chapterId, true)
        val targetDir = DownloadManager.chapterDir(chapterId)
        val tempDir = File(applicationContext.cacheDir, "dl_tmp_$chapterId").apply {
            deleteRecursively()
            mkdirs()
        }

        return try {
            val pagesResult = MangaRepository.getChapterPages(chapterId)
            if (pagesResult !is RepoResult.Success) {
                return Result.retry()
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
            if (files.isEmpty()) return Result.failure()

            var totalBytes = 0L
            files.forEachIndexed { index, fileName ->
                if (isStopped) return Result.retry()
                val url = "${atHome.baseUrl}/$qualityPath/${atHome.chapter.hash}/$fileName"
                val request = Request.Builder().url(url).build()
                downloadClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty body")
                    val outFile = File(tempDir, String.format(Locale.US, "page_%04d.img", index))
                    outFile.outputStream().use { out ->
                        body.byteStream().copyTo(out)
                    }
                    totalBytes += outFile.length()
                }
            }

            targetDir.deleteRecursively()
            targetDir.mkdirs()
            tempDir.listFiles()?.forEach { file ->
                file.copyTo(File(targetDir, file.name), overwrite = true)
            }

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
        } catch (_: Exception) {
            Result.retry()
        } finally {
            tempDir.deleteRecursively()
            DownloadManager.markDownloading(chapterId, false)
        }
    }

    companion object {
        private const val KEY_CHAPTER_ID = "chapter_id"
        private const val KEY_CHAPTER_TITLE = "chapter_title"
        private const val KEY_MANGA_ID = "manga_id"
        private const val KEY_MANGA_TITLE = "manga_title"
        private const val KEY_DATA_SAVER = "data_saver"

        fun enqueue(
            context: Context,
            chapterId: String,
            chapterTitle: String,
            mangaId: String,
            mangaTitle: String,
            dataSaver: Boolean
        ) {
            val data = Data.Builder()
                .putString(KEY_CHAPTER_ID, chapterId)
                .putString(KEY_CHAPTER_TITLE, chapterTitle)
                .putString(KEY_MANGA_ID, mangaId)
                .putString(KEY_MANGA_TITLE, mangaTitle)
                .putBoolean(KEY_DATA_SAVER, dataSaver)
                .build()

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<ChapterDownloadWorker>()
                .setInputData(data)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "download_chapter_$chapterId",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
