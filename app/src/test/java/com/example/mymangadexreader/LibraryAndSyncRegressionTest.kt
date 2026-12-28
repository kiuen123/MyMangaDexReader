package com.example.mymangadexreader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mymangadexreader.data.PendingReadSync
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.MangaDexApiService
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.findNewChapters
import com.example.mymangadexreader.data.isDownloadable
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MangaStatus
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.model.MdListResponse
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import com.example.mymangadexreader.data.repository.mergeMangaPages
import com.example.mymangadexreader.data.secret.InMemorySharedPreferences
import com.example.mymangadexreader.data.shouldRetryReadMarkers
import com.example.mymangadexreader.data.updateSummary
import com.example.mymangadexreader.ui.screens.listTabState
import com.example.mymangadexreader.ui.viewmodel.AccountSection
import com.example.mymangadexreader.ui.viewmodel.LibraryViewModel
import com.example.mymangadexreader.ui.viewmodel.MdListViewModel
import com.example.mymangadexreader.ui.viewmodel.ProfileViewModel
import com.google.gson.Gson
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryAndSyncRegressionTest {

    private val gson = Gson()
    private val viewModels = mutableListOf<ViewModel>()
    private val realApi = MangaRepository.api

    private fun <T : ViewModel> T.stopAfterTest(): T = also { viewModels += it }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        PendingReadSync.loadState(InMemorySharedPreferences())
        TokenManager.accessToken = "token"
    }

    // The managers are app-wide: what is left in them would reach other tests.
    @After
    fun tearDown() {
        viewModels.forEach { it.viewModelScope.cancel() }
        MangaRepository.api = realApi
        TokenManager.clear()
        UpdateNotificationManager.markAllAsRead()
        Dispatchers.resetMain()
    }

    /** Sends the repository to a local server that answers with [answer]. */
    private fun withApi(answer: (RecordedRequest) -> MockResponse, block: suspend (MockWebServer) -> Unit) {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answer(request)
        }
        server.start()
        try {
            MangaRepository.api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(OkHttpClient.Builder().retryOnConnectionFailure(false).build())
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)
            runBlocking { block(server) }
        } finally {
            server.shutdown()
        }
    }

    private fun MockWebServer.nextRequest(): RecordedRequest = takeRequest(5, TimeUnit.SECONDS)!!

    private fun json(body: String) = MockResponse().setBody(body)

    private fun manga(id: String, updatedAt: String = "", latest: String = "", last: String = ""): MangaData = gson.fromJson(
        """{"id":"$id","type":"manga","attributes":{"title":{"en":"Manga $id"},"updatedAt":"$updatedAt",
            "latestUploadedChapter":"$latest","lastChapter":"$last"},"relationships":[]}""",
        MangaData::class.java
    )

    private fun mangaPage(vararg ids: String): Result<MangaListResponse> =
        Result.Success(MangaListResponse("ok", ids.map { manga(it) }, ids.size, 0, ids.size))

    private fun listJson(id: String, version: Int = 1, manga: List<String> = emptyList()): String {
        val relationships = manga.joinToString { """{"id":"$it","type":"manga"}""" }
        return """{"id":"$id","type":"custom_list","relationships":[$relationships],
            "attributes":{"name":"$id","visibility":"private","version":$version}}"""
    }

    private fun mdList(id: String, version: Int = 1, vararg manga: String): MdListData =
        gson.fromJson(listJson(id, version, manga.toList()), MdListData::class.java)

    // ───── Library ─────

    private fun library(fetchManga: suspend (List<String>) -> Result<MangaListResponse>) = LibraryViewModel(
        fetchStatuses = {
            Result.Success(mapOf("reading-1" to MangaStatus.READING.code, "done-1" to MangaStatus.COMPLETED.code))
        },
        fetchFollowed = { Result.Error("offline") },
        fetchManga = fetchManga,
        fetchReadMarkers = { Result.Success(emptyMap()) }
    ).stopAfterTest()

    @Test
    fun `late answer of the previous library tab is dropped`() = runTest {
        val slowReading = CompletableDeferred<Result<MangaListResponse>>()
        val viewModel = library { ids -> if ("reading-1" in ids) slowReading.await() else mangaPage("done-1") }
        viewModel.selectStatus(MangaStatus.COMPLETED)
        slowReading.complete(mangaPage("reading-1"))
        advanceUntilIdle()

        assertEquals(listOf("done-1"), viewModel.uiState.value.mangaList.map { it.id })
        assertFalse(viewModel.uiState.value.isLoadingManga)
    }

    @Test
    fun `library error belongs to the tab that failed`() = runTest {
        val viewModel = library { ids -> if ("reading-1" in ids) Result.Error("timeout") else mangaPage("done-1") }
        assertEquals("timeout", viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.mangaList.isEmpty())

        viewModel.selectStatus(MangaStatus.COMPLETED)
        assertNull("the next tab loaded fine", viewModel.uiState.value.error)

        viewModel.selectStatus(null)
        assertEquals("a followed list that never loaded is not empty", "offline", viewModel.uiState.value.error)

        viewModel.selectStatus(MangaStatus.DROPPED)
        assertNull("this tab really is empty", viewModel.uiState.value.error)
    }

    @Test
    fun `more than 100 manga keep one order over all requests`() {
        val pages = listOf(
            listOf(manga("a", "2026-12-05T00:00:00+00:00"), manga("b", "2026-12-01T00:00:00+00:00")),
            listOf(manga("c", "2026-12-06T00:00:00+00:00"), manga("a", "2026-12-05T00:00:00+00:00"))
        )

        assertEquals(listOf("c", "a", "b"), mergeMangaPages(pages).map { it.id })
        assertEquals("one page keeps the server's order", listOf("a", "b"), mergeMangaPages(pages.take(1)).map { it.id })
    }

    // ───── Profile and public list ─────

    @Test
    fun `failed profile request only affects the account part`() = runTest {
        val viewModel = ProfileViewModel(fetchProfile = { Result.Error("offline") }).stopAfterTest()

        val state = viewModel.uiState.value
        assertTrue("settings, groups and logout stay", state.isLoggedIn)
        assertEquals(AccountSection.ERROR, state.accountSection)
        TokenManager.accessToken = null
        assertEquals(AccountSection.GUEST, viewModel.uiState.value.accountSection)
    }

    @Test
    fun `failed public list tab does not look empty`() {
        val failure: Result<MangaListResponse> = Result.Error("timeout")
        assertEquals("timeout", listTabState(failure) { it.data }.error)

        val loaded = listTabState(mangaPage("m1")) { it.data }
        assertEquals(listOf("m1"), loaded.items.map { it.id })
        assertNull(loaded.error)
    }

    // ───── Requests ─────

    @Test
    fun `lists and groups are read page by page`() = withApi({ request ->
        val url = request.requestUrl!!
        val offset = url.queryParameter("offset")!!.toInt()
        val ids = (1..5).map { "id-$it" }.drop(offset).take(2)
        val data = if (url.encodedPath.endsWith("group")) {
            ids.map { """{"id":"$it","type":"scanlation_group","attributes":{"name":"$it"}}""" }
        } else {
            ids.map { listJson(it) }
        }
        json("""{"result":"ok","data":$data,"limit":2,"offset":$offset,"total":5}""")
    }) {
        val all = (1..5).map { "id-$it" }
        assertEquals(all, (MangaRepository.getUserLists() as Result.Success).data.data.map { it.id })
        assertEquals(all, (MangaRepository.getFollowedLists() as Result.Success).data.map { it.id })
        assertEquals(all, (MangaRepository.getFollowedGroups() as Result.Success).data.map { it.id })
    }

    @Test
    fun `paging stops at an empty page`() =
        withApi({ json("""{"result":"ok","data":[],"limit":100,"offset":0,"total":300}""") }) { server ->
            assertTrue((MangaRepository.getFollowedLists() as Result.Success).data.isEmpty())
            assertEquals(1, server.requestCount)
        }

    @Test
    fun `removing a reading status sends an explicit null`() = withApi({ json("""{"result":"ok"}""") }) { server ->
        MangaRepository.setMangaStatus("m1", null)
        MangaRepository.setMangaStatus("m1", "reading")
        MangaRepository.updateMangaReadMarkersBatch("m1", readIds = listOf("c1"))

        assertEquals("""{"status":null}""", server.nextRequest().body.readUtf8())
        assertEquals("""{"status":"reading"}""", server.nextRequest().body.readUtf8())
        assertEquals("other requests leave nulls out", """{"chapterIdsRead":["c1"]}""", server.nextRequest().body.readUtf8())
    }

    @Test
    fun `lookup by ids asks for every rating in chunks of 100`() =
        withApi({ json("""{"result":"ok","data":[],"limit":100,"offset":0,"total":0}""") }) { server ->
            MangaRepository.getMangaByIds((1..250).map { "id-$it" })

            val urls = List(3) { server.nextRequest().requestUrl!! }
            assertEquals(listOf(100, 100, 50), urls.map { it.queryParameterValues("ids[]").size })
            urls.forEach {
                assertEquals(
                    listOf("safe", "suggestive", "erotica", "pornographic"), it.queryParameterValues("contentRating[]")
                )
            }
            assertEquals(3, server.requestCount)
        }

    // ───── MDList ─────

    private fun lists(vararg lists: MdListData): Result<MdListResponse> =
        Result.Success(MdListResponse("ok", lists.toList(), lists.size, 0, lists.size))

    @Test
    fun `late manga of the previous MDList are dropped`() = runTest {
        val slow = CompletableDeferred<Result<MangaListResponse>>()
        val viewModel = MdListViewModel(
            fetchLists = { lists() },
            fetchFollowedLists = { Result.Success(emptyList()) },
            fetchManga = { ids -> if ("a1" in ids) slow.await() else mangaPage("b1") }
        ).stopAfterTest()
        viewModel.selectList(mdList("A", 1, "a1"))
        viewModel.selectList(mdList("B", 1, "b1"))
        slow.complete(mangaPage("a1"))
        advanceUntilIdle()

        assertEquals(listOf("b1"), viewModel.uiState.value.listManga.map { it.id })
    }

    @Test
    fun `older answer does not replace newer MDLists`() = runTest {
        val slowOld = CompletableDeferred<Result<MdListResponse>>()
        var calls = 0
        val viewModel = MdListViewModel(
            fetchLists = { if (++calls == 1) slowOld.await() else lists(mdList("A", version = 2)) },
            fetchFollowedLists = { Result.Success(emptyList()) }
        ).stopAfterTest()
        viewModel.loadLists()
        slowOld.complete(lists(mdList("A", version = 1)))
        advanceUntilIdle()

        assertEquals(listOf(2), viewModel.uiState.value.lists.map { it.attributes.version })
    }

    @Test
    fun `two quick edits both name the current version`() = runTest {
        var serverVersion = 5
        val sent = mutableListOf<Int>()
        val firstSave = CompletableDeferred<Unit>()
        val viewModel = MdListViewModel(
            fetchLists = { lists(mdList("A", serverVersion, "a1")) },
            fetchFollowedLists = { Result.Success(emptyList()) },
            fetchList = { Result.Success(mdList("A", serverVersion, "a1")) },
            fetchManga = { mangaPage("a1") },
            saveList = { _, _, _, version ->
                sent += version
                if (sent.size == 1) firstSave.await()
                serverVersion = version + 1
                Result.Success(mdList("A", serverVersion))
            }
        ).stopAfterTest()
        viewModel.selectList(mdList("A", 3, "a1"))
        viewModel.updateList("A", "one", "private", version = 3)
        viewModel.updateList("A", "two", "private", version = 3)
        firstSave.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(5, 6), sent)
        val selected = viewModel.uiState.value.selectedList!!
        assertEquals(7, selected.attributes.version)
        assertEquals("an edit keeps the manga", listOf("a1"), selected.getMangaIds())
        assertFalse(viewModel.uiState.value.isMutating)
    }

    @Test
    fun `removal that finishes late leaves the newly opened MDList alone`() = runTest {
        val removed = CompletableDeferred<Result<Unit>>()
        val listA = mdList("A", 1, "shared")
        val listB = mdList("B", 1, "shared")
        var calls = 0
        val viewModel = MdListViewModel(
            fetchLists = { if (++calls == 1) lists(listA, listB) else awaitCancellation() },
            fetchFollowedLists = { Result.Success(emptyList()) },
            fetchManga = { mangaPage("shared") },
            removeManga = { _, _ -> removed.await() }
        ).stopAfterTest()
        viewModel.selectList(listA)
        viewModel.removeMangaFromSelectedList("shared")
        viewModel.selectList(listB)
        removed.complete(Result.Success(Unit))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf("shared"), state.listManga.map { it.id })
        assertEquals("reopening A must not show it again", listOf(0, 1), state.lists.map { it.getMangaCount() })
    }

    @Test
    fun `account view models can still be created by the default factory`() {
        // viewModel() instantiates these through their no-argument constructor.
        LibraryViewModel::class.java.getConstructor()
        MdListViewModel::class.java.getConstructor()
        ProfileViewModel::class.java.getConstructor()
    }

    // ───── Read markers ─────

    @Test
    fun `only temporary failures are worth another try`() {
        listOf(null, 429, 500, 503).forEach { assertTrue("$it", shouldRetryReadMarkers(it)) }
        listOf(200, 400, 401, 403, 404, 422).forEach { assertFalse("$it", shouldRetryReadMarkers(it)) }
    }

    @Test
    fun `chapter read offline is sent after a restart`() {
        val disk = InMemorySharedPreferences()
        PendingReadSync.loadState(disk)
        var online = false
        withApi({
            if (online) json("""{"result":"ok"}""")
            else MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
        }) { server ->
            assertTrue(MangaRepository.markChapterReadOnServer("m1", "c1") is Result.Error)
            server.nextRequest()
            assertFalse("still offline", MangaRepository.flushPendingReadMarkers())
            server.nextRequest()

            PendingReadSync.loadState(disk)
            online = true
            assertTrue(MangaRepository.flushPendingReadMarkers())
            val sent = server.nextRequest()
            assertEquals("/manga/m1/read", sent.path)
            assertEquals("""{"chapterIdsRead":["c1"]}""", sent.body.readUtf8())
            assertTrue(disk.all.isEmpty())
        }
    }

    @Test
    fun `newest mark of a chapter wins`() {
        var code = 503
        withApi({ json("""{"result":"ok"}""").setResponseCode(code) }) { server ->
            MangaRepository.updateMangaReadMarkersBatch("m1", readIds = listOf("c1", "c2"))
            MangaRepository.updateMangaReadMarkersBatch("m1", unreadIds = listOf("c1"))
            repeat(2) { server.nextRequest() }
            code = 200

            assertTrue(MangaRepository.flushPendingReadMarkers())
            assertEquals(
                """{"chapterIdsRead":["c2"],"chapterIdsUnread":["c1"]}""", server.nextRequest().body.readUtf8()
            )
        }
    }

    @Test
    fun `answer to an old mark does not settle a newer one`() {
        val old = PendingReadSync.record("m1", readIds = listOf("c1"), unreadIds = emptyList())
        PendingReadSync.record("m1", readIds = emptyList(), unreadIds = listOf("c1"))
        PendingReadSync.settle(old)

        assertEquals(listOf(false), PendingReadSync.snapshot().values.map { it.read })
    }

    @Test
    fun `refused marks are not kept`() = withApi({ MockResponse().setResponseCode(404) }) {
        assertTrue(MangaRepository.markChapterReadOnServer("m1", "gone") is Result.Error)
        assertTrue(PendingReadSync.snapshot().isEmpty())
    }

    @Test
    fun `server markers do not undo an unread mark that is still waiting`() = withApi({ request ->
        when {
            request.method == "POST" -> MockResponse().setResponseCode(503)
            request.path!!.startsWith("/manga/read") -> json("""{"result":"ok","data":{"m1":["c1","c2"]}}""")
            else -> json("""{"result":"ok","data":["c1","c2"]}""")
        }
    }) {
        MangaRepository.updateMangaReadMarkersBatch("m1", unreadIds = listOf("c1"))

        assertEquals(listOf("c2"), (MangaRepository.getMangaReadMarkers("m1") as Result.Success).data)
        assertEquals(
            mapOf("m1" to listOf("c2")), (MangaRepository.getBatchMangaReadMarkers(listOf("m1")) as Result.Success).data
        )
    }

    @Test
    fun `logging out forgets waiting marks and guests queue none`() = withApi({ MockResponse().setResponseCode(503) }) {
        val disk = InMemorySharedPreferences()
        PendingReadSync.loadState(disk)
        MangaRepository.markChapterReadOnServer("m1", "c1")
        assertEquals(setOf("c1"), PendingReadSync.snapshot().keys)

        TokenManager.clear()
        assertTrue(PendingReadSync.snapshot().isEmpty())
        assertTrue(disk.all.isEmpty())

        MangaRepository.markChapterReadOnServer("m1", "c2")
        assertTrue(PendingReadSync.snapshot().isEmpty())
    }

    // ───── New chapters ─────

    private fun chapter(
        id: String, number: String?, day: Int, pages: Int = 20, volume: String? = null, externalUrl: String? = null
    ): ChapterData {
        fun text(value: String?) = value?.let { "\"$it\"" } ?: "null"
        val date = "2026-12-%02dT10:00:00+00:00".format(day)
        return gson.fromJson(
            """{"id":"$id","attributes":{"chapter":${text(number)},"volume":${text(volume)},"pages":$pages,
                "publishAt":"$date","externalUrl":${text(externalUrl)}},"relationships":[]}""",
            ChapterData::class.java
        )
    }

    private fun noonOf(day: Int) = Instant.parse("2026-12-%02dT12:00:00Z".format(day)).toEpochMilli()

    @Test
    fun `new chapters are the ones published since the last check`() {
        // Chapter 99 is an old extra with the highest number; chapter 3 only got another translation.
        val feed = listOf(
            chapter("c3", "3", day = 1), chapter("c3-again", "3", day = 8), chapter("c99", "99", day = 1),
            chapter("c10", "10", day = 2), chapter("c12", "12", day = 9), chapter("c11", "11", day = 8)
        )

        assertEquals(listOf("c11", "c12"), findNewChapters(feed, "c10", "c12", lastCheckAt = null).map { it.id })
        assertEquals(
            "both markers are in another language",
            listOf("c11", "c12"), findNewChapters(feed, "en-1", "en-2", lastCheckAt = noonOf(5)).map { it.id }
        )
        assertEquals(
            "the newest chapter was deleted, nothing is new",
            emptyList<String>(), findNewChapters(feed, "gone", "c12", lastCheckAt = noonOf(20)).map { it.id }
        )
    }

    @Test
    fun `one upload per new chapter is picked and external ones are not downloaded`() {
        val feed = listOf(
            chapter("c1", "1", day = 1, volume = "1"),
            chapter("ext", "2", day = 9, pages = 0, externalUrl = "https://example.org"),
            chapter("pages", "2", day = 8),
            chapter("v2c1", "1", day = 8, volume = "2"),
            chapter("only-ext", "3", day = 9, externalUrl = "https://example.org"),
            chapter("empty", "4", day = 9, pages = 0)
        )

        val fresh = findNewChapters(feed, "c1", "ext", lastCheckAt = null)
        assertEquals(listOf("v2c1", "pages", "only-ext", "empty"), fresh.map { it.id })
        assertEquals(listOf("v2c1", "pages"), fresh.filter { it.isDownloadable() }.map { it.id })
    }

    @Test
    fun `notification names the new chapter and not the final one of the series`() {
        val updated = listOf(manga("a", last = "200"), manga("b", last = "50"), manga("c"), manga("d"))
        val newChapters = mapOf("a" to listOf(chapter("x", "11", day = 8), chapter("y", "12", day = 9)))

        assertEquals("Manga a (Ch.12), Manga b, Manga c...", updateSummary(updated, newChapters))
    }

    @Test
    fun `widget is refreshed after every successful update check`() = runBlocking {
        UpdateNotificationManager.loadState(InMemorySharedPreferences())
        UpdateNotificationManager.markAllAsRead()
        val shown = mutableListOf<Int>()
        suspend fun checkUpdates(result: Result<List<TrackedMangaItem>>) {
            UpdateNotificationManager.fetchAndHandle(
                fetch = { result },
                notify = {},
                autoDownload = {},
                refreshWidget = { shown += UpdateNotificationManager.unreadCountFlow.value }
            )?.join()
        }
        fun tracked(latest: String): Result<List<TrackedMangaItem>> {
            val updated = manga("widget-m", latest = latest)
            return Result.Success(listOf(TrackedMangaItem(updated, inLibrary = true, inMdList = false, mdListNames = emptyList())))
        }

        checkUpdates(tracked("c1"))
        checkUpdates(tracked("c2"))
        checkUpdates(Result.Error("offline"))

        assertEquals(listOf(0, 1), shown)
    }

    @Test
    fun `batch statistics reports error only when every chunk fails`() {
        val ids = (1..150).map { "stat-$it" }
        var callCount = 0
        withApi({
            callCount++
            MockResponse().setResponseCode(500)
        }) {
            val res = MangaRepository.getBatchMangaStatistics(ids)
            assertTrue(res is Result.Error)
            assertEquals(500, (res as Result.Error).code)
        }
        assertEquals(2, callCount)

        callCount = 0
        withApi({
            if (++callCount == 1) {
                MockResponse().setResponseCode(200)
                    .setBody("""{"result":"ok","statistics":{"stat-1":{"follows":42}}}""")
            } else {
                MockResponse().setResponseCode(500)
            }
        }) {
            val res = MangaRepository.getBatchMangaStatistics(ids)
            assertTrue(res is Result.Success)
            assertEquals(42, (res as Result.Success).data["stat-1"]?.follows)
        }
        assertEquals(2, callCount)
    }

    @Test
    fun `batch read markers reports error only when every chunk fails`() {
        val ids = (1..150).map { "rm-$it" }
        val prevToken = TokenManager.accessToken
        TokenManager.accessToken = "tok-batch-test"
        try {
            var callCount = 0
            withApi({
                callCount++
                MockResponse().setResponseCode(500)
            }) {
                val res = MangaRepository.getBatchMangaReadMarkers(ids)
                assertTrue(res is Result.Error)
                assertEquals(500, (res as Result.Error).code)
            }
            assertEquals(2, callCount)

            callCount = 0
            withApi({
                if (++callCount == 1) {
                    MockResponse().setResponseCode(200)
                        .setBody("""{"result":"ok","data":{"rm-1":["ch-1"]}}""")
                } else {
                    MockResponse().setResponseCode(500)
                }
            }) {
                val res = MangaRepository.getBatchMangaReadMarkers(ids)
                assertTrue(res is Result.Success)
                assertEquals(listOf("ch-1"), (res as Result.Success).data["rm-1"])
            }
            assertEquals(2, callCount)
        } finally {
            TokenManager.accessToken = prevToken
        }
    }
}
