package com.example.mymangadexreader

import com.example.mymangadexreader.data.ApkDownloadState
import com.example.mymangadexreader.data.ApkDownloader
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.ChapterNavigationManager.ChapterInfo
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import com.example.mymangadexreader.data.secret.InMemorySharedPreferences
import com.example.mymangadexreader.data.secret.NhentaiNetworkClient
import com.example.mymangadexreader.data.secret.SecretOfflineManager
import com.example.mymangadexreader.data.worker.downloadPageFile
import com.example.mymangadexreader.ui.reader.needsStoragePermission
import com.example.mymangadexreader.ui.viewmodel.HomeViewModel
import com.example.mymangadexreader.ui.viewmodel.MangaSortOption
import com.example.mymangadexreader.ui.viewmodel.ReadingTimer
import com.example.mymangadexreader.ui.viewmodel.chapterIdsUpTo
import com.example.mymangadexreader.ui.viewmodel.shouldAutoLoadMore
import com.google.gson.Gson
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Element

class FollowUpBugRegressionTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun bytes(size: Int, value: Byte = 1) = ByteArray(size) { value }

    private fun <T> withServer(block: (MockWebServer) -> T): T {
        val server = MockWebServer()
        server.start()
        return try {
            block(server)
        } finally {
            server.shutdown()
        }
    }

    // ───── Reader context ─────

    @Test
    fun `returning to a reader brings its own manga back`() {
        ChapterNavigationManager.setChapterList(
            listOf(ChapterInfo("a1", "A1"), ChapterInfo("a2", "A2")), "a1", "A", "Manga A", listOf("Action")
        )
        val readerA = ChapterNavigationManager.snapshot()
        ChapterNavigationManager.setChapterList(listOf(ChapterInfo("b1", "B1"), ChapterInfo("b2", "B2")), "b1", "B", "Manga B")

        ChapterNavigationManager.restore(readerA)

        assertEquals("a2", ChapterNavigationManager.nextChapter?.id)
        assertEquals("A", ChapterNavigationManager.currentMangaId)
        assertEquals("Manga A", ChapterNavigationManager.currentMangaTitle)
        assertEquals(listOf("Action"), ChapterNavigationManager.currentMangaTags)
    }

    @Test
    fun `chapter outside the list has no next chapter`() {
        ChapterNavigationManager.setChapterList(
            listOf(ChapterInfo("vi-1", "1"), ChapterInfo("vi-2", "2")), clickedChapterId = "en-7", mangaId = "M"
        )

        assertNull(ChapterNavigationManager.nextChapter)
        assertNull(ChapterNavigationManager.prevChapter)
    }

    // ───── Reading history ─────

    @Test
    fun `going to the next chapter moves the history entry along`() {
        val first = ReadingHistoryEntry(
            mangaId = "hist-A", mangaTitle = "Manga A", coverUrl = "cover", chapterId = "hist-a51",
            chapterTitle = "Ch.51", currentPage = 2, totalPages = 3, lastReadAt = 1L
        )
        ReadingHistoryManager.saveEntry(first)
        ReadingHistoryManager.saveEntry(first.copy(mangaId = "hist-B", chapterId = "hist-b1"))

        ReadingHistoryManager.moveToChapter("hist-A", "hist-a52", "Ch.52")
        ReadingHistoryManager.updateProgress("hist-a52", currentPage = 1, totalPages = 4)

        val entries = ReadingHistoryManager.entriesFlow.value.filter { it.mangaId.startsWith("hist-") }
        val moved = entries.single { it.mangaId == "hist-A" }
        assertEquals("newest first", "hist-A", entries.first().mangaId)
        assertEquals(listOf("hist-a52", "Ch.52", "cover"), listOf(moved.chapterId, moved.chapterTitle, moved.coverUrl))
        assertEquals(listOf(1, 4), listOf(moved.currentPage, moved.totalPages))
        assertTrue(moved.lastReadAt > 1L)
        assertEquals("hist-b1", entries.single { it.mangaId == "hist-B" }.chapterId)
    }

    @Test
    fun `opening the chapter that history already points at changes nothing`() {
        val entry = ReadingHistoryEntry(
            mangaId = "hist-C", chapterId = "hist-c1", chapterTitle = "Ch.1", currentPage = 2, totalPages = 3, lastReadAt = 1L
        )
        ReadingHistoryManager.saveEntry(entry)

        ReadingHistoryManager.moveToChapter("hist-C", "hist-c1", "Ch.1")
        ReadingHistoryManager.moveToChapter("hist-unknown", "hist-u1", "Ch.1")

        val entries = ReadingHistoryManager.entriesFlow.value
        assertEquals(entry, entries.single { it.mangaId == "hist-C" })
        assertTrue(entries.none { it.mangaId == "hist-unknown" })
    }

    // ───── Reading time ─────

    @Test
    fun `time with the reader off screen is not counted`() {
        var now = 0L
        val timer = ReadingTimer { now }
        timer.onVisible()
        timer.start()
        now += 60_000
        timer.onHidden()
        now += 8 * 3_600_000L
        timer.onVisible()
        now += 30_000

        assertEquals(90L, timer.stop())
        assertEquals("a stopped timer counts nothing", 0L, timer.stop())
    }

    @Test
    fun `each chapter starts from zero`() {
        var now = 0L
        val timer = ReadingTimer { now }
        timer.onVisible()
        timer.start()
        now += 60_000
        timer.stop()
        timer.start()
        now += 5_000

        assertEquals(5L, timer.stop())
    }

    // ───── Downloads ─────

    @Test
    fun `two downloads of the same page do not break each other`() = withServer { server ->
        val page = bytes(200_000)
        // The first download is still writing when the second one starts and finishes.
        server.enqueue(MockResponse().setBody(Buffer().write(page)).throttleBody(50_000, 300, TimeUnit.MILLISECONDS))
        server.enqueue(MockResponse().setBody(Buffer().write(page)))
        val out = File(temp.root, "page_0000.img")
        val failures = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        fun download() = thread {
            runCatching { downloadPageFile(OkHttpClient(), server.url("/p").toString(), out) }
                .onFailure { failures += it }
        }
        val slow = download()
        while (temp.root.list()!!.isEmpty()) Thread.sleep(5)
        val fast = download()
        fast.join()
        slow.join()

        assertEquals(emptyList<Throwable>(), failures.toList())
        assertArrayEquals(page, out.readBytes())
        assertEquals(listOf("page_0000.img"), temp.root.list()!!.toList())
    }

    // ───── App update ─────

    @Test
    fun `update download keeps its state and opens the installer once`() = runBlocking {
        val finish = CompletableDeferred<Unit>()
        val downloader = ApkDownloader(CoroutineScope(Dispatchers.Unconfined))
        val downloaded = ApkDownloadState.Downloaded(File("update.apk"))
        downloader.start("v1") { onState ->
            onState(ApkDownloadState.Downloading(0.5f, 1, 2))
            finish.await()
            downloaded
        }
        assertEquals(ApkDownloadState.Downloading(0.5f, 1, 2), downloader.current.value?.state)
        assertTrue(downloader.ownsFiles)

        finish.complete(Unit)
        assertEquals(ApkDownloader.Current("v1", downloaded, openInstaller = true), downloader.current.value)
        downloader.installerOpened()
        assertEquals(ApkDownloader.Current("v1", downloaded, openInstaller = false), downloader.current.value)
        assertTrue(downloader.ownsFiles)
    }

    @Test
    fun `cancelled update download reports nothing any more`() = runBlocking {
        lateinit var report: (ApkDownloadState) -> Unit
        val downloader = ApkDownloader(CoroutineScope(Dispatchers.Unconfined))
        downloader.start("v1") { onState ->
            report = onState
            awaitCancellation()
        }
        downloader.cancel()
        report(ApkDownloadState.Downloading(0.9f, 9, 10))

        assertNull(downloader.current.value)
        assertFalse(downloader.ownsFiles)
    }

    // ───── Secret Mode ─────

    @Test
    fun `rejected token refresh does not hang however many requests wait for it`() = withServer { server ->
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(401)
        }
        val refreshMutex = Mutex()
        val refreshTimedOut = AtomicBoolean(false)
        lateinit var refreshClient: OkHttpClient
        val client = OkHttpClient.Builder()
            .authenticator(
                NhentaiNetworkClient.refreshingAuthenticator(
                    refreshableToken = { "expired" },
                    refresh = {
                        // Like NhentaiRepository: one refresh at a time, enqueued by Retrofit.
                        runBlocking {
                            withTimeoutOrNull(4_000) {
                                refreshMutex.withLock { refreshClient.awaitCode(server.url("/api/v2/auth/refresh").toString()) }
                            } ?: refreshTimedOut.set(true)
                        }
                        null
                    }
                )
            )
            .build()
        refreshClient = NhentaiNetworkClient.refreshClientFor(client)

        val codes = runBlocking {
            List(client.dispatcher.maxRequestsPerHost) { async { client.awaitCode(server.url("/api/v2/$it").toString()) } }.awaitAll()
        }

        assertFalse("refresh was blocked by the requests waiting for it", refreshTimedOut.get())
        assertEquals(List(codes.size) { 401 }, codes)
    }

    private suspend fun OkHttpClient.awaitCode(url: String): Int = suspendCancellableCoroutine { continuation ->
        newCall(Request.Builder().url(url).build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) = response.use { continuation.resume(it.code) }
        })
    }

    @Test
    fun `interrupted gallery page is downloaded again`() = withServer { server ->
        val page = bytes(64 * 1024, 2)
        server.enqueue(
            MockResponse().setBody(Buffer().write(bytes(512 * 1024)))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )
        server.enqueue(MockResponse().setBody(Buffer().write(page)))
        val urls = listOf(server.url("/1.jpg").toString())
        val download = suspend { SecretOfflineManager.downloadGalleryPages(OkHttpClient(), temp.root, urls) {} }

        runBlocking {
            assertTrue(runCatching { download() }.isFailure)
            val saved = download()
            assertArrayEquals(page, File(saved.single()).readBytes())
        }
    }

    @Test
    fun `pages from an unfinished download of an older version are not trusted`() = withServer { server ->
        val page = bytes(1_000, 2)
        server.enqueue(MockResponse().setBody(Buffer().write(page)))
        File(temp.root, "page_1.jpg").writeBytes(bytes(10))

        val saved = runBlocking {
            SecretOfflineManager.downloadGalleryPages(
                OkHttpClient(), temp.root, listOf(server.url("/1.jpg").toString())
            ) {}
        }

        assertArrayEquals(page, File(saved.single()).readBytes())
    }

    @Test
    fun `finished pages are reused when a gallery download resumes`() = withServer { server ->
        server.enqueue(MockResponse().setBody(Buffer().write(bytes(1_000))))
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setBody(Buffer().write(bytes(1_000))))
        val urls = listOf("/1.jpg", "/2.jpg").map { server.url(it).toString() }

        runBlocking {
            assertTrue(runCatching { SecretOfflineManager.downloadGalleryPages(OkHttpClient(), temp.root, urls) {} }.isFailure)
            assertEquals(2, SecretOfflineManager.downloadGalleryPages(OkHttpClient(), temp.root, urls) {}.size)
        }
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `cancelling a gallery download stops it`() = withServer { server ->
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                MockResponse().setBody(Buffer().write(bytes(20_000))).throttleBody(10_000, 200, TimeUnit.MILLISECONDS)
        }
        val urls = List(8) { server.url("/$it.jpg").toString() }
        runBlocking {
            val job = launch(Dispatchers.IO) {
                SecretOfflineManager.downloadGalleryPages(OkHttpClient(), temp.root, urls) {}
            }
            server.takeRequest(5, TimeUnit.SECONDS)
            job.cancelAndJoin()
        }

        assertTrue("requests after cancel: ${server.requestCount}", server.requestCount <= 2)
    }

    // ───── Update notifications ─────

    private fun manga(id: String, latest: String): MangaData = Gson().fromJson(
        """{"id":"$id","type":"manga","attributes":{"latestUploadedChapter":"$latest"}}""", MangaData::class.java
    )

    private val events = mutableListOf<String>()

    private suspend fun fetch(vararg list: MangaData, beforeReturn: suspend () -> Unit = {}) =
        UpdateNotificationManager.fetchAndHandle(
            fetch = {
                beforeReturn()
                Result.Success(list.map { TrackedMangaItem(it, inLibrary = true, inMdList = false, mdListNames = emptyList()) })
            },
            notify = { events += "notify " + it.map(MangaData::id) },
            autoDownload = { events += "download " + it.map(MangaData::id) }
        )

    @Test
    fun `new chapters are announced and downloaded once whoever fetches them first`() = runBlocking {
        UpdateNotificationManager.loadState(InMemorySharedPreferences())

        fetch(manga("m1", "c1"), manga("m2", "c1"))?.join()
        assertEquals("the first fetch is only the baseline", emptyList<String>(), events)

        fetch(manga("m1", "c2"), manga("m2", "c1"))?.join()
        fetch(manga("m1", "c2"), manga("m2", "c1"))?.join()
        assertEquals(listOf("notify [m1]", "download [m1]"), events)
        assertEquals(setOf("m1"), UpdateNotificationManager.unreadUpdatedIdsFlow.value)
    }

    @Test
    fun `slow older fetch does not announce the same chapter again`() = runBlocking {
        UpdateNotificationManager.loadState(InMemorySharedPreferences())
        fetch(manga("m1", "c1"))?.join()

        // The first fetch still sees c1 but returns only after the second one was started.
        val slow = launch(start = CoroutineStart.UNDISPATCHED) { fetch(manga("m1", "c1"), beforeReturn = { delay(200) }) }
        fetch(manga("m1", "c2"))?.join()
        slow.join()
        fetch(manga("m1", "c2"))?.join()

        assertEquals(listOf("notify [m1]", "download [m1]"), events)
    }

    // ───── Saving images ─────

    @Test
    fun `saving an image asks for storage permission only up to Android 9`() {
        assertTrue(needsStoragePermission(26))
        assertTrue(needsStoragePermission(28))
        assertFalse(needsStoragePermission(29))

        val manifest = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val permissions = manifest.getElementsByTagName("uses-permission")
        val storage = (0 until permissions.length).map { permissions.item(it) as Element }
            .single { it.getAttribute("android:name") == "android.permission.WRITE_EXTERNAL_STORAGE" }
        assertEquals("28", storage.getAttribute("android:maxSdkVersion"))
    }

    // ───── Home & MangaDetail follow-up fixes ─────

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun withMainDispatcher(block: () -> Unit) {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun mangaListPage(ids: List<String>, total: Int): Result<MangaListResponse> {
        val dataJson = ids.joinToString(",") { id ->
            """{"id":"$id","type":"manga","attributes":{"title":{"en":"$id"}},"relationships":[]}"""
        }
        return Result.Success(
            Gson().fromJson(
                """{"result":"ok","data":[$dataJson],"limit":20,"offset":0,"total":$total}""",
                MangaListResponse::class.java
            )
        )
    }

    private fun chapterItem(id: String, number: String?): ChapterData {
        val chJson = if (number == null) "null" else "\"$number\""
        return Gson().fromJson(
            """{"id":"$id","attributes":{"chapter":$chJson,"pages":10}}""",
            ChapterData::class.java
        )
    }

    @Test
    fun `home reset clears previous results when new filter fails`() = withMainDispatcher {
        var calls = 0
        val statsCalls = mutableListOf<List<String>>()
        val viewModel = HomeViewModel(
            fetchTags = { Result.Success(emptyList()) },
            discover = { _, _, _ ->
                when (++calls) {
                    1 -> mangaListPage(listOf("m1", "m2"), total = 10)
                    else -> Result.Error("offline")
                }
            },
            fetchStatistics = { ids ->
                statsCalls.add(ids)
                Result.Success(ids.associateWith { MangaStatisticsData(follows = 10) })
            }
        )
        try {
            assertEquals(listOf("m1", "m2"), viewModel.uiState.value.mangaList.map { it.id })
            assertEquals(listOf(listOf("m1", "m2")), statsCalls)
            assertEquals(setOf("m1", "m2"), viewModel.uiState.value.statisticsMap.keys)
            assertEquals(10, viewModel.uiState.value.statisticsMap["m1"]?.follows)
            assertEquals(10, viewModel.uiState.value.statisticsMap["m2"]?.follows)
            viewModel.selectSortOption(MangaSortOption.entries.first { it != viewModel.uiState.value.sortOption })

            val state = viewModel.uiState.value
            assertTrue(state.mangaList.isEmpty())
            assertEquals(0, state.currentOffset)
            assertFalse(state.hasMore)
            assertEquals("offline", state.error)

            viewModel.loadMore()
            assertEquals(2, calls)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `home load more stops after error until retryLoadMore is called`() = withMainDispatcher {
        var calls = 0
        val statsCalls = mutableListOf<List<String>>()
        val viewModel = HomeViewModel(
            fetchTags = { Result.Success(emptyList()) },
            discover = { _, _, _ ->
                when (++calls) {
                    1 -> mangaListPage(listOf("m1"), total = 10)
                    2 -> Result.Error("timeout")
                    else -> mangaListPage(listOf("m2"), total = 10)
                }
            },
            fetchStatistics = { ids ->
                statsCalls.add(ids)
                Result.Success(ids.associateWith { MangaStatisticsData(follows = 20) })
            }
        )
        try {
            viewModel.loadMore()
            assertEquals(2, calls)
            assertTrue(viewModel.uiState.value.loadMoreFailed)
            assertFalse(viewModel.uiState.value.isLoadingMore)
            assertFalse(shouldAutoLoadMore(10, 9, hasMore = true, isLoadingMore = false, loadMoreFailed = true))

            viewModel.loadMore()
            assertEquals(2, calls)

            viewModel.retryLoadMore()
            assertEquals(3, calls)
            assertFalse(viewModel.uiState.value.loadMoreFailed)
            assertEquals(listOf("m1", "m2"), viewModel.uiState.value.mangaList.map { it.id })
            assertEquals(listOf(listOf("m1"), listOf("m2")), statsCalls)
            assertEquals(setOf("m1", "m2"), viewModel.uiState.value.statisticsMap.keys)
            assertEquals(20, viewModel.uiState.value.statisticsMap["m1"]?.follows)
            assertEquals(20, viewModel.uiState.value.statisticsMap["m2"]?.follows)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `home retry reloads tags only when availableTags is empty`() = withMainDispatcher {
        var tagCalls = 0
        val tag = Gson().fromJson("""{"id":"t1","attributes":{"name":{"en":"Action"}}}""", Tag::class.java)
        val viewModel = HomeViewModel(
            fetchTags = {
                if (++tagCalls == 1) Result.Error("network") else Result.Success(listOf(tag))
            },
            discover = { _, _, _ -> mangaListPage(emptyList(), total = 0) }
        )
        try {
            assertEquals(1, tagCalls)
            assertTrue(viewModel.uiState.value.availableTags.isEmpty())

            viewModel.retry()
            assertEquals(2, tagCalls)
            assertEquals(listOf("t1"), viewModel.uiState.value.availableTags.map { it.id })

            viewModel.retry()
            assertEquals(2, tagCalls)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `chapterIdsUpTo handles unnumbered chapters properly`() {
        val chapters = listOf(
            chapterItem("extra0", null),
            chapterItem("ch1", "1"),
            chapterItem("extra1", "Extra"),
            chapterItem("ch2", "2"),
            chapterItem("ch3", "3")
        )

        assertEquals(listOf("extra1"), chapterIdsUpTo("extra1", chapters))
        assertEquals(listOf("ch1", "ch2"), chapterIdsUpTo("ch2", chapters))
        assertEquals(emptyList<String>(), chapterIdsUpTo("missing", chapters))
    }
}
