package com.example.mymangadexreader.data

import android.annotation.SuppressLint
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
import androidx.glance.appwidget.updateAll
import com.example.mymangadexreader.MainActivity
import com.example.mymangadexreader.R
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import com.example.mymangadexreader.data.worker.ChapterDownloadWorker
import com.example.mymangadexreader.widget.UpdatesWidget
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
import java.time.OffsetDateTime

private fun ChapterData.publishedAt(): Long? =
    attributes.publishAt?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

/** External chapters are read on another site: there are no pages to download. */
internal fun ChapterData.isDownloadable(): Boolean =
    attributes.pages > 0 && attributes.externalUrl.isNullOrBlank()

/** Uploads of one chapter by several groups; numbering may start again in each volume. */
private fun ChapterData.isSameChapterAs(other: ChapterData): Boolean {
    if (attributes.chapter == null || attributes.chapter != other.attributes.chapter) return false
    val volume = attributes.volume
    val otherVolume = other.attributes.volume
    return volume == null || otherVolume == null || volume == otherVolume
}

/**
 * The chapters of [feed] (one language) that came out since the last check, by ascending number and one per chapter.
 * The markers are the manga's latest chapter at that check and now, in whatever language; [lastCheckAt] stands in for
 * the previous one when it is not in the feed.
 */
internal fun findNewChapters(
    feed: List<ChapterData>,
    previousMarker: String?,
    currentMarker: String?,
    lastCheckAt: Long?
): List<ChapterData> {
    val since = feed.firstOrNull { it.id == previousMarker }?.publishedAt() ?: lastCheckAt
    val (fresh, old) = feed.partition { chapter ->
        val publishedAt = chapter.publishedAt()
        when {
            chapter.id == previousMarker -> false
            since == null || publishedAt == null -> chapter.id == currentMarker
            // The marker can follow its chapter late, but it also falls back to an old chapter when one is deleted.
            chapter.id == currentMarker -> publishedAt > since - MARKER_DELAY_MS
            else -> publishedAt > since
        }
    }
    val result = mutableListOf<ChapterData>()
    fresh.sortedWith(compareByDescending<ChapterData> { it.isDownloadable() }.thenByDescending { it.publishedAt() ?: 0L })
        .forEach { chapter ->
            if ((old + result).none { it.isSameChapterAs(chapter) }) result += chapter
        }
    return result.sortedBy { it.attributes.chapter?.toFloatOrNull() ?: -1f }
}

/** [newChapters] maps a manga to its chapters found by [findNewChapters]. */
internal fun updateSummary(updatedManga: List<MangaData>, newChapters: Map<String, List<ChapterData>>): String =
    updatedManga.take(SUMMARY_SIZE).joinToString(", ") { manga ->
        val number = newChapters[manga.id]?.lastOrNull()?.attributes?.chapter?.takeIf { it.isNotBlank() }
        manga.attributes.getTitle() + (number?.let { " (Ch.$it)" } ?: "")
    } + if (updatedManga.size > SUMMARY_SIZE) "..." else ""

private const val SUMMARY_SIZE = 3
private const val MARKER_DELAY_MS = 24 * 3_600_000L

object UpdateNotificationManager {

    private const val PREFS_NAME = "manga_update_notifications"
    private const val KEY_MARKERS = "last_seen_markers"
    private const val KEY_UNREAD_IDS = "unread_updated_ids"
    private const val KEY_HAS_BASELINE = "has_baseline"
    private const val KEY_LAST_CHECK = "last_check_at"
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
    private var lastCheckAt: Long? = null

    fun init(context: Context) {
        loadState(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        createNotificationChannel(context)
    }

    internal fun loadState(storage: SharedPreferences) {
        prefs = storage
        hasBaseline = prefs.getBoolean(KEY_HAS_BASELINE, false)
        lastCheckAt = prefs.getLong(KEY_LAST_CHECK, 0L).takeIf { it > 0L }
        loadMarkersFromPrefs()
        loadUnreadIdsFromPrefs()
    }

    /**
     * Fetching and comparing happen under one lock: an older result handled after a newer one would look like another
     * update. The returned job runs in [scope], because the chapter counts as announced from here on.
     */
    internal suspend fun fetchAndHandle(
        fetch: suspend () -> Result<List<TrackedMangaItem>>,
        notify: suspend (List<MangaData>) -> Unit,
        autoDownload: suspend (List<MangaData>) -> Unit,
        refreshWidget: suspend () -> Unit = {}
    ): Job? = checkMutex.withLock {
        val startedAt = System.currentTimeMillis()
        val result = fetch()
        if (result !is Result.Success) return@withLock null
        val newlyUpdated = processFetchedManga(result.data.map { it.manga }, startedAt)
        refreshWidget()
        if (newlyUpdated.isEmpty()) return@withLock null
        scope.launch {
            notify(newlyUpdated)
            autoDownload(newlyUpdated)
        }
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
        var previousMarkers = emptyMap<String, String>()
        var previousCheckAt: Long? = null
        val newChapters = mutableMapOf<String, List<ChapterData>>()
        suspend fun newChaptersOf(manga: MangaData): List<ChapterData> {
            newChapters[manga.id]?.let { return it }
            val feed = MangaRepository.getMangaChapters(manga.id, AppPreferences.languageCode)
            if (feed !is Result.Success) return emptyList()
            return findNewChapters(
                feed = feed.data.data,
                previousMarker = previousMarkers[manga.id],
                currentMarker = markerFor(manga),
                lastCheckAt = previousCheckAt
            ).also { newChapters[manga.id] = it }
        }
        fetchAndHandle(
            fetch = {
                previousMarkers = savedMarkers.toMap()
                previousCheckAt = lastCheckAt
                MangaRepository.getTrackedMangaUpdates().also(onLoaded)
            },
            notify = { updated ->
                if (canNotify(appContext)) {
                    // Only the manga named in the notification need their chapters now.
                    updated.take(SUMMARY_SIZE).forEach { newChaptersOf(it) }
                    showSystemNotification(appContext, updated, updateSummary(updated, newChapters))
                }
            },
            autoDownload = { updated ->
                if (AppPreferences.autoDownloadNewChapters) {
                    updated.forEach { downloadNewChapters(appContext, it, newChaptersOf(it)) }
                }
            },
            refreshWidget = { runCatching { UpdatesWidget().updateAll(appContext) } }
        )?.join()
    }

    private fun downloadNewChapters(context: Context, manga: MangaData, newChapters: List<ChapterData>) {
        DownloadManager.init(context)
        ReadingHistoryManager.init(context)
        newChapters.filter {
            it.isDownloadable() &&
                !ReadingHistoryManager.isChapterRead(it.id) &&
                !DownloadManager.isChapterDownloaded(it.id) &&
                it.id !in DownloadManager.downloadingIdsFlow.value
        }.forEach { chapter ->
            ChapterDownloadWorker.enqueue(
                context = context,
                chapterId = chapter.id,
                chapterTitle = chapter.attributes.getDisplayTitle(),
                mangaId = manga.id,
                mangaTitle = manga.attributes.getTitle(),
                dataSaver = AppPreferences.dataSaver
            )
        }
    }

    private fun processFetchedManga(mangaList: List<MangaData>, startedAt: Long): List<MangaData> {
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
        lastCheckAt = startedAt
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
            .putLong(KEY_LAST_CHECK, lastCheckAt ?: 0L)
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

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // canNotify() checks it.
    private fun showSystemNotification(context: Context, updatedManga: List<MangaData>, contentText: String) {
        if (!canNotify(context)) return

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
