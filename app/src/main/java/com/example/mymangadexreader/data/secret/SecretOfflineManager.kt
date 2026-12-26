package com.example.mymangadexreader.data.secret

import android.content.Context
import com.example.mymangadexreader.data.worker.downloadPageFile
import com.google.gson.Gson
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import java.io.File

data class SecretOfflineGallery(
    val id: Long = 0L,
    val title: String = "",
    val coverPath: String = "",
    val pagePaths: List<String> = emptyList(),
    val numPages: Int = 0,
    val downloadedAt: Long = System.currentTimeMillis()
)

data class SecretOfflineProgress(
    val galleryId: Long,
    val downloadedPages: Int,
    val totalPages: Int,
    val error: String? = null
)

/**
 * Isolated offline gallery downloader for Secret Mode.
 * Stores images under filesDir/secret_offline/<id>/ with a .nomedia marker
 * so Android MediaStore never exposes them in the device gallery.
 */
object SecretOfflineManager {
    private const val OFFLINE_DIR_NAME = "secret_offline"
    private const val META_FILE_NAME = "meta.json"
    private const val WHOLE_PAGES_MARKER = ".whole_pages"

    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private var rootDir: File? = null

    private val _offlineGalleriesFlow = MutableStateFlow<List<SecretOfflineGallery>>(emptyList())
    val offlineGalleriesFlow: StateFlow<List<SecretOfflineGallery>> = _offlineGalleriesFlow.asStateFlow()

    private val _progressFlow = MutableStateFlow<Map<Long, SecretOfflineProgress>>(emptyMap())
    val progressFlow: StateFlow<Map<Long, SecretOfflineProgress>> = _progressFlow.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (rootDir != null) return
        val dir = File(context.applicationContext.filesDir, OFFLINE_DIR_NAME)
        ensureHiddenDir(dir)
        rootDir = dir
        reloadFromDisk()
    }

    private fun ensureHiddenDir(dir: File) {
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
    }

    private fun reloadFromDisk() {
        val dir = rootDir ?: return
        val items = dir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { folder ->
                val metaFile = File(folder, META_FILE_NAME)
                if (!metaFile.exists()) return@mapNotNull null
                runCatching {
                    gson.fromJson(metaFile.readText(), SecretOfflineGallery::class.java)
                }.getOrNull()
            }
            ?.sortedByDescending { it.downloadedAt }
            ?: emptyList()
        _offlineGalleriesFlow.value = items
    }

    fun isDownloaded(galleryId: Long): Boolean =
        _offlineGalleriesFlow.value.any { it.id == galleryId && it.pagePaths.isNotEmpty() }

    fun getOfflinePageUris(galleryId: Long): List<String>? {
        val item = _offlineGalleriesFlow.value.firstOrNull { it.id == galleryId } ?: return null
        val existing = item.pagePaths.filter { File(it).exists() }
        return existing.takeIf { it.isNotEmpty() }?.map { "file://$it" }
    }

    fun getOfflineGallery(galleryId: Long): SecretOfflineGallery? =
        _offlineGalleriesFlow.value.firstOrNull { it.id == galleryId }

    fun downloadGallery(context: Context, gallery: NhentaiGalleryDto) {
        init(context)
        val baseDir = rootDir ?: return
        if (activeJobs[gallery.id]?.isActive == true) return

        val pageUrls = gallery.pageUrls()
        if (pageUrls.isEmpty()) {
            _progressFlow.update {
                it + (gallery.id to SecretOfflineProgress(gallery.id, 0, 0, "Không có trang ảnh để tải"))
            }
            return
        }

        val job = scope.launch(start = CoroutineStart.LAZY) {
            val self = currentCoroutineContext()[Job]
            val galleryDir = File(baseDir, gallery.id.toString())
            ensureHiddenDir(galleryDir)
            _progressFlow.update { it + (gallery.id to SecretOfflineProgress(gallery.id, 0, pageUrls.size)) }
            try {
                val coverUrl = gallery.coverUrl()
                var savedCoverPath = ""
                if (coverUrl.isNotBlank()) {
                    val coverFile = File(galleryDir, "cover.${guessExt(coverUrl)}")
                    if (downloadFile(NhentaiNetworkClient.imageOkHttpClient, coverUrl, coverFile)) {
                        savedCoverPath = coverFile.absolutePath
                    }
                }

                val savedPages = downloadGalleryPages(NhentaiNetworkClient.imageOkHttpClient, galleryDir, pageUrls) { done ->
                    // Checked inside update: a cancel in between must not bring the progress back.
                    _progressFlow.update {
                        if (self?.isActive == false) it
                        else it + (gallery.id to SecretOfflineProgress(gallery.id, done, pageUrls.size))
                    }
                }

                val meta = SecretOfflineGallery(
                    id = gallery.id,
                    title = gallery.displayTitle(),
                    coverPath = savedCoverPath.ifBlank { savedPages.firstOrNull().orEmpty() },
                    pagePaths = savedPages,
                    numPages = savedPages.size,
                    downloadedAt = System.currentTimeMillis()
                )
                File(galleryDir, META_FILE_NAME).writeText(gson.toJson(meta))
                _progressFlow.update { it - gallery.id }
                reloadFromDisk()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failed = SecretOfflineProgress(
                    galleryId = gallery.id,
                    downloadedPages = 0,
                    totalPages = pageUrls.size,
                    error = e.localizedMessage ?: "Lỗi tải offline"
                )
                _progressFlow.update { it + (gallery.id to failed) }
            } finally {
                // Not a newer download of the same gallery, started after this one was cancelled.
                self?.let { activeJobs.remove(gallery.id, it) }
            }
        }
        activeJobs[gallery.id] = job
        job.start()
    }

    fun cancelDownload(galleryId: Long) {
        activeJobs.remove(galleryId)?.cancel()
        _progressFlow.update { it - galleryId }
    }

    fun deleteOfflineGallery(galleryId: Long) {
        val job = activeJobs[galleryId]
        cancelDownload(galleryId)
        scope.launch {
            job?.join()
            val dir = rootDir?.let { File(it, galleryId.toString()) }
            if (dir != null && dir.exists()) {
                runCatching { dir.deleteRecursively() }
            }
            reloadFromDisk()
        }
    }

    fun clearAll(context: Context? = null) {
        val jobs = activeJobs.values.toList()
        jobs.forEach { it.cancel() }
        activeJobs.clear()
        _progressFlow.value = emptyMap()
        val dir = rootDir ?: context?.applicationContext?.filesDir?.let { File(it, OFFLINE_DIR_NAME) }
        scope.launch {
            jobs.joinAll()
            if (dir != null && dir.exists()) {
                runCatching { dir.deleteRecursively() }
                ensureHiddenDir(dir)
            }
            _offlineGalleriesFlow.value = emptyList()
        }
    }

    internal suspend fun downloadGalleryPages(
        client: OkHttpClient,
        galleryDir: File,
        pageUrls: List<String>,
        onPageDone: (Int) -> Unit
    ): List<String> {
        discardUntrustedPages(galleryDir)
        return pageUrls.mapIndexed { idx, url ->
            val target = File(galleryDir, "page_${idx + 1}.${guessExt(url)}")
            if (!target.exists() || target.length() == 0L) {
                if (!downloadFile(client, url, target)) throw IllegalStateException("Không tải được trang ${idx + 1}")
            }
            currentCoroutineContext().ensureActive()
            onPageDone(idx + 1)
            target.absolutePath
        }
    }

    /** Versions up to 0.1.2 could leave truncated pages in an unfinished gallery; [WHOLE_PAGES_MARKER] rules that out. */
    private fun discardUntrustedPages(galleryDir: File) {
        galleryDir.listFiles { file -> file.extension == "part" }?.forEach { it.delete() }
        val marker = File(galleryDir, WHOLE_PAGES_MARKER)
        if (marker.exists() || File(galleryDir, META_FILE_NAME).exists()) return
        galleryDir.listFiles { file -> file.name.startsWith("page_") }?.forEach { it.delete() }
        marker.createNewFile()
    }

    /** Returns false when the file could not be fetched; cancelling interrupts the transfer. */
    private suspend fun downloadFile(client: OkHttpClient, url: String, target: File): Boolean = try {
        runInterruptible(Dispatchers.IO) { downloadPageFile(client, url, target) }
        target.length() > 0L
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        false
    }

    private fun guessExt(url: String): String {
        val clean = url.substringBefore('?').substringAfterLast('.', "jpg").lowercase()
        return if (clean in setOf("jpg", "jpeg", "png", "gif", "webp")) clean else "jpg"
    }
}
