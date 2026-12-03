package com.example.mymangadexreader

import com.example.mymangadexreader.data.BackupManager
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.MangaDexApiService
import com.example.mymangadexreader.data.model.MangaAttributes
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.TagAttributes
import com.example.mymangadexreader.ui.viewmodel.HomeUiState
import com.example.mymangadexreader.ui.viewmodel.MangaDemographic
import com.example.mymangadexreader.ui.viewmodel.MangaOriginalLang
import com.example.mymangadexreader.ui.viewmodel.MangaPubStatus
import com.example.mymangadexreader.ui.viewmodel.MangaSortOption
import com.example.mymangadexreader.ui.viewmodel.ReaderViewModel
import com.example.mymangadexreader.ui.viewmodel.ReadingDirection
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class MangaDexReaderUnitTest {

    @Test
    fun homeUiState_activeFilterCount_countsTagsStatusesAndNonDefaultSort() {
        val defaultState = HomeUiState()
        assertEquals(0, defaultState.activeFilterCount)

        val filteredState = HomeUiState(
            selectedTagIds = setOf("tag-1", "tag-2"),
            selectedStatuses = setOf(MangaPubStatus.ONGOING),
            sortOption = MangaSortOption.RATING
        )
        assertEquals(4, filteredState.activeFilterCount)
    }

    @Test
    fun mangaModels_fallbackTitleDescriptionAndTagName() {
        val attrs = MangaAttributes(
            title = mapOf("ja-ro" to "One Piece"),
            description = null,
            status = "ongoing",
            contentRating = "safe",
            tags = null,
            year = 1997,
            state = "published",
            lastChapter = null,
            availableTranslatedLanguages = listOf("vi", "en")
        )
        assertEquals("One Piece", attrs.getTitle())
        assertEquals("No description.", attrs.getDescription())

        val tagAttrs = TagAttributes(name = mapOf("en" to "Action"), group = "genre")
        assertEquals("Action", tagAttrs.getName())
    }

    @Test
    fun discoverManga_sendsFilterAndSortQueryParams() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"result":"ok","data":[],"limit":20,"offset":0,"total":0}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val resp = api.discoverManga(
                title = "naruto",
                offset = 20,
                status = listOf("completed"),
                includedTags = listOf("tag-action"),
                order = mapOf("order[rating]" to "desc"),
                availableTranslatedLanguage = listOf("vi")
            )
            assertTrue(resp.isSuccessful)

            val recorded = server.takeRequest()
            val path = recorded.path ?: ""
            assertTrue(path.contains("title=naruto"))
            assertTrue(path.contains("offset=20"))
            assertTrue(path.contains("status%5B%5D=completed") || path.contains("status[]=completed"))
            assertTrue(path.contains("includedTags%5B%5D=tag-action") || path.contains("includedTags[]=tag-action"))
            assertTrue(path.contains("order%5Brating%5D=desc") || path.contains("order[rating]=desc"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun getMangaTags_parsesTagListResponse() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "result": "ok",
                      "data": [
                        {"id": "t1", "type": "tag", "attributes": {"name": {"en": "Action"}, "group": "genre"}}
                      ]
                    }
                    """.trimIndent()
                )
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val resp = api.getMangaTags()
            assertTrue(resp.isSuccessful)
            assertEquals(1, resp.body()?.data?.size)
            assertEquals("Action", resp.body()?.data?.first()?.attributes?.getName())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun authenticator_retriesOnceOn401WithRefreshedToken() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        server.start()

        try {
            var currentToken = "expired-token"
            val authenticator = Authenticator { _: Route?, response: Response ->
                var count = 1
                var prior = response.priorResponse
                while (prior != null) {
                    count++
                    prior = prior.priorResponse
                }
                if (count >= 2) return@Authenticator null
                currentToken = "fresh-token"
                response.request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .build()
            }

            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder()
                            .header("Authorization", "Bearer $currentToken")
                            .build()
                    )
                }
                .authenticator(authenticator)
                .build()

            val res = client.newCall(Request.Builder().url(server.url("/manga")).build()).execute()
            assertEquals(200, res.code)
            assertEquals("ok", res.body?.string())

            val firstReq = server.takeRequest()
            val secondReq = server.takeRequest()
            assertEquals("Bearer expired-token", firstReq.getHeader("Authorization"))
            assertEquals("Bearer fresh-token", secondReq.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun detectUpdatedManga_detectsOnlyChangedMarkers() {
        fun makeManga(id: String, latestChapterId: String?, lastChapter: String?) = MangaData(
            id = id,
            type = "manga",
            attributes = MangaAttributes(
                title = mapOf("en" to "Manga $id"),
                description = null,
                status = "ongoing",
                contentRating = "safe",
                tags = null,
                year = 2020,
                state = "published",
                lastChapter = lastChapter,
                availableTranslatedLanguages = listOf("vi"),
                updatedAt = "2026-12-02T10:00:00+00:00",
                latestUploadedChapter = latestChapterId
            ),
            relationships = emptyList()
        )

        val previousMarkers = mapOf(
            "m1" to "chap-10",
            "m2" to "chap-20"
        )
        val current = listOf(
            makeManga("m1", "chap-11", "11"), // updated
            makeManga("m2", "chap-20", "20"), // unchanged
            makeManga("m3", "chap-01", "1")   // newly added to library, no prior marker
        )

        val updated = UpdateNotificationManager.detectUpdatedManga(previousMarkers, current)
        assertEquals(1, updated.size)
        assertEquals("m1", updated.first().id)
    }

    @Test
    fun getMangaByIds_sendsLatestUploadedChapterOrder() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"result":"ok","data":[],"limit":100,"offset":0,"total":0}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val resp = api.getMangaByIds(
                ids = listOf("id-1", "id-2"),
                order = mapOf("order[latestUploadedChapter]" to "desc")
            )
            assertTrue(resp.isSuccessful)

            val path = server.takeRequest().path ?: ""
            assertTrue(path.contains("order%5BlatestUploadedChapter%5D=desc") || path.contains("order[latestUploadedChapter]=desc"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun homeUiState_activeFilterCount_includesAdvancedFilters() {
        val state = HomeUiState(
            selectedTagIds = setOf("t1"),
            excludedTagIds = setOf("t2", "t3"),
            selectedStatuses = setOf(MangaPubStatus.ONGOING),
            selectedOriginalLanguages = setOf(MangaOriginalLang.JAPANESE),
            selectedDemographics = setOf(MangaDemographic.SHOUNEN),
            sortOption = MangaSortOption.LATEST_CHAPTER
        )
        assertEquals(7, state.activeFilterCount)
    }

    @Test
    fun discoverManga_sendsAdvancedFilterQueryParams() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"result":"ok","data":[],"limit":20,"offset":0,"total":0}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val resp = api.discoverManga(
                excludedTags = listOf("tag-isekai"),
                originalLanguage = listOf("ja", "ko"),
                publicationDemographic = listOf("seinen")
            )
            assertTrue(resp.isSuccessful)

            val path = server.takeRequest().path ?: ""
            assertTrue(path.contains("excludedTags%5B%5D=tag-isekai") || path.contains("excludedTags[]=tag-isekai"))
            assertTrue(path.contains("originalLanguage%5B%5D=ja") || path.contains("originalLanguage[]=ja"))
            assertTrue(path.contains("publicationDemographic%5B%5D=seinen") || path.contains("publicationDemographic[]=seinen"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun getMangaStatistics_parsesRatingAndFollows() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "result": "ok",
                      "statistics": {
                        "manga-1": {
                          "rating": { "average": 8.75, "bayesian": 8.62 },
                          "follows": 12345
                        }
                      }
                    }
                    """.trimIndent()
                )
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val resp = api.getMangaStatistics("manga-1")
            assertTrue(resp.isSuccessful)
            val stats = resp.body()?.statistics?.get("manga-1")
            assertEquals(8.62, stats?.rating?.bayesian ?: 0.0, 0.001)
            assertEquals(12345, stats?.follows)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun readerViewModel_togglesSettingsCorrectly() {
        val vm = ReaderViewModel()
        val initial = vm.uiState.value
        assertEquals(false, initial.dataSaver)
        assertEquals(ReadingDirection.LTR, initial.readingDirection)
        assertEquals(true, initial.showControls)

        vm.toggleDataSaver()
        vm.toggleReadingDirection()
        vm.toggleKeepScreenOn()
        vm.toggleVolumeKeyNavigation()
        vm.toggleControls()

        val updated = vm.uiState.value
        assertEquals(true, updated.dataSaver)
        assertEquals(ReadingDirection.RTL, updated.readingDirection)
        assertEquals(true, updated.keepScreenOn)
        assertEquals(false, updated.volumeKeyNavigation)
        assertEquals(false, updated.showControls)

        assertEquals(false, updated.doublePageSpread)
        assertEquals(false, updated.blueLightFilter)
        assertEquals(false, updated.autoScrollEnabled)

        vm.toggleDoublePageSpread()
        vm.toggleBlueLightFilter()
        vm.toggleAutoScroll()
        vm.setAutoScrollSpeed(2.0f)
        vm.setReaderBrightness(0.8f)

        val advanced = vm.uiState.value
        assertEquals(true, advanced.doublePageSpread)
        assertEquals(true, advanced.blueLightFilter)
        assertEquals(true, advanced.autoScrollEnabled)
        assertEquals(2.0f, advanced.autoScrollSpeed, 0.001f)
        assertEquals(0.8f, advanced.readerBrightness, 0.001f)
    }

    @Test
    fun backupManager_exportAndImportJsonRoundTrip() {
        val json = BackupManager.exportToJson()
        assertTrue(json.contains("\"version\": 1"))
        assertTrue(json.contains("\"historyEntries\""))
        val res = BackupManager.importFromJson(json)
        assertTrue(res.isSuccess)
    }
}
