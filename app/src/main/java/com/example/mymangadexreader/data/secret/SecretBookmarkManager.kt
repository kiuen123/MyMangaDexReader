package com.example.mymangadexreader.data.secret

import com.example.mymangadexreader.data.normalizeNote
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SecretBookmark(
    val galleryId: Long,
    val pageIndex: Int,
    val title: String,
    val coverUrl: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Encrypted page bookmarks for Secret Mode stored inside SecretAuthManager's EncryptedSharedPreferences.
 * Never written to Room page_bookmarks or the main app backup JSON.
 */
object SecretBookmarkManager {
    private const val KEY_BOOKMARKS = "secret_bookmarks_json"

    private val gson = Gson()
    private val _bookmarksFlow = MutableStateFlow<List<SecretBookmark>>(emptyList())
    val bookmarksFlow: StateFlow<List<SecretBookmark>> = _bookmarksFlow.asStateFlow()

    fun init() {
        _bookmarksFlow.value = loadBookmarks()
    }

    private fun loadBookmarks(): List<SecretBookmark> {
        val raw = SecretAuthManager.getSharedPrefs()?.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<SecretBookmark>>() {}.type
            (gson.fromJson<List<SecretBookmark>>(raw, type) ?: emptyList())
                .sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persist(list: List<SecretBookmark>) {
        SecretAuthManager.getSharedPrefs()?.edit()?.putString(KEY_BOOKMARKS, gson.toJson(list))?.apply()
    }

    fun find(galleryId: Long, pageIndex: Int): SecretBookmark? =
        _bookmarksFlow.value.firstOrNull { it.galleryId == galleryId && it.pageIndex == pageIndex }

    fun save(bookmark: SecretBookmark) {
        val normalized = bookmark.copy(note = normalizeNote(bookmark.note))
        val next = (listOf(normalized) + _bookmarksFlow.value.filterNot {
            it.galleryId == normalized.galleryId && it.pageIndex == normalized.pageIndex
        }).sortedByDescending { it.createdAt }
        _bookmarksFlow.value = next
        persist(next)
    }

    fun delete(bookmark: SecretBookmark) {
        val next = _bookmarksFlow.value.filterNot {
            it.galleryId == bookmark.galleryId && it.pageIndex == bookmark.pageIndex
        }
        _bookmarksFlow.value = next
        persist(next)
    }

    fun clearAll() {
        _bookmarksFlow.value = emptyList()
        SecretAuthManager.getSharedPrefs()?.edit()?.remove(KEY_BOOKMARKS)?.apply()
    }

    internal fun mergeFromBackup(incoming: List<SecretBookmark>): Int {
        if (incoming.isEmpty()) return 0
        val current = _bookmarksFlow.value.toMutableList()
        val existingKeys = current.map { it.galleryId to it.pageIndex }.toMutableSet()
        var changed = 0
        for (bookmark in incoming) {
            val key = bookmark.galleryId to bookmark.pageIndex
            if (existingKeys.add(key)) {
                current.add(bookmark.copy(note = normalizeNote(bookmark.note)))
                changed++
            }
        }
        if (changed > 0) {
            val next = current.sortedByDescending { it.createdAt }
            _bookmarksFlow.value = next
            persist(next)
        }
        return changed
    }
}
