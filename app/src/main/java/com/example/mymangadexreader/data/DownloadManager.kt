package com.example.mymangadexreader.data

import android.content.Context
import android.net.Uri
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.DownloadedChapterEntity
import com.example.mymangadexreader.data.model.MangaData
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    PAUSED,
    FAILED
}

data class DownloadQueueItem(
    val chapterId: String,
    val mangaId: String,
    val mangaTitle: String,
    val chapterTitle: String,
    val status: DownloadStatus,
    val downloadedPages: Int = 0,
    val totalPages: Int = 0,
    val totalBytes: Long = 0,
    val downloadedAt: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)

data class DownloadedChapterInfo(
    val chapterId: String,
    val mangaId: String,
    val mangaTitle: String,
    val chapterTitle: String,
    val pageCount: Int,
    val totalBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis()
)

private val CHAPTER_NUMBER = Regex("""^\s*Ch\.(\S+)""")

/** Downloads store only the display title ("Ch.10.5 Vol.2 – ..."). Null for a chapter without a number. */
internal fun chapterNumberFromTitle(title: String): String? = CHAPTER_NUMBER.find(title)?.groupValues?.get(1)

/** Downloaded chapters of the same manga as [opened], first chapter first; unnumbered ones go last. */
internal fun offlineChapterList(
    opened: DownloadedChapterInfo,
    downloads: Collection<DownloadedChapterInfo>
): List<ChapterNavigationManager.ChapterInfo> {
    val sameManga = downloads.filter { it.mangaId == opened.mangaId && it.mangaId.isNotBlank() }
    return (sameManga + opened).distinctBy { it.chapterId }
        .map {
            ChapterNavigationManager.ChapterInfo(it.chapterId, it.chapterTitle, chapterNumberFromTitle(it.chapterTitle))
        }
        .sortedBy { it.number?.toFloatOrNull() ?: Float.MAX_VALUE }
}

/** Runs database writes one at a time in submission order, so an older state never overwrites a newer one. */
internal class OrderedWrites(scope: CoroutineScope) {
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (write in queue) {
                try {
                    write()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun submit(write: suspend () -> Unit) {
        queue.trySend(write)
    }
}

object DownloadManager {
    private const val DIR_NAME = "downloads"
    private const val META_FILE = "metadata.json"

    private lateinit var baseDir: File
    private var db: AppDatabase? = null
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writes = OrderedWrites(scope)

    private val _downloadedChapters = MutableStateFlow<Map<String, DownloadedChapterInfo>>(emptyMap())
    val downloadedChaptersFlow: StateFlow<Map<String, DownloadedChapterInfo>> = _downloadedChapters.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingIdsFlow: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    private val _queueItems = MutableStateFlow<List<DownloadQueueItem>>(emptyList())
    val queueItemsFlow: StateFlow<List<DownloadQueueItem>> = _queueItems.asStateFlow()

    fun init(context: Context) {
        if (!::baseDir.isInitialized) {
            baseDir = File(context.applicationContext.filesDir, DIR_NAME).apply {
                if (!exists()) mkdirs()
            }
        }
        if (db == null) {
            val database = AppDatabase.getInstance(context)
            db = database
            runBlocking(Dispatchers.IO) {
                database.downloadedChapterDao().observeAll().let { flow ->
                    flow.onEach { entities ->
                        val completedMap = linkedMapOf<String, DownloadedChapterInfo>()
                        val queueList = mutableListOf<DownloadQueueItem>()
                        val activeIds = mutableSetOf<String>()
                        entities.forEach { entity ->
                            val st = runCatching { DownloadStatus.valueOf(entity.status) }
                                .getOrElse { DownloadStatus.COMPLETED }
                            if (st == DownloadStatus.COMPLETED) {
                                completedMap[entity.chapterId] = entity.toModel()
                            } else {
                                if (st == DownloadStatus.QUEUED || st == DownloadStatus.DOWNLOADING) {
                                    activeIds.add(entity.chapterId)
                                }
                                queueList.add(
                                    DownloadQueueItem(
                                        chapterId = entity.chapterId,
                                        mangaId = entity.mangaId,
                                        mangaTitle = entity.mangaTitle,
                                        chapterTitle = entity.chapterTitle,
                                        status = st,
                                        downloadedPages = entity.downloadedPages,
                                        totalPages = entity.pageCount,
                                        totalBytes = entity.totalBytes,
                                        downloadedAt = entity.downloadedAt,
                                        errorMessage = entity.errorMessage
                                    )
                                )
                            }
                        }
                        _downloadedChapters.value = completedMap
                        _queueItems.value = queueList
                        _downloadingIds.value = activeIds
                    }.launchIn(scope)
                }
            }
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
        if (_downloadedChapters.value.isEmpty() && map.isNotEmpty()) {
            _downloadedChapters.value = map
        }
    }

    fun isChapterDownloaded(chapterId: String): Boolean = chapterId in _downloadedChapters.value

    fun markQueued(
        chapterId: String,
        mangaId: String,
        mangaTitle: String,
        chapterTitle: String
    ) {
        _downloadingIds.value = _downloadingIds.value + chapterId
        val entity = DownloadedChapterEntity(
            chapterId = chapterId,
            mangaId = mangaId,
            mangaTitle = mangaTitle,
            chapterTitle = chapterTitle,
            pageCount = 0,
            totalBytes = 0L,
            downloadedAt = System.currentTimeMillis(),
            status = DownloadStatus.QUEUED.name,
            downloadedPages = 0
        )
        db?.let { database ->
            writes.submit { database.downloadedChapterDao().upsert(entity) }
        }
    }

    fun updateDownloadProgress(
        chapterId: String,
        mangaId: String,
        mangaTitle: String,
        chapterTitle: String,
        downloadedPages: Int,
        totalPages: Int,
        status: DownloadStatus = DownloadStatus.DOWNLOADING,
        errorMessage: String? = null
    ) {
        // Active chapters are added when their row changes; adding them here could revive a cancelled one.
        if (status != DownloadStatus.DOWNLOADING && status != DownloadStatus.QUEUED) {
            _downloadingIds.value = _downloadingIds.value - chapterId
        }
        val entity = DownloadedChapterEntity(
            chapterId = chapterId,
            mangaId = mangaId,
            mangaTitle = mangaTitle,
            chapterTitle = chapterTitle,
            pageCount = totalPages,
            totalBytes = 0L,
            downloadedAt = System.currentTimeMillis(),
            status = status.name,
            downloadedPages = downloadedPages,
            errorMessage = errorMessage
        )
        db?.let { database ->
            writes.submit {
                // A cancelled chapter has no row any more: late worker progress must not bring it back.
                val dao = database.downloadedChapterDao()
                if (dao.getById(chapterId) != null) dao.upsert(entity)
            }
        }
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
        _downloadingIds.value = _downloadingIds.value - info.chapterId

        db?.let { database ->
            writes.submit {
                database.downloadedChapterDao().upsert(
                    DownloadedChapterEntity(
                        chapterId = info.chapterId,
                        mangaId = info.mangaId,
                        mangaTitle = info.mangaTitle,
                        chapterTitle = info.chapterTitle,
                        pageCount = info.pageCount,
                        totalBytes = info.totalBytes,
                        downloadedAt = info.downloadedAt,
                        status = DownloadStatus.COMPLETED.name,
                        downloadedPages = info.pageCount
                    )
                )
            }
        }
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

    /** The last chapter list that came from downloads, to tell it from one loaded online. */
    private var offlineList: List<ChapterNavigationManager.ChapterInfo>? = null

    /** Call before opening a downloaded chapter: sets up next/previous chapter and the reading history. */
    suspend fun prepareToRead(info: DownloadedChapterInfo) {
        prepareToRead(
            info = info,
            downloads = _downloadedChapters.value.values,
            manga = OfflineCacheManager.getCachedMangaDetail(info.mangaId)?.data
        )
    }

    internal fun prepareToRead(info: DownloadedChapterInfo, downloads: Collection<DownloadedChapterInfo>, manga: MangaData?) {
        val mangaId = info.mangaId.takeIf { it.isNotBlank() }
        val mangaTitle = info.mangaTitle.ifBlank { manga?.attributes?.getTitle().orEmpty() }
        val loaded = ChapterNavigationManager.snapshot()
        // A single chapter is only a placeholder that the reader or the history made while offline.
        val keepLoaded = mangaId != null && loaded.mangaId == mangaId && loaded.chapters.size > 1 &&
            loaded.chapters != offlineList && loaded.chapters.any { it.id == info.chapterId }
        val chapters = if (keepLoaded) loaded.chapters else offlineChapterList(info, downloads).also { offlineList = it }
        ChapterNavigationManager.setChapterList(
            list = chapters,
            clickedChapterId = info.chapterId,
            mangaId = mangaId,
            mangaTitle = mangaTitle,
            mangaTags = manga?.genreNames().orEmpty()
        )

        if (mangaId == null) return
        val previous = ReadingHistoryManager.entriesFlow.value.firstOrNull { it.mangaId == mangaId }
        ReadingHistoryManager.saveEntry(
            ReadingHistoryEntry(
                mangaId = mangaId,
                mangaTitle = mangaTitle,
                coverUrl = manga?.coverUrl() ?: previous?.coverUrl,
                chapterId = info.chapterId,
                chapterTitle = info.chapterTitle,
                currentPage = ReadingHistoryManager.getSavedPage(info.chapterId),
                totalPages = info.pageCount
            )
        )
    }

    fun deleteChapter(chapterId: String) {
        if (::baseDir.isInitialized) {
            chapterDir(chapterId).deleteRecursively()
        }
        _downloadedChapters.value = _downloadedChapters.value - chapterId
        _downloadingIds.value = _downloadingIds.value - chapterId
        db?.let { database ->
            writes.submit { database.downloadedChapterDao().deleteById(chapterId) }
        }
    }

    fun deleteAll() {
        if (::baseDir.isInitialized) {
            baseDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        _downloadedChapters.value = emptyMap()
        _downloadingIds.value = emptySet()
        db?.let { database ->
            writes.submit { database.downloadedChapterDao().deleteAll() }
        }
    }

    fun getTotalStorageBytes(): Long = _downloadedChapters.value.values.sumOf { it.totalBytes }
}
