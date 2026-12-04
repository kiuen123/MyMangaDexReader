package com.example.mymangadexreader

import com.example.mymangadexreader.data.secret.NhentaiApiService
import com.example.mymangadexreader.data.secret.NhentaiCommentRequest
import com.example.mymangadexreader.data.secret.NhentaiFlagCommentRequest
import com.example.mymangadexreader.data.secret.NhentaiGalleryDto
import com.example.mymangadexreader.data.secret.NhentaiImageDto
import com.example.mymangadexreader.data.secret.NhentaiImageUrlResolver
import com.example.mymangadexreader.data.secret.NhentaiImagesDto
import com.example.mymangadexreader.data.secret.NhentaiLanguageFilter
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiTagDto
import com.example.mymangadexreader.data.secret.NhentaiTitleDto
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.secret.SecretPasswordHasher
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class NhentaiSecretModeTest {

    @Test
    fun passwordHasher_usesUniqueSaltAndVerifiesCorrectly() {
        val (salt1, hash1) = SecretPasswordHasher.hashPassword("mySecret123")
        val (salt2, hash2) = SecretPasswordHasher.hashPassword("mySecret123")

        assertNotEquals(salt1, salt2)
        assertNotEquals(hash1, hash2)
        assertTrue(SecretPasswordHasher.verifyPassword("mySecret123", salt1, hash1))
        assertTrue(SecretPasswordHasher.verifyPassword("mySecret123", salt2, hash2))
        assertFalse(SecretPasswordHasher.verifyPassword("wrongPassword", salt1, hash1))
        assertFalse(SecretPasswordHasher.verifyPassword("mySecret123", "invalid_salt", hash1))
    }

    @Test
    fun sanitizeTokenInput_stripsBearerAndKeyPrefixes() {
        assertEquals("nhk_abc123", SecretAuthManager.sanitizeTokenInput("  nhk_abc123  "))
        assertEquals("nhk_abc123", SecretAuthManager.sanitizeTokenInput("Bearer nhk_abc123"))
        assertEquals("nhk_abc123", SecretAuthManager.sanitizeTokenInput("Key nhk_abc123"))
        assertTrue(SecretAuthManager.isStaticApiKey("nhk_abc123"))
        assertFalse(SecretAuthManager.isStaticApiKey("eyJhbGciOiJIUzI1NiJ9"))
    }

    @Test
    fun secretModeManager_startsLockedAndLockResetsState() {
        SecretModeManager.lock(null)
        assertFalse(SecretModeManager.isUnlocked)
        assertFalse(SecretModeManager.isUnlockedFlow.value)
    }

    @Test
    fun nhentaiImageResolver_supportsLegacyTypesAndV2Paths() {
        val jpg = NhentaiImageDto(t = "j", w = 1280, h = 1800)
        val png = NhentaiImageDto(t = "p", w = 1280, h = 1800)
        val webp = NhentaiImageDto(t = "w", w = 1280, h = 1800)
        val gif = NhentaiImageDto(t = "g", w = 1280, h = 1800)
        val directPath = NhentaiImageDto(path = "galleries/999/1.webp")
        val fullUrl = NhentaiImageDto(url = "https://i2.nhentai.net/galleries/555/2.jpg")

        assertEquals(
            "https://i.nhentai.net/galleries/12345/1.jpg",
            NhentaiImageUrlResolver.resolvePageUrl(jpg, "12345", 1)
        )
        assertEquals(
            "https://i.nhentai.net/galleries/12345/2.png",
            NhentaiImageUrlResolver.resolvePageUrl(png, "12345", 2)
        )
        assertEquals(
            "https://i.nhentai.net/galleries/12345/3.webp",
            NhentaiImageUrlResolver.resolvePageUrl(webp, "12345", 3)
        )
        assertEquals(
            "https://i.nhentai.net/galleries/12345/4.gif",
            NhentaiImageUrlResolver.resolvePageUrl(gif, "12345", 4)
        )
        assertEquals(
            "https://i.nhentai.net/galleries/999/1.webp",
            NhentaiImageUrlResolver.resolvePageUrl(directPath, null, 1)
        )
        assertEquals(
            "https://i2.nhentai.net/galleries/555/2.jpg",
            NhentaiImageUrlResolver.resolvePageUrl(fullUrl, null, 2)
        )
        assertEquals(
            "https://t.nhentai.net/galleries/12345/cover.jpg",
            NhentaiImageUrlResolver.resolveThumbnailUrl(jpg, "12345", "cover")
        )
    }

    @Test
    fun galleryDto_mapsSummaryPagesAndPrimaryLanguage() {
        val dto = NhentaiGalleryDto(
            id = 177013L,
            mediaId = "987560",
            title = NhentaiTitleDto(english = "Full Title", japanese = "JP", pretty = "Pretty Title"),
            images = NhentaiImagesDto(
                pages = listOf(NhentaiImageDto(t = "j"), NhentaiImageDto(t = "p")),
                cover = NhentaiImageDto(t = "j")
            ),
            tags = listOf(
                NhentaiTagDto(id = 1, type = "language", name = "translated"),
                NhentaiTagDto(id = 2, type = "language", name = "english")
            ),
            numPages = 2,
            numFavorites = 5000
        )

        assertEquals("Pretty Title", dto.displayTitle())
        assertEquals("https://t.nhentai.net/galleries/987560/cover.jpg", dto.coverUrl())
        assertEquals(
            listOf(
                "https://i.nhentai.net/galleries/987560/1.jpg",
                "https://i.nhentai.net/galleries/987560/2.png"
            ),
            dto.pageUrls()
        )
        assertEquals("english", dto.primaryLanguage())
        assertEquals(177013L, dto.toSummary().id)
    }

    @Test
    fun galleryDto_parsesRealV2ListAndDetailPayloads() {
        val listJson = """
            {
              "id": 702514,
              "media_id": "4373825",
              "english_title": "[Aynes] Did nobody teach skirk sex ed?",
              "japanese_title": null,
              "thumbnail": "galleries/4373825/thumb.webp",
              "thumbnail_width": 250,
              "thumbnail_height": 354,
              "num_pages": 5,
              "num_favorites": 0,
              "tag_ids": [157190, 146675],
              "blacklisted": false
            }
        """.trimIndent()
        val listDto = Gson().fromJson(listJson, NhentaiGalleryDto::class.java)
        assertEquals("[Aynes] Did nobody teach skirk sex ed?", listDto.displayTitle())
        assertEquals("https://t.nhentai.net/galleries/4373825/thumb.webp", listDto.coverUrl())
        assertEquals(5, listDto.effectiveNumPages())
        assertEquals(listOf(157190L, 146675L), listDto.tagIds)

        val detailJson = """
            {
              "id": 702514,
              "media_id": "4373825",
              "title": { "english": "Detail Title", "japanese": null, "pretty": "Pretty" },
              "cover": { "path": "galleries/4373825/cover.webp", "width": 350, "height": 495 },
              "pages": [
                { "number": 1, "path": "galleries/4373825/1.webp", "thumbnail": "galleries/4373825/1t.webp" },
                { "number": 2, "path": "galleries/4373825/2.webp" }
              ]
            }
        """.trimIndent()
        val detailDto = Gson().fromJson(detailJson, NhentaiGalleryDto::class.java)
        assertEquals("https://t.nhentai.net/galleries/4373825/cover.webp", detailDto.coverUrl())
        assertEquals(
            listOf(
                "https://i.nhentai.net/galleries/4373825/1.webp",
                "https://i.nhentai.net/galleries/4373825/2.webp"
            ),
            detailDto.pageUrls()
        )
        assertEquals(
            listOf(
                "https://t.nhentai.net/galleries/4373825/1t.webp",
                "https://t.nhentai.net/galleries/4373825/2t.webp"
            ),
            detailDto.thumbnailUrls()
        )
    }

    @Test
    fun nhentaiRepository_parsesBlacklistVariants() {
        val arrayTags = JsonParser.parseString("""[{"id":10,"type":"tag","name":"yaoi","count":100}]""")
        val objTags = JsonParser.parseString("""{"tags":[{"id":11,"type":"tag","name":"guro","count":50}]}""")
        assertEquals(listOf(10L), NhentaiRepository.parseBlacklistTags(arrayTags).map { it.id })
        assertEquals(listOf(11L), NhentaiRepository.parseBlacklistTags(objTags).map { it.id })

        val arrayIds = JsonParser.parseString("[10, 20, 30]")
        val objIds = JsonParser.parseString("""{"ids":[40, 50]}""")
        assertEquals(setOf(10L, 20L, 30L), NhentaiRepository.parseBlacklistIds(arrayIds))
        assertEquals(setOf(40L, 50L), NhentaiRepository.parseBlacklistIds(objIds))
    }

    @Test
    fun nhentaiRepository_buildsScopedTagAndArtistSearchQuery() {
        val q = NhentaiRepository.buildSearchQuery(
            query = "romance",
            languageFilter = NhentaiLanguageFilter.ENGLISH,
            includedTags = setOf("full color"),
            excludedTags = setOf("netorare"),
            includedArtists = setOf("shindo la"),
            excludedArtists = setOf("asanagi")
        )
        assertTrue(q.contains("romance"))
        assertTrue(q.contains("language:english"))
        assertTrue(q.contains("tag:\"full color\""))
        assertTrue(q.contains("-tag:netorare"))
        assertTrue(q.contains("artist:\"shindo la\""))
        assertTrue(q.contains("-artist:asanagi"))
    }

    @Test
    fun secretFavoritesManager_togglesAndClearsFavoriteArtists() {
        SecretFavoritesManager.clearAll()
        assertFalse(SecretFavoritesManager.isFavoriteArtist("asanagi"))
        assertTrue(SecretFavoritesManager.toggleFavoriteArtist(1234L, "asanagi"))
        assertTrue(SecretFavoritesManager.isFavoriteArtist("Asanagi"))
        assertTrue(SecretFavoritesManager.isFavoriteArtist("", 1234L))
        assertFalse(SecretFavoritesManager.toggleFavoriteArtist(1234L, "asanagi"))
        assertFalse(SecretFavoritesManager.isFavoriteArtist("asanagi"))
        SecretFavoritesManager.toggleFavoriteArtist(0L, "hisasi")
        SecretFavoritesManager.clearAll()
        assertTrue(SecretFavoritesManager.favoriteArtistsFlow.value.isEmpty())
    }

    @Test
    fun nhentaiApiService_executesAllV2EndpointsAndSendsKeyHeader() = runBlocking {
        val server = MockWebServer()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("Authorization", "Key nhk_test_dummy_key")
                    .build()
                chain.proceed(req)
            }
            .build()

        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NhentaiApiService::class.java)

        server.enqueue(MockResponse().setCode(200).setBody("""{"result":[],"num_pages":3,"per_page":25}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"result":[],"num_pages":2,"per_page":25}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"id":177013,"media_id":"999","num_pages":1,"comments":[]}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"result":[]}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"id":42,"username":"tester"}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"result":[],"num_pages":1,"per_page":25}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"favorited":true,"num_favorites":100}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"id":1,"body":"nice"}"""))

        try {
            assertTrue(api.getGalleries(page = 1).isSuccessful)
            val r1 = server.takeRequest()
            assertEquals("/api/v2/galleries?page=1", r1.path)
            assertEquals("Key nhk_test_dummy_key", r1.getHeader("Authorization"))

            assertTrue(api.searchGalleries(query = "english", sort = "popular", page = 2).isSuccessful)
            val r2 = server.takeRequest()
            assertEquals("/api/v2/search?query=english&sort=popular&page=2", r2.path)

            assertTrue(api.getGalleryDetail(id = 177013L, include = "comments").isSuccessful)
            val r3 = server.takeRequest()
            assertEquals("/api/v2/galleries/177013?include=comments", r3.path)

            assertTrue(api.getRelatedGalleries(177013L).isSuccessful)
            assertEquals("/api/v2/galleries/177013/related", server.takeRequest().path)

            val userResp = api.getCurrentUser()
            assertTrue(userResp.isSuccessful)
            assertEquals("tester", userResp.body()?.username)
            assertEquals("/api/v2/user", server.takeRequest().path)

            assertTrue(api.getFavorites(page = 1).isSuccessful)
            assertEquals("/api/v2/favorites?page=1", server.takeRequest().path)

            val favResp = api.toggleOrAddFavorite(177013L)
            assertTrue(favResp.isSuccessful)
            assertEquals(true, favResp.body()?.favorited)
            assertEquals("/api/v2/galleries/177013/favorite", server.takeRequest().path)

            val cmtResp = api.postComment(177013L, NhentaiCommentRequest("nice"))
            assertTrue(cmtResp.isSuccessful)
            assertEquals("/api/v2/galleries/177013/comments", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun nhentaiApiService_fetchesTagCatalogByTypeAndParsesPagination() = runBlocking {
        val server = MockWebServer()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NhentaiApiService::class.java)

        server.enqueue(
            MockResponse().setCode(200).setBody(
                """
                {
                  "result": [
                    {"id": 10, "name": "alp", "slug": "alp", "type": "artist", "count": 420},
                    {"id": 11, "name": "shindol", "slug": "shindol", "type": "artist", "count": 310}
                  ],
                  "num_pages": 12,
                  "per_page": 100,
                  "total": 1150
                }
                """.trimIndent()
            )
        )

        try {
            val resp = api.getTagsByType(tagType = "artist", sort = "popular", page = 1, perPage = 100)
            assertTrue(resp.isSuccessful)
            val req = server.takeRequest()
            assertEquals("/api/v2/tags/artist?sort=popular&page=1&per_page=100", req.path)
            val body = resp.body()!!
            assertEquals(12, body.numPages)
            assertEquals(100, body.perPage)
            assertEquals(1150, body.total)
            assertEquals(2, body.result.size)
            assertEquals("alp", body.result[0].name)
            assertEquals("alp", body.result[0].slug)
            assertEquals(420, body.result[0].count)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun nhentaiImageUrlResolver_updatesCdnServersDynamically() {
        try {
            NhentaiImageUrlResolver.updateCdnServers(
                imageServers = listOf("i3.nhentai.net"),
                thumbServers = listOf("https://t3.nhentai.net/")
            )
            assertEquals(
                "https://i3.nhentai.net/galleries/555/1.png",
                NhentaiImageUrlResolver.resolvePageUrl(NhentaiImageDto(t = "p"), "555", 1)
            )
            assertEquals(
                "https://t3.nhentai.net/galleries/555/cover.jpg",
                NhentaiImageUrlResolver.resolveThumbnailUrl(NhentaiImageDto(t = "j"), "555", "cover")
            )
        } finally {
            NhentaiImageUrlResolver.updateCdnServers(
                imageServers = listOf("https://i.nhentai.net"),
                thumbServers = listOf("https://t.nhentai.net")
            )
        }
    }

    @Test
    fun nhentaiApiService_executesExtendedV2Endpoints() = runBlocking {
        val server = MockWebServer()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(NhentaiApiService::class.java)

        server.enqueue(MockResponse().setCode(200).setBody("""{"image_servers":["i2.nhentai.net"],"thumb_servers":["t2.nhentai.net"]}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""[{"id":123,"english_title":"Pop"}]"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"success":true}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""{"success":true}"""))
        server.enqueue(MockResponse().setCode(200).setBody("""[{"id":"k1","name":"reader"}]"""))
        server.enqueue(MockResponse().setCode(200).setBody("""[{"id":"s1","current":true}]"""))

        try {
            val cdn = api.getCdnConfig()
            assertTrue(cdn.isSuccessful)
            assertEquals("/api/v2/cdn", server.takeRequest().path)
            assertEquals("i2.nhentai.net", cdn.body()?.imageServers?.firstOrNull())

            val pop = api.getPopularGalleries()
            assertTrue(pop.isSuccessful)
            assertEquals("/api/v2/galleries/popular", server.takeRequest().path)
            assertEquals(123L, pop.body()?.firstOrNull()?.id)

            assertTrue(api.deleteComment(99L).isSuccessful)
            val delReq = server.takeRequest()
            assertEquals("DELETE", delReq.method)
            assertEquals("/api/v2/comments/99", delReq.path)

            assertTrue(api.flagComment(99L, NhentaiFlagCommentRequest("spam", "bot")).isSuccessful)
            assertEquals("/api/v2/comments/99/flag", server.takeRequest().path)

            assertTrue(api.getApiKeys().isSuccessful)
            assertEquals("/api/v2/user/keys", server.takeRequest().path)

            assertTrue(api.getAuthSessions().isSuccessful)
            assertEquals("/api/v2/auth/sessions", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    private fun MockResponse.setCode(code: Int): MockResponse = setResponseCode(code)
}
