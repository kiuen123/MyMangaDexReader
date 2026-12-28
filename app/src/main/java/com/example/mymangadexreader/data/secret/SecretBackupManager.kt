package com.example.mymangadexreader.data.secret

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

data class SecretBackupPayload(
    val version: Int = 1,
    val history: List<SecretHistoryEntry> = emptyList(),
    val favorites: List<SecretGallerySummary> = emptyList(),
    val statuses: List<SecretStatusEntry> = emptyList(),
    val collections: List<SecretCollection> = emptyList(),
    val artists: List<SecretFavoriteArtist> = emptyList(),
    val bookmarks: List<SecretBookmark> = emptyList()
)

object SecretBackupManager {
    private const val KEY_BACKUP_KEY = "secret_backup_key"
    private const val KEY_BACKUP_SALT = "secret_backup_salt"

    private val gson = Gson()

    val isEnabled: Boolean
        get() = loadStoredKey() != null

    fun enable(password: String): Boolean {
        if (!SecretAuthManager.isVaultPersistent) return false
        val prefs = SecretAuthManager.getSharedPrefs() ?: return false
        val derived = SecretBackupCrypto.deriveKey(password)
        val encoder = Base64.getEncoder()
        return prefs.edit()
            .putString(KEY_BACKUP_KEY, encoder.encodeToString(derived.key))
            .putString(KEY_BACKUP_SALT, encoder.encodeToString(derived.salt))
            .commit()
    }

    fun disable() {
        SecretAuthManager.getSharedPrefs()?.edit()
            ?.remove(KEY_BACKUP_KEY)
            ?.remove(KEY_BACKUP_SALT)
            ?.apply()
    }

    private fun loadStoredKey(): SecretBackupKey? {
        val prefs = SecretAuthManager.getSharedPrefs() ?: return null
        val keyStr = prefs.getString(KEY_BACKUP_KEY, null)?.takeIf { it.isNotBlank() } ?: return null
        val saltStr = prefs.getString(KEY_BACKUP_SALT, null)?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val decoder = Base64.getDecoder()
            SecretBackupKey(salt = decoder.decode(saltStr), key = decoder.decode(keyStr))
        } catch (_: Exception) {
            null
        }
    }

    internal fun exportJson(): String {
        val payload = SecretBackupPayload(
            version = 1,
            history = SecretReadingHistoryManager.entriesFlow.value,
            favorites = SecretFavoritesManager.localFavoritesFlow.value,
            statuses = SecretFavoritesManager.statusEntriesFlow.value.values.toList(),
            collections = SecretFavoritesManager.collectionsFlow.value,
            artists = SecretFavoritesManager.favoriteArtistsFlow.value,
            bookmarks = SecretBookmarkManager.bookmarksFlow.value
        )
        return gson.toJson(payload)
    }

    internal fun mergeJson(json: String): Int {
        val payload = gson.fromJson(json, SecretBackupPayload::class.java)
            ?: throw SecretBackupException("File này không phải bản sao lưu mã hóa")
        var count = 0
        count += SecretReadingHistoryManager.mergeFromBackup(payload.history)
        count += SecretFavoritesManager.mergeFromBackup(
            favorites = payload.favorites,
            statuses = payload.statuses,
            collections = payload.collections,
            artists = payload.artists
        )
        count += SecretBookmarkManager.mergeFromBackup(payload.bookmarks)
        return count
    }

    fun encryptedExport(): String? {
        val key = loadStoredKey() ?: return null
        return SecretBackupCrypto.encrypt(exportJson(), key)
    }

    suspend fun restore(context: Context, uri: Uri, password: String): Result<Int> =
        withContext(Dispatchers.IO) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: return@withContext Result.failure(IllegalStateException("Không thể đọc tệp"))
                val plain = SecretBackupCrypto.decrypt(raw, password)
                Result.success(mergeJson(plain))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
