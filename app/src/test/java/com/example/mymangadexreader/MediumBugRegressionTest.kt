package com.example.mymangadexreader

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.OrderedWrites
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.local.ReadingStatsSessionEntity
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.isRefreshTokenRejected
import com.example.mymangadexreader.data.sessionsToRestore
import com.example.mymangadexreader.data.worker.shouldRetryDownload
import com.example.mymangadexreader.ui.reader.pageOfScroll
import com.example.mymangadexreader.ui.reader.pageOfSpread
import com.example.mymangadexreader.ui.reader.scrollTarget
import com.example.mymangadexreader.ui.viewmodel.HomeViewModel
import com.example.mymangadexreader.ui.viewmodel.MangaDetailViewModel
import com.example.mymangadexreader.ui.viewmodel.MangaSortOption
import com.example.mymangadexreader.ui.viewmodel.ReaderUiState
import com.example.mymangadexreader.ui.viewmodel.alreadyShows
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MediumBugRegressionTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // View models observe app-wide state: left running, they would react to other tests without a main dispatcher.
    private val viewModels = mutableListOf<ViewModel>()

    private fun <T : ViewModel> T.stopAfterTest(): T = also { viewModels += it }

    @After
    fun tearDown() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    // ───── Downloads ─────

    @Test
    fun `download state writes finish in the order they were submitted`() = runTest {
        val stored = mutableListOf<String>()
        val writes = OrderedWrites(backgroundScope)
        writes.submit { delay(100); stored += "DOWNLOADING" }
        writes.submit { stored += "COMPLETED" }
        delay(1_000)

        assertEquals(listOf("DOWNLOADING", "COMPLETED"), stored)
    }

    @Test
    fun `one failing state write does not block later ones`() = runTest {
        val stored = mutableListOf<String>()
        val writes = OrderedWrites(backgroundScope)
        writes.submit { throw IllegalStateException("disk full") }
        writes.submit { stored += "COMPLETED" }
        delay(1_000)

        assertEquals(listOf("COMPLETED"), stored)
    }

    @Test
    fun `removed chapters are not retried`() {
        assertFalse(shouldRetryDownload(httpCode = 404, attempt = 0))
        assertFalse(shouldRetryDownload(httpCode = 410, attempt = 0))
    }

    @Test
    fun `temporary failures are retried a limited number of times`() {
        listOf(null, 401, 408, 429, 500, 503).forEach { code ->
            assertTrue("$code", shouldRetryDownload(code, attempt = 0))
            assertFalse("$code", shouldRetryDownload(code, attempt = 20))
        }
    }

    // ───── Login ─────

    @Test
    fun `only a rejected refresh token is thrown away`() {
        assertTrue(isRefreshTokenRejected(400))
        assertTrue(isRefreshTokenRejected(401))
        listOf(403, 408, 429, 500, 502, 503).forEach { assertFalse("$it", isRefreshTokenRejected(it)) }
    }

    // ───── Restore ─────

    @Test
    fun `restoring an old backup keeps newer reading progress`() {
        fun entry(manga: String, chapter: String, at: Long) =
            ReadingHistoryEntry(mangaId = manga, chapterId = chapter, lastReadAt = at)
        ReadingHistoryManager.restoreFromBackup(listOf(entry("restore-m", "new", 200L)), emptySet(), emptyMap())
        ReadingHistoryManager.restoreFromBackup(
            listOf(entry("restore-m", "old", 100L), entry("restore-other", "only", 50L)), emptySet(), emptyMap()
        )

        val byManga = ReadingHistoryManager.entriesFlow.value.associateBy { it.mangaId }
        assertEquals("new", byManga["restore-m"]?.chapterId)
        assertEquals("only", byManga["restore-other"]?.chapterId)
    }

    @Test
    fun `restored reading sessions neither overwrite nor duplicate existing ones`() {
        fun session(id: Long, chapter: String, at: Long) = ReadingStatsSessionEntity(
            id = id, mangaId = "m", mangaTitle = "M", chapterId = chapter,
            durationSeconds = 60, dateKey = "2026-12-01", recordedAt = at
        )
        val existing = listOf(session(1, "local", 10L), session(2, "shared", 20L))
        val backup = listOf(session(1, "from-backup", 30L), session(7, "shared", 20L))

        val restored = sessionsToRestore(existing, backup)

        assertEquals(listOf("from-backup"), restored.map { it.chapterId })
        assertEquals(listOf(0L), restored.map { it.id })
    }

    // ───── Reader ─────

    @Test
    fun `last spread counts as the last page`() {
        assertEquals(19, pageOfSpread(spread = 9, pageCount = 20, doublePageSpread = true))
        assertEquals(20, pageOfSpread(spread = 10, pageCount = 21, doublePageSpread = true))
        assertEquals(0, pageOfSpread(spread = 0, pageCount = 20, doublePageSpread = true))
        assertEquals(16, pageOfSpread(spread = 8, pageCount = 20, doublePageSpread = true))
        assertEquals(19, pageOfSpread(spread = 19, pageCount = 20, doublePageSpread = false))
    }

    private fun scrollPage(
        first: Int = 8, loaded: Boolean = true, forward: Boolean = true, bottom: Int? = 1000
    ) = pageOfScroll(
        firstVisible = first, pageCount = 10, lastPageLoaded = loaded,
        scrolledForward = forward, lastPageBottom = bottom, viewportEnd = 1000
    )

    @Test
    fun `scrolling to the bottom of a short last page counts as the last page`() {
        assertEquals(9, scrollPage())
    }

    @Test
    fun `last page is not counted before it was really reached`() {
        assertEquals(8, scrollPage(bottom = 1001))
        assertEquals(8, scrollPage(bottom = null))
        // Pages that are still loading are tiny, so all of them can be on screen at once.
        assertEquals(0, scrollPage(first = 0, loaded = false))
        assertEquals(0, scrollPage(first = 0, forward = false))
        assertNull(scrollPage(first = 10, bottom = null))
    }

    @Test
    fun `reopening at the end keeps the last page until the reader scrolls`() {
        // After a rotation the list starts without scroll history and with images still loading.
        assertEquals(
            9,
            pageOfScroll(
                firstVisible = 8, pageCount = 10, lastPageLoaded = false, scrolledForward = false,
                lastPageBottom = null, viewportEnd = 1000, resumedAtEnd = true
            )
        )
    }

    @Test
    fun `previous button moves the screen when the last page was reached by scrolling`() {
        // Page 9 (last) is reported while page 8 is still the first one on screen.
        assertEquals(8, scrollTarget(currentPage = 8, reportedPage = 9, firstVisible = 8, firstVisibleOffset = 300, pageCount = 10))
        assertEquals(7, scrollTarget(currentPage = 8, reportedPage = 9, firstVisible = 8, firstVisibleOffset = 0, pageCount = 10))
        assertEquals(6, scrollTarget(currentPage = 8, reportedPage = 9, firstVisible = 6, firstVisibleOffset = 50, pageCount = 10))
        assertEquals(0, scrollTarget(currentPage = 0, reportedPage = 1, firstVisible = 0, firstVisibleOffset = 0, pageCount = 2))
    }

    @Test
    fun `list only scrolls when the wanted page differs from the reported one`() {
        assertNull(scrollTarget(currentPage = 9, reportedPage = 9, firstVisible = 8, firstVisibleOffset = 300, pageCount = 10))
        assertNull(scrollTarget(currentPage = 4, reportedPage = 4, firstVisible = 4, firstVisibleOffset = 10, pageCount = 10))
        assertNull(scrollTarget(currentPage = 10, reportedPage = 4, firstVisible = 4, firstVisibleOffset = 0, pageCount = 10))
        assertEquals(2, scrollTarget(currentPage = 2, reportedPage = 9, firstVisible = 8, firstVisibleOffset = 0, pageCount = 10))
        assertEquals(8, scrollTarget(currentPage = 8, reportedPage = 9, firstVisible = 9, firstVisibleOffset = 0, pageCount = 10))
    }

    @Test
    fun `rotating does not reload the chapter on screen`() {
        assertTrue(ReaderUiState(chapterId = "c", pages = listOf("p")).alreadyShows("c"))
        assertTrue(ReaderUiState(chapterId = "c", isLoading = true).alreadyShows("c"))
        assertFalse(ReaderUiState(chapterId = "c", error = "x").alreadyShows("c"))
        assertFalse(ReaderUiState(chapterId = "c", pages = listOf("p")).alreadyShows("d"))
        assertFalse(ReaderUiState().alreadyShows("c"))
    }

    // ───── Overlapping loads ─────

    private fun mangaPage(total: Int): Result<MangaListResponse> = Result.Success(
        Gson().fromJson("""{"result":"ok","data":[],"limit":20,"offset":0,"total":$total}""", MangaListResponse::class.java)
    )

    private fun chapters(id: String): Result<ChapterListResponse> = Result.Success(
        Gson().fromJson(
            """{"result":"ok","data":[{"id":"$id","type":"chapter","attributes":{"chapter":"1"}}],"limit":1,"offset":0,"total":1}""",
            ChapterListResponse::class.java
        )
    )

    @Test
    fun `next page of the previous search is dropped when a new search starts`() = runTest {
        val slowNextPage = CompletableDeferred<Result<MangaListResponse>>()
        var calls = 0
        val viewModel = HomeViewModel(
            fetchTags = { Result.Success(emptyList()) },
            discover = { _, _, _ ->
                when (++calls) {
                    1 -> mangaPage(total = 10)
                    2 -> slowNextPage.await()
                    else -> mangaPage(total = 0)
                }
            }
        ).stopAfterTest()
        viewModel.loadMore()
        viewModel.selectSortOption(MangaSortOption.entries.first { it != viewModel.uiState.value.sortOption })
        slowNextPage.complete(mangaPage(total = 10))
        advanceUntilIdle()

        assertEquals(3, calls)
        assertFalse("stale page must not change the new result", viewModel.uiState.value.hasMore)
        assertFalse(viewModel.uiState.value.isLoadingMore)
    }

    @Test
    fun `chapters of the previous language do not replace the current ones`() = runTest {
        val slowVietnamese = CompletableDeferred<Result<ChapterListResponse>>()
        val slowMissing = CompletableDeferred<Result<List<Int>>>()
        val viewModel = MangaDetailViewModel(
            fetchChapters = { _, language -> if (language == "vi") slowVietnamese.await() else chapters("en-1") },
            fetchMissingChapters = { _, language ->
                if (language == "vi") slowMissing.await() else Result.Success(emptyList())
            }
        ).stopAfterTest()
        viewModel.loadChapters("m", "vi")
        viewModel.loadChapters("m", "en")
        slowVietnamese.complete(chapters("vi-1"))
        slowMissing.complete(Result.Success(listOf(5)))
        advanceUntilIdle()

        assertEquals(listOf("en-1"), viewModel.uiState.value.chapters.map { it.id })
        assertTrue(viewModel.uiState.value.missingChapters.isEmpty())
    }

    @Test
    fun `view models can still be created by the default factory`() {
        // viewModel() instantiates these through their no-argument constructor.
        HomeViewModel::class.java.getConstructor()
        MangaDetailViewModel::class.java.getConstructor()
    }

    // ───── App lock ─────

    @Test
    fun `app lock asks for a combination that Android 9 and 10 support`() {
        val weakOrPin = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        val strongOrPin = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        assertEquals(listOf(weakOrPin, weakOrPin), listOf(28, 29).map(::appLockAuthenticators))
        assertEquals(listOf(strongOrPin, strongOrPin), listOf(27, 30).map(::appLockAuthenticators))
    }

    @Test
    fun `app locks again when it leaves the screen`() {
        assertTrue(shouldLockOnStop(lockEnabled = true, unlocked = true, changingConfigurations = false))
        assertFalse(shouldLockOnStop(lockEnabled = false, unlocked = true, changingConfigurations = false))
        assertFalse(shouldLockOnStop(lockEnabled = true, unlocked = true, changingConfigurations = true))
        assertFalse(shouldLockOnStop(lockEnabled = true, unlocked = false, changingConfigurations = false))
    }
}
