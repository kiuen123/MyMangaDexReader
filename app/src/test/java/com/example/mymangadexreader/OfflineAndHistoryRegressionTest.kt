package com.example.mymangadexreader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.ChapterNavigationManager.ChapterInfo
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.ReadingStatsManager
import com.example.mymangadexreader.data.chapterNumberFromTitle
import com.example.mymangadexreader.data.genreNames
import com.example.mymangadexreader.data.local.ReadingStatsSessionEntity
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.secret.NhentaiGalleryDto
import com.example.mymangadexreader.data.secret.NhentaiGalleryListResponse
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiSortOption
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.throttleLatest
import com.example.mymangadexreader.data.withCachedTags
import com.example.mymangadexreader.ui.viewmodel.secret.SecretHomeViewModel
import com.example.mymangadexreader.ui.viewmodel.secret.SecretTaggedViewModel
import com.example.mymangadexreader.ui.viewmodel.toChapterInfo
import com.example.mymangadexreader.widget.openChapterAction
import com.example.mymangadexreader.widget.openChapterExtras
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineAndHistoryRegressionTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ChapterNavigationManager.setChapterList(emptyList(), clickedChapterId = "none")
        SecretAuthManager.clearSavedFilters()
    }

    // View models observe app-wide state: left running, they would react to other tests without a main dispatcher.
    private val viewModels = mutableListOf<ViewModel>()

    private fun <T : ViewModel> T.stopAfterTest(): T = also { viewModels += it }

    @After
    fun tearDown() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun download(id: String, title: String, manga: String) = DownloadedChapterInfo(
        chapterId = id, mangaId = manga, mangaTitle = "Manga $manga", chapterTitle = title, pageCount = 5, totalBytes = 1L
    )

    private fun manga(id: String): MangaData = Gson().fromJson(
        """
        {"id":"$id","type":"manga",
         "attributes":{"title":{"en":"Cached"},"tags":[
            {"id":"t1","attributes":{"name":{"en":"Action"}}},{"id":"t2","attributes":{"name":{"en":"Drama"}}}]},
         "relationships":[{"id":"c","type":"cover_art","attributes":{"fileName":"cover.png"}}]}
        """,
        MangaData::class.java
    )

    // ───── Downloads ─────

    @Test
    fun `opening a download offers the next downloaded chapter of that manga`() {
        val ch2 = download("off-2", "Ch.2 – Hai", "off-A")
        val downloads = listOf(
            download("off-10", "Ch.10", "off-A"), download("off-x", "Ch.3", "off-B"),
            download("off-one", "Oneshot", "off-A"), ch2, download("off-1", "Ch.1 Vol.1", "off-A")
        )

        DownloadManager.prepareToRead(ch2, downloads, manga = null)

        assertEquals("off-10", ChapterNavigationManager.nextChapter?.id)
        assertEquals("off-1", ChapterNavigationManager.prevChapter?.id)
        assertEquals("off-A", ChapterNavigationManager.currentMangaId)
    }

    @Test
    fun `opening a download keeps the online list but refreshes an older download list`() {
        val ch1 = download("on-1", "Ch.1", "on-A")
        ChapterNavigationManager.setChapterList(
            listOf(ChapterInfo("on-1", "Ch.1"), ChapterInfo("on-2", "Ch.2")), "on-2", mangaId = "on-A"
        )
        DownloadManager.prepareToRead(ch1, listOf(ch1), manga = null)
        assertEquals("on-2", ChapterNavigationManager.nextChapter?.id)

        val first = listOf(download("re-1", "Ch.1", "re-A"), download("re-3", "Ch.3", "re-A"))
        DownloadManager.prepareToRead(first[0], first, manga = null)
        DownloadManager.prepareToRead(first[0], first + download("re-2", "Ch.2", "re-A"), manga = null)
        assertEquals("re-2", ChapterNavigationManager.nextChapter?.id)
    }

    @Test
    fun `chapter number is read from the start of the title only`() {
        assertEquals("10.5", chapterNumberFromTitle("Ch.10.5 Vol.2 – Tên"))
        assertNull(chapterNumberFromTitle("Oneshot"))
        assertNull(chapterNumberFromTitle(" Vol.1 – Ch.3"))
    }

    @Test
    fun `opening a download records it in the reading history`() {
        val info = download("hist-dl-1", "Ch.1", "hist-dl")

        DownloadManager.prepareToRead(info, listOf(info), manga("hist-dl"))

        val entry = ReadingHistoryManager.entriesFlow.value.single { it.mangaId == "hist-dl" }
        assertEquals(listOf("hist-dl-1", "Ch.1", "Manga hist-dl"), listOf(entry.chapterId, entry.chapterTitle, entry.mangaTitle))
        assertEquals("https://uploads.mangadex.org/covers/hist-dl/cover.png.512.jpg", entry.coverUrl)

        // Without cached details the known cover stays.
        DownloadManager.prepareToRead(info, listOf(info), manga = null)
        assertEquals(entry.coverUrl, ReadingHistoryManager.entriesFlow.value.single { it.mangaId == "hist-dl" }.coverUrl)
    }

    // ───── Stats ─────

    @Test
    fun `sessions without genres take them from the cached manga`() = runTest {
        val session = ReadingStatsSessionEntity(
            mangaId = "m", mangaTitle = "M", chapterId = "c", durationSeconds = 60, dateKey = "2026-12-01"
        )

        val tagged = session.withCachedTags(emptyList()) { manga(it).genreNames() }

        assertEquals(
            listOf("Action" to 1, "Drama" to 1),
            ReadingStatsManager.computeSummary(listOf(tagged)).topGenres
        )
        val own = session.copy(tagsJson = "[\"Comedy\"]")
        assertEquals(own, own.withCachedTags(listOf("Comedy")) { listOf("Action") })
    }

    // ───── Recently read ─────

    @Test
    fun `chapters opened from history carry their number and groups`() {
        val chapter = Gson().fromJson(
            """{"id":"c1","attributes":{"chapter":"7","pages":1},"relationships":[
                {"id":"g1","type":"scanlation_group"},{"id":"u1","type":"user"},{"id":"g2","type":"scanlation_group"}]}""",
            ChapterData::class.java
        )

        assertEquals(ChapterInfo("c1", "Ch.7", number = "7", groupIds = listOf("g1", "g2")), chapter.toChapterInfo())
    }

    // ───── Widget ─────

    @Test
    fun `widget opens the chapter it shows`() {
        val entry = ReadingHistoryEntry(mangaId = "m", chapterId = "c1", chapterTitle = "Ch.1")

        assertEquals(
            mapOf("open_chapter_id" to "c1", "open_chapter_title" to "Ch.1", "open_manga_id" to "m"),
            openChapterExtras(entry)
        )
        assertNotEquals(openChapterAction(entry), openChapterAction(entry.copy(chapterId = "c2")))
    }

    @Test
    fun `widget refreshes are throttled and end with the final state`() = runTest {
        val page = MutableStateFlow(0)
        val shown = mutableListOf<Int>()
        backgroundScope.launch { page.throttleLatest(3_000).collect { shown += it } }
        delay(1)
        for (i in 1..20) {
            page.value = i
            delay(100)
        }
        delay(10_000)

        assertEquals(listOf(0, 20), shown)
    }

    // ───── Secret lists ─────

    private class Call(val sort: NhentaiSortOption, val query: String, val page: Int) {
        val answer = CompletableDeferred<NhentaiResult<NhentaiGalleryListResponse>>()

        fun succeed(vararg ids: Long) {
            answer.complete(
                NhentaiResult.Success(NhentaiGalleryListResponse(result = ids.map { NhentaiGalleryDto(id = it) }, numPages = 9))
            )
        }

        fun fail() {
            answer.complete(NhentaiResult.Error("offline"))
        }
    }

    private val calls = mutableListOf<Call>()

    private suspend fun answer(call: Call): NhentaiResult<NhentaiGalleryListResponse> {
        calls += call
        return call.answer.await()
    }

    private fun homeViewModel() = SecretHomeViewModel(
        fetch = { s, page -> answer(Call(s.sortOption, s.searchQuery, page)) },
        syncCdn = {}
    ).stopAfterTest()

    private fun taggedViewModel() = SecretTaggedViewModel(
        fetch = { s, page -> answer(Call(s.sortOption, s.tagName, page)) }
    ).stopAfterTest()

    @Test
    fun `home list drops a page of the previous sort order`() = runTest {
        val vm = homeViewModel()
        calls.last().succeed(1)
        vm.loadMore()
        val oldPage = calls.last()
        assertEquals(2, oldPage.page)

        vm.selectSortOption(NhentaiSortOption.POPULAR)
        assertFalse(vm.uiState.value.isLoadingMore)
        calls.last().succeed(10)
        oldPage.succeed(2)

        assertEquals(listOf(10L), vm.uiState.value.galleries.map { it.id })
        assertEquals(1, vm.uiState.value.currentPage)
    }

    @Test
    fun `home list ignores old results while a new search waits to start`() = runTest {
        val vm = homeViewModel()
        calls.last().succeed(1)
        vm.loadMore()
        val oldPage = calls.last()

        vm.onQueryChange("abc")
        oldPage.succeed(2)
        assertEquals(listOf(1L), vm.uiState.value.galleries.map { it.id })
        val before = calls.size
        vm.loadMore()
        assertEquals("page 2 of a search whose page 1 is not loaded", before, calls.size)

        advanceUntilIdle()
        assertEquals("abc" to 1, calls.last().query to calls.last().page)
        calls.last().succeed(20)
        assertEquals(listOf(20L), vm.uiState.value.galleries.map { it.id })
        assertFalse(vm.uiState.value.isLoadingMore)
    }

    @Test
    fun `home list clears old galleries only when new criteria fail`() = runTest {
        val vm = homeViewModel()
        calls.last().succeed(1)

        vm.refresh()
        calls.last().fail()
        assertEquals(listOf(1L), vm.uiState.value.galleries.map { it.id })

        vm.selectSortOption(NhentaiSortOption.POPULAR)
        calls.last().fail()
        assertTrue(vm.uiState.value.galleries.isEmpty())
        assertFalse(vm.uiState.value.hasMore)
        assertEquals("offline", vm.uiState.value.error)
    }

    @Test
    fun `tagged list drops old pages and old galleries after a sort change`() = runTest {
        val vm = taggedViewModel()
        vm.load(5L, "tag")
        calls.last().succeed(1)
        vm.loadMore()
        val oldPage = calls.last()

        vm.selectSort(NhentaiSortOption.POPULAR)
        calls.last().succeed(10)
        oldPage.succeed(2)
        assertEquals(listOf(10L), vm.uiState.value.galleries.map { it.id })
        assertFalse(vm.uiState.value.isLoadingMore)

        vm.selectSort(NhentaiSortOption.NEWEST)
        calls.last().fail()
        assertTrue(vm.uiState.value.galleries.isEmpty())
        assertFalse(vm.uiState.value.hasMore)
    }
}
