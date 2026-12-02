package com.example.mymangadexreader.data

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class DownloadedChapterInfo(
    val chapterId: String,
    val mangaId: String,
    val mangaTitle: String,
    val chapterTitle: String,
    val pageCount: Int,
    val totalBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis()
)

object DownloadManager {
    private const val DIR_NAME = "downloads"
    private const val META_FILE = "metadata.json"

    private lateinit var baseDir: File
    private val gson = Gson()

    private val _downloadedChapters = MutableStateFlow<Map<String, DownloadedChapterInfo>>(emptyMap())
    val downloadedChaptersFlow: StateFlow<Map<String, DownloadedChapterInfo>> = _downloadedChapters.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingIdsFlow: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    fun init(context: Context) {
        if (::baseDir.isInitialized) return
        baseDir = File(context.applicationContext.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        reloadFromDisk()
    }

    fun chapterDir(chapterId: String): File {
        check(::baseDir.isInitialized) { "DownloadManager not initialized" }
        return File(baseDir, chapterId)
    }

    fun reloadFromDisk() {
        if (!::baseDir.isInitialized) return
        val map = linkedMapOf<String, DownloadedChapterInfo>()
        baseDir.listFiles()?.forEach { dir ->
            if (dir.isDirectory) {
                val meta = File(dir, META_FILE)
                if (meta.exists()) {
                    try {
                        val info = gson.fromJson(meta.readText(), DownloadedChapterInfo::class.java)
                        if (info != null && info.chapterId.isNotBlank()) {
                            map[info.chapterId] = info
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
        _downloadedChapters.value = map
    }

    fun isChapterDownloaded(chapterId: String): Boolean {
        return chapterId in _downloadedChapters.value
    }

    fun markDownloading(chapterId: String, downloading: Boolean) {
        _downloadingIds.value = if (downloading) {
            _downloadingIds.value + chapterId
        } else {
            _downloadingIds.value - chapterId
        }
    }

    fun saveMetadata(info: DownloadedChapterInfo) {
        if (!::baseDir.isInitialized) return
        val dir = chapterDir(info.chapterId).apply { if (!exists()) mkdirs() }
        File(dir, META_FILE).writeText(gson.toJson(info))
        _downloadedChapters.value = _downloadedChapters.value + (info.chapterId to info)
    }

    fun getOfflinePageUris(chapterId: String): List<String>? {
        if (!::baseDir.isInitialized) return null
        val info = _downloadedChapters.value[chapterId] ?: return null
        val dir = chapterDir(chapterId)
        if (!dir.exists()) return null
        val files = dir.listFiles { f -> f.isFile && f.name.startsWith("page_") }
            ?.sortedBy { it.name }
            ?: return null
        if (files.isEmpty() || files.size < info.pageCount) return null
        return files.map { Uri.fromFile(it).toString() }
    }

    fun deleteChapter(chapterId: String) {
        if (!::baseDir.isInitialized) return
        chapterDir(chapterId).deleteRecursively()
        _downloadedChapters.value = _downloadedChapters.value - chapterId
    }

    fun deleteAll() {
        if (!::baseDir.isInitialized) return
        baseDir.listFiles()?.forEach { it.deleteRecursively() }
        _downloadedChapters.value = emptyMap()
    }

    fun getTotalStorageBytes(): Long {
        return _downloadedChapters.value.values.sumOf { it.totalBytes }
    }
}
