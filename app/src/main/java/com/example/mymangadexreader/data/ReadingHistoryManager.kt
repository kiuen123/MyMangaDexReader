package com.example.mymangadexreader.data

import android.content.Context
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.ChapterPageProgressEntity
import com.example.mymangadexreader.data.local.ReadChapterEntity
import com.example.mymangadexreader.data.local.ReadingHistoryEntity
import com.example.mymangadexreader.widget.refreshContinueReadingWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap

internal const val WIDGET_REFRESH_MILLIS = 3_000L

/** Emits at most once per [periodMillis]; values in between are skipped, but the last one always arrives. */
internal fun <T> Flow<T>.throttleLatest(periodMillis: Long): Flow<T> = conflate().transform {
    emit(it)
    delay(periodMillis)
}

object ReadingHistoryManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Progress of an entry must not reach the database before the entry itself. */
    private val historyWrites = OrderedWrites(scope)
    private var db: AppDatabase? = null

    private val _entries = MutableStateFlow<List<ReadingHistoryEntry>>(emptyList())
    val entriesFlow: StateFlow<List<ReadingHistoryEntry>> = _entries.asStateFlow()

    /** The most recently read manga, as shown by the "Tiếp tục đọc" widget. */
    val latestEntryFlow: Flow<ReadingHistoryEntry?> =
        _entries.map { list -> list.maxByOrNull { it.lastReadAt } }.distinctUntilChanged()

    /** Set of chapter IDs that the user has opened/started reading */
    private val _readChapterIds = MutableStateFlow<Set<String>>(emptySet())
    val readChapterIdsFlow: StateFlow<Set<String>> = _readChapterIds.asStateFlow()

    private val chapterPages = ConcurrentHashMap<String, Int>()

    fun init(context: Context) {
        if (db != null) return
        val database = AppDatabase.getInstance(context)
        db = database

        // Initial synchronous load for instant availability on first frame
        runBlocking(Dispatchers.IO) {
            _entries.value = database.readingHistoryDao().getAll().map { it.toModel() }
            _readChapterIds.value = database.readChapterDao().getAllIds().toSet()
            database.chapterPageProgressDao().getAll().forEach {
                chapterPages[it.chapterId] = it.currentPage
            }
        }

        // Observe Room updates reactively
        database.readingHistoryDao().observeAll()
            .onEach { list -> _entries.value = list.map { it.toModel() } }
            .launchIn(scope)

        database.readChapterDao().observeAllIds()
            .onEach { ids -> _readChapterIds.value = ids.toSet() }
            .launchIn(scope)

        val appContext = context.applicationContext
        latestEntryFlow.drop(1)
            .throttleLatest(WIDGET_REFRESH_MILLIS)
            .onEach { runCatching { refreshContinueReadingWidget(appContext) } }
            .launchIn(scope)
    }

    fun getSavedPage(chapterId: String): Int {
        return chapterPages[chapterId]
            ?: _entries.value.firstOrNull { it.chapterId == chapterId }?.currentPage
            ?: 0
    }

    /** Chỉ đổi trang đã lưu trong bộ nhớ để lần mở tiếp theo nhảy đúng tới trang cần xem. */
    fun setSavedPage(chapterId: String, page: Int) {
        chapterPages[chapterId] = page.coerceAtLeast(0)
    }

    fun isChapterRead(chapterId: String): Boolean = chapterId in _readChapterIds.value

    fun markChapterAsRead(chapterId: String, mangaId: String? = null) {
        val current = _readChapterIds.value.toMutableSet()
        if (current.add(chapterId)) {
            _readChapterIds.value = current
        }
        db?.let { database ->
            scope.launch {
                database.readChapterDao().insert(ReadChapterEntity(chapterId = chapterId, mangaId = mangaId))
            }
        }
    }

    fun markChaptersReadBatch(chapterIds: List<String>, mangaId: String? = null) {
        if (chapterIds.isEmpty()) return
        _readChapterIds.value = _readChapterIds.value + chapterIds
        db?.let { database ->
            scope.launch {
                database.readChapterDao().insertAll(
                    chapterIds.map { ReadChapterEntity(chapterId = it, mangaId = mangaId) }
                )
            }
        }
    }

    fun markChaptersUnreadBatch(chapterIds: List<String>) {
        if (chapterIds.isEmpty()) return
        _readChapterIds.value = _readChapterIds.value - chapterIds.toSet()
        db?.let { database ->
            scope.launch {
                database.readChapterDao().deleteByIds(chapterIds)
            }
        }
    }

    fun getReadChapterIdsForManga(mangaChapterIds: List<String>): Set<String> =
        _readChapterIds.value.intersect(mangaChapterIds.toSet())

    /** Lưu entry mới (cập nhật theo mangaId, không giới hạn số lượng) */
    fun saveEntry(entry: ReadingHistoryEntry) {
        markChapterAsRead(entry.chapterId, entry.mangaId)
        val current = _entries.value.toMutableList()
        current.removeAll { it.mangaId == entry.mangaId }
        current.add(0, entry)
        _entries.value = current

        db?.let { database ->
            historyWrites.submit {
                database.readingHistoryDao().upsert(ReadingHistoryEntity.fromModel(entry))
            }
        }
    }

    /** Trình đọc tự chuyển chương: mục lịch sử của truyện (nếu có) đi theo để "Tiếp tục đọc" mở đúng chương. */
    fun moveToChapter(mangaId: String, chapterId: String, chapterTitle: String) {
        val entry = _entries.value.firstOrNull { it.mangaId == mangaId } ?: return
        if (entry.chapterId == chapterId) return
        saveEntry(
            entry.copy(
                chapterId = chapterId,
                chapterTitle = chapterTitle,
                currentPage = getSavedPage(chapterId),
                totalPages = 0,
                lastReadAt = System.currentTimeMillis()
            )
        )
    }

    /** Cập nhật tiến trình đọc */
    fun updateProgress(chapterId: String, currentPage: Int, totalPages: Int) {
        markChapterAsRead(chapterId)
        chapterPages[chapterId] = currentPage
        val now = System.currentTimeMillis()
        val current = _entries.value.toMutableList()
        val idx = current.indexOfFirst { it.chapterId == chapterId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(
                currentPage = currentPage,
                totalPages = totalPages,
                lastReadAt = now
            )
            _entries.value = current
        }
        db?.let { database ->
            historyWrites.submit {
                database.chapterPageProgressDao().upsert(
                    ChapterPageProgressEntity(chapterId = chapterId, currentPage = currentPage, updatedAt = now)
                )
                database.readingHistoryDao().updateProgressByChapterId(
                    chapterId = chapterId,
                    currentPage = currentPage,
                    totalPages = totalPages,
                    lastReadAt = now
                )
            }
        }
    }

    fun deleteEntry(mangaId: String) {
        _entries.value = _entries.value.filterNot { it.mangaId == mangaId }
        db?.let { database ->
            historyWrites.submit { database.readingHistoryDao().deleteByMangaId(mangaId) }
        }
    }

    fun getChapterPagesSnapshot(): Map<String, Int> = chapterPages.toMap()

    fun restoreFromBackup(
        entries: List<ReadingHistoryEntry>,
        readChapterIds: Set<String>,
        restoredChapterPages: Map<String, Int>
    ) {
        val mergedEntries = (_entries.value + entries)
            .sortedByDescending { it.lastReadAt }
            .distinctBy { it.mangaId }
        _entries.value = mergedEntries

        val mergedRead = _readChapterIds.value + readChapterIds
        _readChapterIds.value = mergedRead

        restoredChapterPages.forEach { (k, v) ->
            chapterPages.putIfAbsent(k, v)
        }

        db?.let { database ->
            scope.launch {
                database.readingHistoryDao().upsertAll(mergedEntries.map { ReadingHistoryEntity.fromModel(it) })
                database.readChapterDao().insertAll(mergedRead.map { ReadChapterEntity(chapterId = it) })
                database.chapterPageProgressDao().upsertAll(
                    chapterPages.map { (id, page) -> ChapterPageProgressEntity(chapterId = id, currentPage = page) }
                )
            }
        }
    }
}
