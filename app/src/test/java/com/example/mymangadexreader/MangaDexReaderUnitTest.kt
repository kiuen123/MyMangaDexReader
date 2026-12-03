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
        assertTrue(json.contains("\"version\": 2"))
        assertTrue(json.contains("\"historyEntries\""))
        val res = BackupManager.importFromJson(json)
        assertTrue(res.isSuccess)
    }

    @Test
    fun backupManager_importsLegacyVersion1Backup() {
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
    fun followAndRatingEndpoints_sendExpectedHttpRequests() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"result":"ok"}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"result":"ok"}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"result":"ok"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","ratings":{"m1":{"rating":9}}}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            assertTrue(api.followManga("m1").isSuccessful)
            assertEquals("POST", server.takeRequest().method)

            assertTrue(api.unfollowManga("m1").isSuccessful)
            assertEquals("DELETE", server.takeRequest().method)

            assertTrue(
                api.setMangaRating("m1", com.example.mymangadexreader.data.model.RatingRequest(9)).isSuccessful
            )
            val rateReq = server.takeRequest()
            assertEquals("POST", rateReq.method)
            assertTrue(rateReq.body.readUtf8().contains("\"rating\":9"))

            val ratingsResp = api.getUserRatings(listOf("m1"))
            assertTrue(ratingsResp.isSuccessful)
            assertEquals(9, ratingsResp.body()?.ratings?.get("m1")?.rating)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun discoverManga_sendsAuthorOrArtistParam() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":[],"limit":20,"offset":0,"total":0}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val resp = api.discoverManga(authorOrArtist = "author-uuid-1")
            assertTrue(resp.isSuccessful)
            val path = server.takeRequest().path ?: ""
            assertTrue(path.contains("authorOrArtist=author-uuid-1"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun readingStatsManager_computesStreaksGenresAnd7DaysCorrectly() {
        val today = java.time.LocalDate.of(2026, 12, 3)
        val sessions = listOf(
            com.example.mymangadexreader.data.local.ReadingStatsSessionEntity(
                mangaId = "m1",
                mangaTitle = "One Piece",
                chapterId = "c1",
                durationSeconds = 300,
                dateKey = "2026-12-03",
                tagsJson = """["Action","Adventure"]"""
            ),
            com.example.mymangadexreader.data.local.ReadingStatsSessionEntity(
                mangaId = "m1",
                mangaTitle = "One Piece",
                chapterId = "c2",
                durationSeconds = 180,
                dateKey = "2026-12-02",
                tagsJson = """["Action"]"""
            ),
            com.example.mymangadexreader.data.local.ReadingStatsSessionEntity(
                mangaId = "m2",
                mangaTitle = "Monster",
                chapterId = "c3",
                durationSeconds = 120,
                dateKey = "2026-11-30",
                tagsJson = """["Mystery"]"""
            )
        )

        val summary = com.example.mymangadexreader.data.ReadingStatsManager.computeSummary(sessions, today)
        assertEquals(600L, summary.totalSeconds)
        assertEquals(3, summary.totalSessions)
        assertEquals(2, summary.currentStreakDays)
        assertEquals(2, summary.longestStreakDays)
        assertEquals("Action", summary.topGenres.first().first)
        assertEquals(2, summary.topGenres.first().second)
        assertEquals(7, summary.last7DaysMinutes.size)
        assertEquals(5, summary.last7DaysMinutes.last().second) // 300s = 5 mins on 2026-12-03
    }

    @Test
    fun aggregateGapDetector_detectsMissingChaptersAndHandlesEmptyArray() {
        val objJson = com.google.gson.JsonParser.parseString(
            """
            {
              "1": {
                "volume": "1",
                "count": 3,
                "chapters": {
                  "1": {"chapter": "1", "id": "c1", "count": 1},
                  "2": {"chapter": "2", "id": "c2", "count": 1},
                  "4": {"chapter": "4", "id": "c4", "count": 1}
                }
              },
              "2": {
                "volume": "2",
                "count": 1,
                "chapters": {
                  "6": {"chapter": "6", "id": "c6", "count": 1}
                }
              }
            }
            """.trimIndent()
        )
        val missing = com.example.mymangadexreader.data.model.AggregateGapDetector
            .findMissingChapterNumbers(objJson)
        assertEquals(listOf(3, 5), missing)

        val emptyArrayJson = com.google.gson.JsonParser.parseString("[]")
        assertTrue(
            com.example.mymangadexreader.data.model.AggregateGapDetector
                .findMissingChapterNumbers(emptyArrayJson).isEmpty()
        )
    }

    @Test
    fun mdListLinkParser_extractsUuidFromUrlOrRawId() {
        val uuid = "a1b2c3d4-e5f6-7890-abcd-ef1234567890"
        assertEquals(uuid, com.example.mymangadexreader.ui.screens.MdListLinkParser.extractListId(uuid))
        assertEquals(
            uuid,
            com.example.mymangadexreader.ui.screens.MdListLinkParser
                .extractListId("https://mangadex.org/list/$uuid/my-favorites?tab=feed")
        )
        assertEquals(null, com.example.mymangadexreader.ui.screens.MdListLinkParser.extractListId("not-a-uuid"))
    }

    @Test
    fun newMangaDexEndpoints_parseAndSendExpectedRequests() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":{"id":"m-rand","type":"manga","attributes":{"title":{"en":"Random"},"status":"ongoing","contentRating":"safe","tags":[],"year":2024,"state":"published","lastChapter":null,"availableTranslatedLanguages":["en"]},"relationships":[]}}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":["ch-1","ch-2"]}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":[{"id":"cov-1","type":"cover_art","attributes":{"volume":"1","fileName":"v1.jpg"}}],"limit":100,"offset":0,"total":1}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":{"id":"grp-1","type":"scanlation_group","attributes":{"name":"Test Scans","verified":true}}}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","volumes":[]}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val randResp = api.getRandomManga()
            assertTrue(randResp.isSuccessful)
            assertEquals("m-rand", randResp.body()?.data?.id)
            assertTrue((server.takeRequest().path ?: "").startsWith("/manga/random"))

            val readResp = api.getMangaReadMarkers("m-rand")
            assertTrue(readResp.isSuccessful)
            assertEquals(listOf("ch-1", "ch-2"), readResp.body()?.data)
            assertEquals("/manga/m-rand/read", server.takeRequest().path)

            val coverResp = api.getMangaCovers(listOf("m-rand"))
            assertTrue(coverResp.isSuccessful)
            assertEquals("v1.jpg", coverResp.body()?.data?.first()?.attributes?.fileName)
            assertTrue((server.takeRequest().path ?: "").contains("manga%5B%5D=m-rand") || (server.lastPathOrSkip()))

            val groupResp = api.getScanlationGroup("grp-1")
            assertTrue(groupResp.isSuccessful)
            assertEquals("Test Scans", groupResp.body()?.data?.attributes?.name)
            assertEquals("/group/grp-1", server.takeRequest().path)

            val aggResp = api.getMangaAggregate("m-rand", listOf("vi"))
            assertTrue(aggResp.isSuccessful)
            assertTrue(
                com.example.mymangadexreader.data.model.AggregateGapDetector
                    .findMissingChapterNumbers(aggResp.body()?.volumes).isEmpty()
            )
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun batchReadMarkersParser_parsesGroupedObjectAndHandlesEmptyArray() {
        val groupedJson = com.google.gson.JsonParser.parseString(
            """{"manga-1":["ch-a","ch-b"],"manga-2":[]}"""
        )
        val parsed = com.example.mymangadexreader.data.model.BatchReadMarkersParser.parseGrouped(groupedJson)
        assertEquals(2, parsed.size)
        assertEquals(listOf("ch-a", "ch-b"), parsed["manga-1"])
        assertEquals(emptyList<String>(), parsed["manga-2"])

        val emptyArrayJson = com.google.gson.JsonParser.parseString("[]")
        assertTrue(
            com.example.mymangadexreader.data.model.BatchReadMarkersParser.parseGrouped(emptyArrayJson).isEmpty()
        )
    }

    @Test
    fun authorAndReportModels_extractLocalizedFieldsCorrectly() {
        val gson = com.google.gson.Gson()
        val authorResp = gson.fromJson(
            """{"result":"ok","data":{"id":"auth-1","type":"author","attributes":{"name":"Oda Eiichiro","biography":{"en":"Japanese manga artist."},"twitter":"Eiichiro_Staff"}}}""",
            com.example.mymangadexreader.data.model.AuthorSingleResponse::class.java
        )
        assertEquals("Oda Eiichiro", authorResp.data.attributes.name)
        assertEquals("Japanese manga artist.", authorResp.data.attributes.getBiographyText())
        assertEquals("Eiichiro_Staff", authorResp.data.attributes.twitter)

        val reasonResp = gson.fromJson(
            """{"result":"ok","data":[{"id":"reason-1","type":"report_reason","attributes":{"reason":{"en":"Missing pages"},"detailsRequired":true}}]}""",
            com.example.mymangadexreader.data.model.ReportReasonListResponse::class.java
        )
        assertEquals(1, reasonResp.data.size)
        assertEquals("Missing pages", reasonResp.data.first().attributes.getReasonText())
        assertTrue(reasonResp.data.first().attributes.detailsRequired)
    }

    @Test
    fun finalBatchMangaDexEndpoints_parseStatsFollowsSearchAndReports() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","statistics":{"m-1":{"rating":{"average":8.75,"bayesian":8.82},"follows":12345,"comments":{"threadId":98765,"repliesCount":42}}}}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":[{"id":"auth-1","type":"author","attributes":{"name":"Inoue Takehiko","biography":{"en":"Creator of Slam Dunk"}}}],"limit":20,"offset":0,"total":1}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok","data":[{"id":"grp-1","type":"scanlation_group","attributes":{"name":"Binktopia","verified":false}}],"limit":20,"offset":0,"total":1}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok"}""")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"result":"ok"}""")
        )
        server.start()
        try {
            val api = Retrofit.Builder()
                .baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(MangaDexApiService::class.java)

            val statsResp = api.getBatchMangaStatistics(listOf("m-1"))
            assertTrue(statsResp.isSuccessful)
            val stats = statsResp.body()?.statistics?.get("m-1")
            assertEquals(12345, stats?.follows)
            assertEquals(98765, stats?.comments?.threadId)
            assertEquals(42, stats?.comments?.repliesCount)
            assertTrue((server.takeRequest().path ?: "").startsWith("/statistics/manga"))

            val authorSearchResp = api.searchAuthors(name = "Inoue")
            assertTrue(authorSearchResp.isSuccessful)
            assertEquals("Inoue Takehiko", authorSearchResp.body()?.data?.first()?.attributes?.name)
            assertTrue((server.takeRequest().path ?: "").startsWith("/author"))

            val groupSearchResp = api.searchGroups(name = "Bink")
            assertTrue(groupSearchResp.isSuccessful)
            assertEquals("Binktopia", groupSearchResp.body()?.data?.first()?.attributes?.name)
            assertTrue((server.takeRequest().path ?: "").startsWith("/group"))

            val followListResp = api.followList("list-uuid-1")
            assertTrue(followListResp.isSuccessful)
            val followReq = server.takeRequest()
            assertEquals("POST", followReq.method)
            assertEquals("/list/list-uuid-1/follow", followReq.path)

            val reportResp = api.submitReport(
                com.example.mymangadexreader.data.model.CreateReportRequest(
                    category = "chapter",
                    reason = "reason-1",
                    objectId = "ch-1",
                    details = "Page 3 failed to load"
                )
            )
            assertTrue(reportResp.isSuccessful)
            val reportReq = server.takeRequest()
            assertEquals("POST", reportReq.method)
            assertEquals("/report", reportReq.path)
            assertTrue(reportReq.body.readUtf8().contains("Page 3 failed to load"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appUpdateManager_comparesSemanticVersionsCorrectly() {
        val mgr = com.example.mymangadexreader.data.AppUpdateManager
        assertTrue(mgr.isNewerVersion("v0.0.8", "0.0.7"))
        assertTrue(mgr.isNewerVersion("v0.1.0", "0.0.7"))
        assertTrue(mgr.isNewerVersion("1.0.0", "0.9.9"))
        assertTrue(!mgr.isNewerVersion("v0.0.7", "0.0.7"))
        assertTrue(!mgr.isNewerVersion("v0.0.6", "0.0.7"))
        assertTrue(mgr.isNewerVersion("v0.0.8", "0.0.8-beta"))
        assertTrue(!mgr.isNewerVersion("v0.0.8-beta", "0.0.8"))
    }

    @Test
    fun appUpdateManager_parsesGitHubReleaseJsonAndPrefersSignedApk() {
        val mgr = com.example.mymangadexreader.data.AppUpdateManager
        val json = """
            {
              "tag_name": "v0.0.8",
              "name": "MyMangaDexReader v0.0.8",
              "body": "- Auto update feature",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/kiuen123/MyMangaDexReader/releases/tag/v0.0.8",
              "assets": [
                {
                  "name": "app-release-unsigned.apk",
                  "size": 1000,
                  "browser_download_url": "https://example.com/unsigned.apk"
                },
                {
                  "name": "MyMangaDexReader-v0.0.8.apk",
                  "size": 24720128,
                  "browser_download_url": "https://example.com/MyMangaDexReader-v0.0.8.apk"
                }
              ]
            }
        """.trimIndent()
        val info = mgr.parseReleaseJson(json)
        assertEquals("v0.0.8", info?.tagName)
        assertEquals("0.0.8", info?.versionName)
        assertEquals("MyMangaDexReader-v0.0.8.apk", info?.apkFileName)
        assertEquals(24720128L, info?.apkSizeBytes)
        assertEquals("https://example.com/MyMangaDexReader-v0.0.8.apk", info?.apkDownloadUrl)

        val draftJson = json.replace("\"draft\": false", "\"draft\": true")
        assertEquals(null, mgr.parseReleaseJson(draftJson))
    }

    @Test
    fun appUpdateManager_checkForUpdateDetectsNewerAndUpToDateReleases() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"tag_name":"v0.0.8","name":"v0.0.8","body":"New release","draft":false,"prerelease":false,"assets":[{"name":"MyMangaDexReader-v0.0.8.apk","size":1234,"browser_download_url":"https://example.com/v0.0.8.apk"}]}"""
            )
        )
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"tag_name":"v0.0.7","name":"v0.0.7","body":"Current","draft":false,"prerelease":false,"assets":[{"name":"MyMangaDexReader-v0.0.7.apk","size":1234,"browser_download_url":"https://example.com/v0.0.7.apk"}]}"""
            )
        )
        server.start()
        try {
            val url = server.url("/repos/kiuen123/MyMangaDexReader/releases/latest").toString()
            val newerRes = com.example.mymangadexreader.data.AppUpdateManager.checkForUpdate(
                forceManual = true,
                releaseUrl = url,
                currentVersion = "0.0.7"
            )
            assertTrue(newerRes is com.example.mymangadexreader.data.AppUpdateCheckResult.UpdateAvailable)
            assertEquals(
                "0.0.8",
                (newerRes as com.example.mymangadexreader.data.AppUpdateCheckResult.UpdateAvailable).release.versionName
            )

            val upToDateRes = com.example.mymangadexreader.data.AppUpdateManager.checkForUpdate(
                forceManual = true,
                releaseUrl = url,
                currentVersion = "0.0.7"
            )
            assertTrue(upToDateRes is com.example.mymangadexreader.data.AppUpdateCheckResult.UpToDate)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appUpdateManager_fallsBackToGitHubWebOnHttp403AndDetectsUpdate() = runBlocking {
        val server = MockWebServer()
        // 1. Primary GitHub REST API returns 403 rate limit
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("X-RateLimit-Remaining", "0")
                .setBody("""{"message":"API rate limit exceeded"}""")
        )
        // 2. Fallback /releases/latest returns 302 redirect to /releases/tag/v0.0.9
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/kiuen123/MyMangaDexReader/releases/tag/v0.0.9")
        )
        // 3. Fallback /releases/expanded_assets/v0.0.9 returns HTML with unsigned & signed APKs
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    <ul>
                      <li><a href="/kiuen123/MyMangaDexReader/releases/download/v0.0.9/app-release-unsigned.apk">app-release-unsigned.apk</a><span>20.0 MB</span></li>
                      <li><a href="/kiuen123/MyMangaDexReader/releases/download/v0.0.9/MyMangaDexReader-v0.0.9.apk">MyMangaDexReader-v0.0.9.apk</a><span>23.6 MB</span></li>
                    </ul>
                    """.trimIndent()
                )
        )
        // 4. Fallback /releases.atom provides release title and changelog
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    <feed>
                      <entry>
                        <id>tag:github.com,2008:Repository/1/v0.0.9</id>
                        <link rel="alternate" href="https://github.com/kiuen123/MyMangaDexReader/releases/tag/v0.0.9"/>
                        <title>MyMangaDexReader v0.0.9</title>
                        <content type="html">&lt;ul&gt;&lt;li&gt;Fix 403 update check&lt;/li&gt;&lt;/ul&gt;</content>
                      </entry>
                    </feed>
                    """.trimIndent()
                )
        )
        server.start()
        try {
            val apiUrl = server.url("/repos/kiuen123/MyMangaDexReader/releases/latest").toString()
            val webBaseUrl = server.url("/kiuen123/MyMangaDexReader").toString()
            val result = com.example.mymangadexreader.data.AppUpdateManager.checkForUpdate(
                forceManual = true,
                releaseUrl = apiUrl,
                currentVersion = "0.0.8",
                webFallbackBaseUrl = webBaseUrl
            )
            assertTrue(result is com.example.mymangadexreader.data.AppUpdateCheckResult.UpdateAvailable)
            val release = (result as com.example.mymangadexreader.data.AppUpdateCheckResult.UpdateAvailable).release
            assertEquals("v0.0.9", release.tagName)
            assertEquals("0.0.9", release.versionName)
            assertEquals("MyMangaDexReader-v0.0.9.apk", release.apkFileName)
            assertTrue(release.apkDownloadUrl.endsWith("/kiuen123/MyMangaDexReader/releases/download/v0.0.9/MyMangaDexReader-v0.0.9.apk"))
            assertTrue(release.apkSizeBytes > 23_000_000L)
            assertEquals("MyMangaDexReader v0.0.9", release.releaseName)
            assertTrue(release.releaseNotes.contains("Fix 403 update check"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appUpdateManager_fallsBackToGitHubWebOnHttp403AndDetectsUpToDate() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("X-RateLimit-Remaining", "0")
                .setBody("""{"message":"API rate limit exceeded"}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", "/kiuen123/MyMangaDexReader/releases/tag/v0.0.8")
        )
        server.start()
        try {
            val apiUrl = server.url("/repos/kiuen123/MyMangaDexReader/releases/latest").toString()
            val webBaseUrl = server.url("/kiuen123/MyMangaDexReader").toString()
            val result = com.example.mymangadexreader.data.AppUpdateManager.checkForUpdate(
                forceManual = true,
                releaseUrl = apiUrl,
                currentVersion = "0.0.8",
                webFallbackBaseUrl = webBaseUrl
            )
            assertTrue(result is com.example.mymangadexreader.data.AppUpdateCheckResult.UpToDate)
            assertEquals(2, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appUpdateManager_returnsRateLimitErrorWhen403AndNoFallback() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(403)
                .addHeader("X-RateLimit-Remaining", "0")
                .setBody("""{"message":"API rate limit exceeded"}""")
        )
        server.start()
        try {
            val apiUrl = server.url("/repos/kiuen123/MyMangaDexReader/releases/latest").toString()
            val result = com.example.mymangadexreader.data.AppUpdateManager.checkForUpdate(
                forceManual = true,
                releaseUrl = apiUrl,
                currentVersion = "0.0.8",
                webFallbackBaseUrl = null
            )
            assertTrue(result is com.example.mymangadexreader.data.AppUpdateCheckResult.Error)
            val msg = (result as com.example.mymangadexreader.data.AppUpdateCheckResult.Error).message
            assertTrue(msg.contains("403"))
        } finally {
            server.shutdown()
        }
    }
}

private fun MockWebServer.lastPathOrSkip(): Boolean {
    return try {
        val req = takeRequest()
        req.path?.contains("cover") == true
    } catch (_: Exception) {
        false
    }
}
