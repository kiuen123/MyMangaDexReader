package com.example.mymangadexreader

import com.example.mymangadexreader.data.secret.SecretBookmark
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretBookmarkTest {

    @Test
    fun `saved bookmark can be found and deleted`() {
        SecretBookmarkManager.clearAll()
        val bookmark = SecretBookmark(
            galleryId = 1001L,
            pageIndex = 4,
            title = "Gallery mẫu",
            coverUrl = "https://example.com/c.jpg",
            note = "đoạn hay",
            createdAt = 1_000L
        )

        SecretBookmarkManager.save(bookmark)
        assertEquals(bookmark, SecretBookmarkManager.find(1001L, 4))

        SecretBookmarkManager.delete(bookmark)
        assertNull(SecretBookmarkManager.find(1001L, 4))
    }

    @Test
    fun `saving the same page again replaces its note`() {
        SecretBookmarkManager.clearAll()
        val first = SecretBookmark(1002L, 2, "Gallery 2", "c2", note = "cũ", createdAt = 100L)
        val second = SecretBookmark(1002L, 2, "Gallery 2", "c2", note = "mới", createdAt = 200L)

        SecretBookmarkManager.save(first)
        SecretBookmarkManager.save(second)

        val all = SecretBookmarkManager.bookmarksFlow.value
        assertEquals(1, all.size)
        assertEquals("mới", all.first().note)
        assertEquals(200L, all.first().createdAt)
        SecretBookmarkManager.clearAll()
    }

    @Test
    fun `clearAll removes every bookmark`() {
        SecretBookmarkManager.clearAll()
        SecretBookmarkManager.save(SecretBookmark(1L, 0, "A", "ca", createdAt = 10L))
        SecretBookmarkManager.save(SecretBookmark(2L, 1, "B", "cb", createdAt = 20L))

        SecretBookmarkManager.clearAll()
        assertTrue(SecretBookmarkManager.bookmarksFlow.value.isEmpty())
    }

    @Test
    fun `note is trimmed and limited to 200 chars`() {
        SecretBookmarkManager.clearAll()
        val longNote = "  " + "x".repeat(250) + "  "
        SecretBookmarkManager.save(SecretBookmark(3L, 5, "C", "cc", note = longNote, createdAt = 30L))

        val saved = SecretBookmarkManager.find(3L, 5)
        assertEquals(200, saved?.note?.length)
        assertEquals("x".repeat(200), saved?.note)
        SecretBookmarkManager.clearAll()
    }
}
