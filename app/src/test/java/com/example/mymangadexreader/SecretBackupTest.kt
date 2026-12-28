package com.example.mymangadexreader

import com.example.mymangadexreader.data.secret.SecretBackupCrypto
import com.example.mymangadexreader.data.secret.SecretBackupException
import com.example.mymangadexreader.data.secret.SecretBackupManager
import com.example.mymangadexreader.data.secret.SecretBookmark
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.data.secret.SecretFavoriteArtist
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretGallerySummary
import com.example.mymangadexreader.data.secret.SecretHistoryEntry
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretReadingStatus
import com.example.mymangadexreader.data.secret.SecretStatusEntry
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Base64

class SecretBackupTest {

    @Test
    fun `encrypt and decrypt round trips Vietnamese text`() {
        val plain = """{"title":"Truyện bí mật tiếng Việt — dấu trang đặc biệt 123"}"""
        val key = SecretBackupCrypto.deriveKey("mat-khau-manh-123")

        val encrypted = SecretBackupCrypto.encrypt(plain, key)
        val decrypted = SecretBackupCrypto.decrypt(encrypted, "mat-khau-manh-123")

        assertEquals(plain, decrypted)
        assertFalse(encrypted.contains("Truyện bí mật"))
        assertFalse(encrypted.contains("dấu trang"))
    }

    @Test
    fun `encrypting the same text twice uses a fresh iv and ciphertext`() {
        val plain = """{"hello":"secret world"}"""
        val key = SecretBackupCrypto.deriveKey("same-password")

        val first = JsonParser.parseString(SecretBackupCrypto.encrypt(plain, key)).asJsonObject
        val second = JsonParser.parseString(SecretBackupCrypto.encrypt(plain, key)).asJsonObject

        assertNotEquals(first.get("iv").asString, second.get("iv").asString)
        assertNotEquals(first.get("data").asString, second.get("data").asString)
    }

    @Test
    fun `wrong password throws SecretBackupException`() {
        val key = SecretBackupCrypto.deriveKey("correct-password")
        val encrypted = SecretBackupCrypto.encrypt("nội dung riêng tư", key)

        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt(encrypted, "wrong-password")
        }
    }

    @Test
    fun `flipping one byte of ciphertext throws SecretBackupException`() {
        val key = SecretBackupCrypto.deriveKey("correct-password")
        val json = JsonParser.parseString(SecretBackupCrypto.encrypt("nội dung riêng tư", key)).asJsonObject
        val dataBytes = Base64.getDecoder().decode(json.get("data").asString)
        dataBytes[0] = (dataBytes[0].toInt() xor 0x01).toByte()
        json.addProperty("data", Base64.getEncoder().encodeToString(dataBytes))

        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt(json.toString(), "correct-password")
        }
    }

    @Test
    fun `plain json and unsupported version throw SecretBackupException`() {
        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt("""{"version":2,"historyEntries":[]}""", "any-password")
        }

        val key = SecretBackupCrypto.deriveKey("correct-password")
        val json = JsonParser.parseString(SecretBackupCrypto.encrypt("secret", key)).asJsonObject
        json.addProperty("v", 2)
        assertThrows(SecretBackupException::class.java) {
            SecretBackupCrypto.decrypt(json.toString(), "correct-password")
        }
    }

    @Test
    fun `export and merge into empty store restores all secret data`() {
        clearSecretManagers()
        val item1 = SecretGallerySummary(101L, "Fav 1", "c1", numPages = 20)
        val item2 = SecretGallerySummary(102L, "Status 1", "c2", numPages = 30)
        val history = SecretHistoryEntry(103L, "Hist 1", "c3", numPages = 15, currentPage = 4, lastReadAt = 500L)
        val status = SecretStatusEntry(item2, SecretReadingStatus.READING, updatedAt = 600L)
        val col = SecretCollection(id = "col-1", name = "Bộ 1", items = listOf(item1), updatedAt = 700L)
        val artist = SecretFavoriteArtist(tagId = 9L, name = "Artist A", addedAt = 800L)
        val bookmark = SecretBookmark(103L, 2, "Hist 1", "c3", note = "đoạn hay", createdAt = 900L)

        SecretReadingHistoryManager.mergeFromBackup(listOf(history))
        SecretFavoritesManager.mergeFromBackup(
            favorites = listOf(item1),
            statuses = listOf(status),
            collections = listOf(col),
            artists = listOf(artist)
        )
        SecretBookmarkManager.mergeFromBackup(listOf(bookmark))

        val exported = SecretBackupManager.exportJson()
        clearSecretManagers()

        val mergedCount = SecretBackupManager.mergeJson(exported)
        assertEquals(6, mergedCount)
        assertEquals(listOf(history), SecretReadingHistoryManager.entriesFlow.value)
        assertEquals(listOf(item1), SecretFavoritesManager.localFavoritesFlow.value)
        assertEquals(status, SecretFavoritesManager.statusEntriesFlow.value[102L])
        assertEquals(listOf(col), SecretFavoritesManager.collectionsFlow.value)
        assertEquals(listOf(artist), SecretFavoritesManager.favoriteArtistsFlow.value)
        assertEquals(listOf(bookmark), SecretBookmarkManager.bookmarksFlow.value)
        clearSecretManagers()
    }

    @Test
    fun `merge keeps newer local history status and collection entries`() {
        clearSecretManagers()
        val newerHistory = SecretHistoryEntry(201L, "Mới", "c1", 20, currentPage = 10, lastReadAt = 2_000L)
        val olderHistory = SecretHistoryEntry(201L, "Cũ", "c1", 20, currentPage = 1, lastReadAt = 1_000L)

        val item = SecretGallerySummary(202L, "Status", "c2", 10)
        val newerStatus = SecretStatusEntry(item, SecretReadingStatus.COMPLETED, updatedAt = 2_000L)
        val olderStatus = SecretStatusEntry(item, SecretReadingStatus.READING, updatedAt = 1_000L)

        val newerCol = SecretCollection(id = "c-same", name = "Tên mới", updatedAt = 2_000L)
        val olderCol = SecretCollection(id = "c-same", name = "Tên cũ", updatedAt = 1_000L)

        SecretReadingHistoryManager.mergeFromBackup(listOf(olderHistory))
        SecretFavoritesManager.mergeFromBackup(emptyList(), listOf(olderStatus), listOf(olderCol), emptyList())
        val olderJson = SecretBackupManager.exportJson()

        clearSecretManagers()
        SecretReadingHistoryManager.mergeFromBackup(listOf(newerHistory))
        SecretFavoritesManager.mergeFromBackup(emptyList(), listOf(newerStatus), listOf(newerCol), emptyList())

        val changed = SecretBackupManager.mergeJson(olderJson)
        assertEquals(0, changed)
        assertEquals("Mới", SecretReadingHistoryManager.entriesFlow.value.first().title)
        assertEquals(SecretReadingStatus.COMPLETED, SecretFavoritesManager.statusEntriesFlow.value[202L]?.status)
        assertEquals("Tên mới", SecretFavoritesManager.collectionsFlow.value.first().name)
        clearSecretManagers()
    }

    @Test
    fun `exported json excludes tokens password hashes and cloudflare cookies`() {
        clearSecretManagers()
        val json = SecretBackupManager.exportJson()
        assertFalse(json.contains("token"))
        assertFalse(json.contains("pwd_"))
        assertFalse(json.contains("cf_clearance"))
        assertFalse(json.contains("secret_backup_key"))
        assertFalse(json.contains("secret_backup_salt"))
    }

    @Test
    fun `failed decrypt leaves existing data untouched`() {
        clearSecretManagers()
        val existing = SecretBookmark(99L, 1, "Giữ nguyên", "c", note = "của tôi", createdAt = 100L)
        SecretBookmarkManager.save(existing)

        val key = SecretBackupCrypto.deriveKey("right-pass")
        val encrypted = SecretBackupCrypto.encrypt(SecretBackupManager.exportJson(), key)

        assertThrows(SecretBackupException::class.java) {
            val plain = SecretBackupCrypto.decrypt(encrypted, "wrong-pass")
            SecretBackupManager.mergeJson(plain)
        }
        assertEquals(listOf(existing), SecretBookmarkManager.bookmarksFlow.value)
        clearSecretManagers()
    }

    private fun clearSecretManagers() {
        SecretReadingHistoryManager.clearAll()
        SecretFavoritesManager.clearAll()
        SecretBookmarkManager.clearAll()
    }
}
