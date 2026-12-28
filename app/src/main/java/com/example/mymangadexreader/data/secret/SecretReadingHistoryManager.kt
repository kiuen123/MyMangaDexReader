package com.example.mymangadexreader.data.secret

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SecretHistoryEntry(
    val galleryId: Long,
    val title: String,
    val coverUrl: String,
    val numPages: Int,
    val currentPage: Int,
    val lastReadAt: Long = System.currentTimeMillis()
)

/**
 * Encrypted reading history for Secret Mode stored inside SecretAuthManager's EncryptedSharedPreferences.
 * Completely isolated from Room reading_history, stats, widgets, and JSON backup.
 */
object SecretReadingHistoryManager {
    private const val KEY_ENTRIES = "secret_history_entries_json"
    private const val MAX_ENTRIES = 200

    private val gson = Gson()
    private val _entriesFlow = MutableStateFlow<List<SecretHistoryEntry>>(emptyList())
    val entriesFlow: StateFlow<List<SecretHistoryEntry>> = _entriesFlow.asStateFlow()

    fun init() {
        _entriesFlow.value = loadEntries()
    }

    private fun loadEntries(): List<SecretHistoryEntry> {
        val raw = SecretAuthManager.getSharedPrefs()?.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<SecretHistoryEntry>>() {}.type
            gson.fromJson<List<SecretHistoryEntry>>(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persist(list: List<SecretHistoryEntry>) {
        SecretAuthManager.getSharedPrefs()?.edit()?.putString(KEY_ENTRIES, gson.toJson(list))?.apply()
    }

    fun updateProgress(
        galleryId: Long,
        title: String,
        coverUrl: String,
        currentPage: Int,
        numPages: Int
    ) {
        val entry = SecretHistoryEntry(
            galleryId = galleryId,
            title = title,
            coverUrl = coverUrl,
            numPages = numPages,
            currentPage = currentPage,
            lastReadAt = System.currentTimeMillis()
        )
        val next = (listOf(entry) + _entriesFlow.value.filterNot { it.galleryId == galleryId })
            .take(MAX_ENTRIES)
        _entriesFlow.value = next
        persist(next)
    }

    fun getSavedPage(galleryId: Long): Int =
        _entriesFlow.value.firstOrNull { it.galleryId == galleryId }?.currentPage ?: 0

    fun removeEntry(galleryId: Long) {
        val next = _entriesFlow.value.filterNot { it.galleryId == galleryId }
        _entriesFlow.value = next
        persist(next)
    }

    fun clearAll() {
        _entriesFlow.value = emptyList()
        SecretAuthManager.getSharedPrefs()?.edit()?.remove(KEY_ENTRIES)?.apply()
    }

    internal fun mergeFromBackup(incoming: List<SecretHistoryEntry>): Int {
        if (incoming.isEmpty()) return 0
        val byId = _entriesFlow.value.associateBy { it.galleryId }.toMutableMap()
        var changed = 0
        for (entry in incoming) {
            val existing = byId[entry.galleryId]
            if (existing == null || entry.lastReadAt > existing.lastReadAt) {
                byId[entry.galleryId] = entry
                changed++
            }
        }
        if (changed > 0) {
            val next = byId.values.sortedByDescending { it.lastReadAt }.take(MAX_ENTRIES)
            _entriesFlow.value = next
            persist(next)
        }
        return changed
    }
}
