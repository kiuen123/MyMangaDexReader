package com.example.mymangadexreader.data

import android.content.Context
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.PageBookmarkEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

private const val MAX_BOOKMARK_NOTE_LENGTH = 200

internal fun normalizeNote(note: String): String = note.trim().take(MAX_BOOKMARK_NOTE_LENGTH)

object PageBookmarkManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bookmarkWrites = OrderedWrites(scope)
    private var db: AppDatabase? = null

    private val _bookmarks = MutableStateFlow<List<PageBookmarkEntity>>(emptyList())
    val bookmarksFlow: StateFlow<List<PageBookmarkEntity>> = _bookmarks.asStateFlow()

    fun init(context: Context) {
        if (db != null) return
        val database = AppDatabase.getInstance(context)
        db = database

        database.pageBookmarkDao().observeAll()
            .onEach { list -> _bookmarks.value = list }
            .launchIn(scope)
    }

    fun find(chapterId: String, pageIndex: Int): PageBookmarkEntity? =
        _bookmarks.value.firstOrNull { it.chapterId == chapterId && it.pageIndex == pageIndex }

    fun save(bookmark: PageBookmarkEntity) {
        val normalized = bookmark.copy(note = normalizeNote(bookmark.note))
        _bookmarks.update { current ->
            (listOf(normalized) + current.filterNot {
                it.chapterId == normalized.chapterId && it.pageIndex == normalized.pageIndex
            }).sortedByDescending { it.createdAt }
        }
        db?.let { database ->
            bookmarkWrites.submit {
                database.pageBookmarkDao().upsert(normalized)
            }
        }
    }

    fun delete(bookmark: PageBookmarkEntity) {
        _bookmarks.update { current ->
            current.filterNot { it.chapterId == bookmark.chapterId && it.pageIndex == bookmark.pageIndex }
        }
        db?.let { database ->
            bookmarkWrites.submit {
                database.pageBookmarkDao().delete(bookmark.chapterId, bookmark.pageIndex)
            }
        }
    }
}
