package com.example.mymangadexreader.data.secret

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class SecretReadingStatus(val display: String, val emoji: String) {
    READING("Đang đọc", "📖"),
    PLAN_TO_READ("Để dành", "📌"),
    COMPLETED("Hoàn thành", "✅")
}

data class SecretGallerySummary(
    val id: Long,
    val title: String,
    val coverUrl: String,
    val numPages: Int = 0,
    val numFavorites: Int = 0,
    val language: String? = null
)

data class SecretStatusEntry(
    val item: SecretGallerySummary,
    val status: SecretReadingStatus,
    val updatedAt: Long = System.currentTimeMillis()
)

data class SecretCollection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val items: List<SecretGallerySummary> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class SecretFavoriteArtist(
    val tagId: Long = 0L,
    val name: String,
    val addedAt: Long = System.currentTimeMillis()
)

/**
 * Encrypted local favorites, reading statuses, favorite artists, and custom collections for Secret Mode.
 * Completely isolated from MangaDex Room DB and JSON backup.
 */
object SecretFavoritesManager {
    private const val KEY_LOCAL_FAVORITES = "secret_local_favorites_json"
    private const val KEY_STATUS_ENTRIES = "secret_status_entries_json"
    private const val KEY_COLLECTIONS = "secret_collections_json"
    private const val KEY_FAVORITE_ARTISTS = "secret_favorite_artists_json"

    private val gson = Gson()

    private val _localFavoritesFlow = MutableStateFlow<List<SecretGallerySummary>>(emptyList())
    val localFavoritesFlow: StateFlow<List<SecretGallerySummary>> = _localFavoritesFlow.asStateFlow()

    private val _statusEntriesFlow = MutableStateFlow<Map<Long, SecretStatusEntry>>(emptyMap())
    val statusEntriesFlow: StateFlow<Map<Long, SecretStatusEntry>> = _statusEntriesFlow.asStateFlow()

    private val _collectionsFlow = MutableStateFlow<List<SecretCollection>>(emptyList())
    val collectionsFlow: StateFlow<List<SecretCollection>> = _collectionsFlow.asStateFlow()

    private val _favoriteArtistsFlow = MutableStateFlow<List<SecretFavoriteArtist>>(emptyList())
    val favoriteArtistsFlow: StateFlow<List<SecretFavoriteArtist>> = _favoriteArtistsFlow.asStateFlow()

    fun init() {
        _localFavoritesFlow.value = loadList(KEY_LOCAL_FAVORITES)
        _statusEntriesFlow.value = loadList<SecretStatusEntry>(KEY_STATUS_ENTRIES)
            .associateBy { it.item.id }
        _collectionsFlow.value = loadList(KEY_COLLECTIONS)
        _favoriteArtistsFlow.value = loadList(KEY_FAVORITE_ARTISTS)
    }

    private inline fun <reified T> loadList(key: String): List<T> {
        val raw = SecretAuthManager.getSharedPrefs()?.getString(key, null) ?: return emptyList()
        return try {
            val type = TypeToken.getParameterized(List::class.java, T::class.java).type
            gson.fromJson<List<T>>(raw, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveJson(key: String, value: Any) {
        SecretAuthManager.getSharedPrefs()?.edit()?.putString(key, gson.toJson(value))?.apply()
    }

    fun isLocalFavorite(galleryId: Long): Boolean =
        _localFavoritesFlow.value.any { it.id == galleryId }

    fun setLocalFavorite(item: SecretGallerySummary, favorite: Boolean) {
        val next = if (favorite) {
            listOf(item) + _localFavoritesFlow.value.filterNot { it.id == item.id }
        } else {
            _localFavoritesFlow.value.filterNot { it.id == item.id }
        }
        _localFavoritesFlow.value = next
        saveJson(KEY_LOCAL_FAVORITES, next)
    }

    fun toggleLocalFavorite(item: SecretGallerySummary): Boolean {
        val target = !isLocalFavorite(item.id)
        setLocalFavorite(item, target)
        return target
    }

    fun getStatus(galleryId: Long): SecretReadingStatus? =
        _statusEntriesFlow.value[galleryId]?.status

    fun setStatus(item: SecretGallerySummary, status: SecretReadingStatus?) {
        val mutable = _statusEntriesFlow.value.toMutableMap()
        if (status == null) {
            mutable.remove(item.id)
        } else {
            mutable[item.id] = SecretStatusEntry(item = item, status = status)
        }
        _statusEntriesFlow.value = mutable
        saveJson(KEY_STATUS_ENTRIES, mutable.values.toList())
    }

    fun createCollection(name: String, description: String = ""): SecretCollection {
        val cleanName = name.trim().ifBlank { "Bộ sưu tập mới" }
        val col = SecretCollection(name = cleanName, description = description.trim())
        val next = listOf(col) + _collectionsFlow.value
        _collectionsFlow.value = next
        saveJson(KEY_COLLECTIONS, next)
        return col
    }

    fun updateCollection(collectionId: String, name: String, description: String = "") {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val next = _collectionsFlow.value.map { col ->
            if (col.id == collectionId) {
                col.copy(name = cleanName, description = description.trim(), updatedAt = System.currentTimeMillis())
            } else col
        }
        _collectionsFlow.value = next
        saveJson(KEY_COLLECTIONS, next)
    }

    fun deleteCollection(collectionId: String) {
        val next = _collectionsFlow.value.filterNot { it.id == collectionId }
        _collectionsFlow.value = next
        saveJson(KEY_COLLECTIONS, next)
    }

    fun toggleGalleryInCollection(collectionId: String, item: SecretGallerySummary): Boolean {
        var added = false
        val next = _collectionsFlow.value.map { col ->
            if (col.id == collectionId) {
                val exists = col.items.any { it.id == item.id }
                val updatedItems = if (exists) {
                    added = false
                    col.items.filterNot { it.id == item.id }
                } else {
                    added = true
                    listOf(item) + col.items
                }
                col.copy(items = updatedItems, updatedAt = System.currentTimeMillis())
            } else col
        }
        _collectionsFlow.value = next
        saveJson(KEY_COLLECTIONS, next)
        return added
    }

    fun isFavoriteArtist(name: String, tagId: Long = 0L): Boolean {
        val clean = name.trim()
        return _favoriteArtistsFlow.value.any {
            (tagId > 0L && it.tagId == tagId) || it.name.equals(clean, ignoreCase = true)
        }
    }

    fun toggleFavoriteArtist(tagId: Long, name: String): Boolean {
        val clean = name.trim()
        if (clean.isBlank()) return false
        val exists = isFavoriteArtist(clean, tagId)
        val next = if (exists) {
            _favoriteArtistsFlow.value.filterNot {
                (tagId > 0L && it.tagId == tagId) || it.name.equals(clean, ignoreCase = true)
            }
        } else {
            listOf(SecretFavoriteArtist(tagId = tagId, name = clean)) +
                _favoriteArtistsFlow.value.filterNot { it.name.equals(clean, ignoreCase = true) }
        }
        _favoriteArtistsFlow.value = next
        saveJson(KEY_FAVORITE_ARTISTS, next)
        return !exists
    }

    fun removeFavoriteArtist(name: String) {
        val next = _favoriteArtistsFlow.value.filterNot { it.name.equals(name.trim(), ignoreCase = true) }
        _favoriteArtistsFlow.value = next
        saveJson(KEY_FAVORITE_ARTISTS, next)
    }

    fun clearAll() {
        _localFavoritesFlow.value = emptyList()
        _statusEntriesFlow.value = emptyMap()
        _collectionsFlow.value = emptyList()
        _favoriteArtistsFlow.value = emptyList()
        SecretAuthManager.getSharedPrefs()?.edit()
            ?.remove(KEY_LOCAL_FAVORITES)
            ?.remove(KEY_STATUS_ENTRIES)
            ?.remove(KEY_COLLECTIONS)
            ?.remove(KEY_FAVORITE_ARTISTS)
            ?.apply()
    }

    internal fun mergeFromBackup(
        favorites: List<SecretGallerySummary>,
        statuses: List<SecretStatusEntry>,
        collections: List<SecretCollection>,
        artists: List<SecretFavoriteArtist>
    ): Int {
        var changed = 0

        val favById = _localFavoritesFlow.value.associateBy { it.id }.toMutableMap()
        val addedFavorites = mutableListOf<SecretGallerySummary>()
        for (item in favorites) {
            if (!favById.containsKey(item.id)) {
                favById[item.id] = item
                addedFavorites.add(item)
                changed++
            }
        }
        if (addedFavorites.isNotEmpty()) {
            val nextFavs = _localFavoritesFlow.value + addedFavorites
            _localFavoritesFlow.value = nextFavs
            saveJson(KEY_LOCAL_FAVORITES, nextFavs)
        }

        val statusMap = _statusEntriesFlow.value.toMutableMap()
        var statusChanged = false
        for (entry in statuses) {
            val existing = statusMap[entry.item.id]
            if (existing == null || entry.updatedAt > existing.updatedAt) {
                statusMap[entry.item.id] = entry
                statusChanged = true
                changed++
            }
        }
        if (statusChanged) {
            _statusEntriesFlow.value = statusMap
            saveJson(KEY_STATUS_ENTRIES, statusMap.values.toList())
        }

        val colMap = _collectionsFlow.value.associateBy { it.id }.toMutableMap()
        val colOrder = _collectionsFlow.value.map { it.id }.toMutableList()
        var colChanged = false
        for (col in collections) {
            val existing = colMap[col.id]
            if (existing == null) {
                colMap[col.id] = col
                colOrder.add(col.id)
                colChanged = true
                changed++
            } else if (col.updatedAt > existing.updatedAt) {
                colMap[col.id] = col
                colChanged = true
                changed++
            }
        }
        if (colChanged) {
            val nextCols = colOrder.mapNotNull { colMap[it] }
            _collectionsFlow.value = nextCols
            saveJson(KEY_COLLECTIONS, nextCols)
        }

        val currentArtists = _favoriteArtistsFlow.value.toMutableList()
        var artistChanged = false
        for (artist in artists) {
            val clean = artist.name.trim()
            if (clean.isBlank()) continue
            val exists = currentArtists.any {
                (artist.tagId > 0L && it.tagId == artist.tagId) || it.name.equals(clean, ignoreCase = true)
            }
            if (!exists) {
                currentArtists.add(artist.copy(name = clean))
                artistChanged = true
                changed++
            }
        }
        if (artistChanged) {
            _favoriteArtistsFlow.value = currentArtists
            saveJson(KEY_FAVORITE_ARTISTS, currentArtists)
        }

        return changed
    }
}
