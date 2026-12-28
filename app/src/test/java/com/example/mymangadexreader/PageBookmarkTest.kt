package com.example.mymangadexreader

import com.example.mymangadexreader.data.BackupManager
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.PageBookmarkManager
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.local.PageBookmarkEntity
import com.example.mymangadexreader.data.normalizeNote
import com.example.mymangadexreader.ui.screens.toHistoryEntry
import com.example.mymangadexreader.ui.viewmodel.ReaderUiState
import com.example.mymangadexreader.ui.viewmodel.bookmarkFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBookmarkTest {

    @Test
    fun `saved bookmark can be found and deleted`() {
        val bookmark = sampleBookmark(chapterId = "ch-find", pageIndex = 3, note = "cảnh đẹp")
        try {
            PageBookmarkManager.save(bookmark)
            assertEquals(bookmark, PageBookmarkManager.find("ch-find", 3))

            PageBookmarkManager.delete(bookmark)
            assertNull(PageBookmarkManager.find("ch-find", 3))
        } finally {
            PageBookmarkManager.delete(bookmark)
        }
    }

    @Test
    fun `saving the same page again replaces its note`() {
        val first = sampleBookmark(chapterId = "ch-replace", pageIndex = 5, note = "cũ", createdAt = 100L)
        val second = sampleBookmark(chapterId = "ch-replace", pageIndex = 5, note = "mới", createdAt = 200L)
        try {
            PageBookmarkManager.save(first)
            PageBookmarkManager.save(second)

            val matching = PageBookmarkManager.bookmarksFlow.value
                .filter { it.chapterId == "ch-replace" && it.pageIndex == 5 }
            assertEquals(1, matching.size)
            assertEquals("mới", matching.first().note)
            assertNotNull(PageBookmarkManager.find("ch-replace", 5))
        } finally {
            PageBookmarkManager.delete(second)
        }
    }

    @Test
    fun `note is trimmed and limited`() {
        assertEquals("abc", normalizeNote("  abc "))
        assertEquals(200, normalizeNote("a".repeat(250)).length)
        assertEquals("b".repeat(200), normalizeNote("  " + "b".repeat(250) + "  "))
    }

    @Test
    fun `setSavedPage changes only that chapter`() {
        ReadingHistoryManager.setSavedPage("c1", 7)
        assertEquals(7, ReadingHistoryManager.getSavedPage("c1"))
        assertEquals(0, ReadingHistoryManager.getSavedPage("c2-other-test"))
    }

    @Test
    fun `a backup without bookmarks still imports`() {
        val legacyJson = """
            {
              "version": 1,
              "exportedAt": 1700000000000,
              "preferences": { "readingMode": "PAGE", "languageCode": "en" },
              "historyEntries": [],
              "readChapterIds": ["ch-legacy-1"],
              "chapterPages": {"ch-legacy-1": 5}
            }
        """.trimIndent()
        val res = BackupManager.importFromJson(legacyJson)
        assertTrue(res.isSuccess)
    }

    @Test
    fun `bookmarkFor builds entity when mangaId and pageIndex are valid`() {
        val state = ReaderUiState(
            chapterId = "ch-1",
            chapterTitle = "Chương 1",
            pages = listOf("p0", "p1", "p2")
        )
        val nav = ChapterNavigationManager.Snapshot(
            mangaId = "m-1",
            mangaTitle = "One Piece"
        )

        val entity = bookmarkFor(state, nav, "https://example.com/c.jpg", pageIndex = 1, note = "  hay quá  ")
        assertNotNull(entity)
        assertEquals("ch-1", entity?.chapterId)
        assertEquals(1, entity?.pageIndex)
        assertEquals("m-1", entity?.mangaId)
        assertEquals("One Piece", entity?.mangaTitle)
        assertEquals("Chương 1", entity?.chapterTitle)
        assertEquals("https://example.com/c.jpg", entity?.coverUrl)
        assertEquals("hay quá", entity?.note)
    }

    @Test
    fun `bookmarkFor returns null when mangaId missing or pageIndex out of range`() {
        val state = ReaderUiState(
            chapterId = "ch-1",
            chapterTitle = "Chương 1",
            pages = listOf("p0", "p1")
        )
        val navNoManga = ChapterNavigationManager.Snapshot(mangaId = null, mangaTitle = "Test")
        val navWithManga = ChapterNavigationManager.Snapshot(mangaId = "m-1", mangaTitle = "Test")

        assertNull(bookmarkFor(state, navNoManga, null, pageIndex = 0, note = ""))
        assertNull(bookmarkFor(state, navWithManga, null, pageIndex = -1, note = ""))
        assertNull(bookmarkFor(state, navWithManga, null, pageIndex = 2, note = ""))
    }

    @Test
    fun `toHistoryEntry keeps manga chapter cover and pageIndex`() {
        val bookmark = sampleBookmark(chapterId = "ch-42", pageIndex = 9, note = "quan trọng")
        val entry = bookmark.toHistoryEntry()

        assertEquals("m1", entry.mangaId)
        assertEquals("Truyện mẫu", entry.mangaTitle)
        assertEquals("https://example.com/cover.jpg", entry.coverUrl)
        assertEquals("ch-42", entry.chapterId)
        assertEquals("Ch. 1", entry.chapterTitle)
        assertEquals(9, entry.currentPage)
    }

    private fun sampleBookmark(
        chapterId: String,
        pageIndex: Int,
        note: String,
        createdAt: Long = 1_000L
    ) = PageBookmarkEntity(
        chapterId = chapterId,
        pageIndex = pageIndex,
        mangaId = "m1",
        mangaTitle = "Truyện mẫu",
        chapterTitle = "Ch. 1",
        coverUrl = "https://example.com/cover.jpg",
        note = note,
        createdAt = createdAt
    )
}
