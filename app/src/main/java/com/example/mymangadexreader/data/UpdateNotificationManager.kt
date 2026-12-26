package com.example.mymangadexreader.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.mymangadexreader.MainActivity
import com.example.mymangadexreader.R
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import com.example.mymangadexreader.data.worker.ChapterDownloadWorker
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object UpdateNotificationManager {

    private const val PREFS_NAME = "manga_update_notifications"
    private const val KEY_MARKERS = "last_seen_markers"
    private const val KEY_UNREAD_IDS = "unread_updated_ids"
    private const val KEY_HAS_BASELINE = "has_baseline"
    private const val CHANNEL_ID = "manga_updates"
    private const val NOTIFICATION_ID = 1001

    private lateinit var prefs: SharedPreferences
    private val gson = Gson()
    private val checkMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _unreadUpdatedIds = MutableStateFlow<Set<String>>(emptySet())
    val unreadUpdatedIdsFlow: StateFlow<Set<String>> = _unreadUpdatedIds.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCountFlow: StateFlow<Int> = _unreadCount.asStateFlow()

    private var savedMarkers: MutableMap<String, String> = mutableMapOf()
    private var hasBaseline: Boolean = false

    fun init(context: Context) {
        loadState(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        createNotificationChannel(context)
    }

    internal fun loadState(storage: SharedPreferences) {
        prefs = storage
        hasBaseline = prefs.getBoolean(KEY_HAS_BASELINE, false)
        loadMarkersFromPrefs()
        loadUnreadIdsFromPrefs()
    }

    /**
     * Fetching and comparing happen under one lock: an older result handled after a newer one would look like another
     * update. The returned download job runs in [scope], because the chapter counts as announced from here on.
     */
    internal suspend fun fetchAndHandle(
        fetch: suspend () -> Result<List<TrackedMangaItem>>,
        notify: (List<MangaData>) -> Unit,
        autoDownload: suspend (List<MangaData>) -> Unit
    ): Job? = checkMutex.withLock {
        val result = fetch()
        if (result !is Result.Success) return@withLock null
        val newlyUpdated = processFetchedManga(result.data.map { it.manga })
        if (newlyUpdated.isEmpty()) return@withLock null
        notify(newlyUpdated)
        scope.launch { autoDownload(newlyUpdated) }
    }

    fun markerFor(manga: MangaData): String? {
        return manga.attributes.latestUploadedChapter?.takeIf { it.isNotBlank() }
            ?: manga.attributes.lastChapter?.takeIf { it.isNotBlank() }
            ?: manga.attributes.updatedAt?.takeIf { it.isNotBlank() }
    }

    fun detectUpdatedManga(
        previousMarkers: Map<String, String>,
        currentManga: List<MangaData>
    ): List<MangaData> {
        return currentManga.filter { manga ->
            val prev = previousMarkers[manga.id]
            val curr = markerFor(manga)
            prev != null && curr != null && prev != curr
        }
    }

    /** Loads the tracked manga; [onLoaded] gets the result before chapters are queued for download. */
    suspend fun checkForUpdates(context: Context, onLoaded: (Result<List<TrackedMangaItem>>) -> Unit = {}) {
        if (!::prefs.isInitialized) return
        val appContext = context.applicationContext
        fetchAndHandle(
            fetch = { MangaRepository.getTrackedMangaUpdates().also(onLoaded) },
            notify = { showSystemNotification(appContext, it) },
            autoDownload = { if (AppPreferences.autoDownloadNewChapters) autoDownloadLatestChapters(appContext, it) }
        )?.join()
    }

    private suspend fun autoDownloadLatestChapters(context: Context, updatedManga: List<MangaData>) {
        DownloadManager.init(context)
        ReadingHistoryManager.init(context)
        val langCode = AppPreferences.languageCode
        updatedManga.take(5).forEach { manga ->
            val chaptersRes = MangaRepository.getMangaChapters(manga.id, langCode)
            if (chaptersRes is Result.Success) {
                val latest = chaptersRes.data.data
                    .sortedByDescending { it.attributes.chapter?.toFloatOrNull() ?: -1f }
                    .firstOrNull()
                    ?: return@forEach
                if (!ReadingHistoryManager.isChapterRead(latest.id) &&
                    !DownloadManager.isChapterDownloaded(latest.id) &&
                    latest.id !in DownloadManager.downloadingIdsFlow.value
                ) {
                    ChapterDownloadWorker.enqueue(
                        context = context,
                        chapterId = latest.id,
                        chapterTitle = latest.attributes.getDisplayTitle(),
                        mangaId = manga.id,
                        mangaTitle = manga.attributes.getTitle(),
                        dataSaver = AppPreferences.dataSaver
                    )
                }
            }
        }
    }

    private fun processFetchedManga(mangaList: List<MangaData>): List<MangaData> {
        if (!::prefs.isInitialized) return emptyList()

        val newlyUpdated = if (hasBaseline) {
            detectUpdatedManga(savedMarkers, mangaList)
        } else {
            emptyList()
        }

        // Update saved markers for all currently tracked manga
        val updatedMarkers = savedMarkers.toMutableMap()
        mangaList.forEach { manga ->
            markerFor(manga)?.let { updatedMarkers[manga.id] = it }
        }
        savedMarkers = updatedMarkers
        hasBaseline = true
        saveMarkersToPrefs()

        if (newlyUpdated.isNotEmpty()) {
            val unread = _unreadUpdatedIds.value.toMutableSet()
            newlyUpdated.forEach { unread.add(it.id) }
            updateUnreadIds(unread)
        }
        return newlyUpdated
    }

    fun markMangaAsRead(mangaId: String) {
        if (!::prefs.isInitialized) return
        if (mangaId in _unreadUpdatedIds.value) {
            updateUnreadIds(_unreadUpdatedIds.value - mangaId)
        }
    }

    fun markAllAsRead() {
        if (!::prefs.isInitialized) return
        if (_unreadUpdatedIds.value.isNotEmpty()) {
            updateUnreadIds(emptySet())
        }
    }

    private fun updateUnreadIds(ids: Set<String>) {
        _unreadUpdatedIds.value = ids
        _unreadCount.value = ids.size
        prefs.edit().putString(KEY_UNREAD_IDS, gson.toJson(ids.toList())).apply()
    }

    private fun loadMarkersFromPrefs() {
        val json = prefs.getString(KEY_MARKERS, null) ?: return
        try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            val loaded: Map<String, String>? = gson.fromJson(json, type)
            if (loaded != null) {
                savedMarkers = loaded.toMutableMap()
            }
        } catch (_: Exception) {
            savedMarkers = mutableMapOf()
        }
    }

    private fun saveMarkersToPrefs() {
        prefs.edit()
            .putBoolean(KEY_HAS_BASELINE, hasBaseline)
            .putString(KEY_MARKERS, gson.toJson(savedMarkers))
            .apply()
    }

    private fun loadUnreadIdsFromPrefs() {
        val json = prefs.getString(KEY_UNREAD_IDS, null) ?: return
        try {
            val type = object : TypeToken<List<String>>() {}.type
            val list: List<String>? = gson.fromJson(json, type)
            val set = list?.toSet() ?: emptySet()
            _unreadUpdatedIds.value = set
            _unreadCount.value = set.size
        } catch (_: Exception) {
            _unreadUpdatedIds.value = emptySet()
            _unreadCount.value = 0
        }
    }

    private fun createNotificationChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Cập nhật truyện",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Thông báo khi truyện trong Thư viện hoặc MDList có chương mới"
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    private fun showSystemNotification(context: Context, updatedManga: List<MangaData>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (updatedManga.size == 1) {
            "Truyện mới cập nhật: ${updatedManga.first().attributes.getTitle()}"
        } else {
            "Có ${updatedManga.size} truyện mới cập nhật"
        }

        val contentText = updatedManga.take(3).joinToString(", ") { manga ->
            val ch = manga.attributes.lastChapter?.takeIf { it.isNotBlank() }?.let { " (Ch.$it)" } ?: ""
            "${manga.attributes.getTitle()}$ch"
        } + if (updatedManga.size > 3) "..." else ""

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
