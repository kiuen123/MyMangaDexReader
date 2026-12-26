package com.example.mymangadexreader

import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.ChapterNavigationManager.ChapterInfo
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.repository.withinContentFilter
import com.example.mymangadexreader.ui.reader.PageSync
import com.example.mymangadexreader.ui.reader.ReaderWindowOwners
import com.example.mymangadexreader.ui.reader.ReaderWindowSettings
import com.example.mymangadexreader.ui.viewmodel.pageUrlsExpired
import com.example.mymangadexreader.ui.viewmodel.secret.SecretReaderUiState
import com.example.mymangadexreader.ui.viewmodel.secret.alreadyShows
import com.google.gson.Gson
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderRegressionTest {

    @After
    fun tearDown() = ChapterNavigationManager.setChapterList(emptyList(), "", mangaId = null, mangaTitle = "")

    private val twoGroups = listOf(
        ChapterInfo("47", "Ch.47", "47", listOf("A")),
        ChapterInfo("48-a", "Ch.48", "48", listOf("A")),
        ChapterInfo("48-b", "Ch.48", "48", listOf("B")),
        ChapterInfo("49-a", "Ch.49", "49", listOf("A")),
        ChapterInfo("49-b", "Ch.49", "49", listOf("B"))
    )

    private fun open(id: String, list: List<ChapterInfo> = twoGroups) =
        ChapterNavigationManager.setChapterList(list, id, mangaId = "M")

    @Test
    fun nextChapter_skipsTheSameChapterOfAnotherGroup() {
        open("48-a")
        assertEquals("49-a", ChapterNavigationManager.nextChapter?.id)
        assertEquals("47", ChapterNavigationManager.prevChapter?.id)
    }

    @Test
    fun nextChapter_staysWithTheGroupBeingRead() {
        open("48-b")
        assertEquals("49-b", ChapterNavigationManager.nextChapter?.id)
        open("49-b")
        assertEquals("48-b", ChapterNavigationManager.prevChapter?.id)
        assertNull(ChapterNavigationManager.nextChapter)
    }

    @Test
    fun nextChapter_withoutNumbers_isTheNextInTheList() {
        val unnumbered = listOf(ChapterInfo("x", "Oneshot"), ChapterInfo("y", "Extra"))
        open("x", unnumbered)
        assertEquals("y", ChapterNavigationManager.nextChapter?.id)
    }

    @Test
    fun pageSync_doesNotSendAJumpBackToThePage() {
        val sync = PageSync()
        sync.onScrolledByReader()
        assertEquals(5, sync.pageToReport(5))
        assertTrue("a page the viewport reported must not scroll it", sync.cameFromViewport(5))

        sync.onJump()
        assertNull("a slider jump must not be reported back", sync.pageToReport(17))
        assertFalse("the slider can return to an earlier page", sync.cameFromViewport(5))

        sync.onScrolledByReader()
        assertEquals(18, sync.pageToReport(18))
    }

    @Test
    fun readerWindow_keepsSettingsOfTheNextChapterAndResetsOnExit() {
        val owners = ReaderWindowOwners()
        val dimmed = ReaderWindowSettings(brightness = 0.2f, keepScreenOn = true)
        owners.update("chapter 1", dimmed)
        owners.update("chapter 2", dimmed)
        owners.remove("chapter 1")
        assertEquals(dimmed, owners.effective)
        owners.remove("chapter 2")
        assertEquals(ReaderWindowSettings(-1f, false), owners.effective)
    }

    @Test
    fun secretReader_rotationKeepsTheCurrentPage() {
        val reading = SecretReaderUiState(galleryId = 7L, pages = listOf("a", "b"), currentPage = 1)
        assertTrue(reading.alreadyShows(7L))
        assertFalse(reading.alreadyShows(8L))
        assertFalse("a failed load can be retried", SecretReaderUiState(galleryId = 7L, error = "x").alreadyShows(7L))
    }

    @Test
    fun pageUrls_expireAfterFifteenMinutes() {
        assertFalse(pageUrlsExpired(loadedAtMs = 0L, nowMs = 14 * 60_000L))
        assertTrue(pageUrlsExpired(loadedAtMs = 0L, nowMs = 15 * 60_000L))
    }

    @Test
    fun relatedManga_respectTheContentFilter() {
        val manga = Gson().fromJson(
            """[{"id":"a","attributes":{"contentRating":"safe"}},{"id":"b","attributes":{"contentRating":"pornographic"}}]""",
            Array<MangaData>::class.java
        ).toList()
        assertEquals(listOf("a"), manga.withinContentFilter(setOf("safe", "suggestive")).map { it.id })
    }

    @Test
    fun widgetLaunch_opensItsChapter_andOtherLaunchesDoNot() {
        val extras = mapOf("open_chapter_id" to "c1", "open_chapter_title" to "Ch.1", "open_manga_id" to "m1")
        val entry = chapterToOpen(extras::get)
        assertEquals("c1", entry?.chapterId)
        assertEquals("m1", entry?.mangaId)
        assertEquals("Ch.1", entry?.chapterTitle)
        assertNull(chapterToOpen { null })
    }
}
