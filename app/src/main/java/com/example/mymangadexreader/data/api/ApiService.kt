package com.example.mymangadexreader.data.api

import com.example.mymangadexreader.data.model.AggregateResponse
import com.example.mymangadexreader.data.model.AtHomeResponse
import com.example.mymangadexreader.data.model.AuthorListResponse
import com.example.mymangadexreader.data.model.AuthorSingleResponse
import com.example.mymangadexreader.data.model.BatchReadMarkersResponse
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.model.CoverListResponse
import com.example.mymangadexreader.data.model.CreateMdListRequest
import com.example.mymangadexreader.data.model.CreateReportRequest
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MangaReadMarkersResponse
import com.example.mymangadexreader.data.model.MangaStatisticsResponse
import com.example.mymangadexreader.data.model.MangaStatusResponse
import com.example.mymangadexreader.data.model.MdListSingleResponse
import com.example.mymangadexreader.data.model.MdListResponse
import com.example.mymangadexreader.data.model.RatingRequest
import com.example.mymangadexreader.data.model.ReportReasonListResponse
import com.example.mymangadexreader.data.model.ScanlationGroupListResponse
import com.example.mymangadexreader.data.model.ScanlationGroupResponse
import com.example.mymangadexreader.data.model.SetStatusRequest
import com.example.mymangadexreader.data.model.SimpleResponse
import com.example.mymangadexreader.data.model.TagListResponse
import com.example.mymangadexreader.data.model.UpdateMdListRequest
import com.example.mymangadexreader.data.model.UserRatingResponse
import com.example.mymangadexreader.data.model.UserResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

interface AuthApiService {
    @FormUrlEncoded
    @POST("realms/mangadex/protocol/openid-connect/token")
    suspend fun login(
        @Field("grant_type") grantType: String,
        @Field("username") username: String,
        @Field("password") password: String,
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String
    ): Response<com.example.mymangadexreader.data.model.AuthResponse>

    @FormUrlEncoded
    @POST("realms/mangadex/protocol/openid-connect/token")
    suspend fun refreshToken(
        @Field("grant_type") grantType: String,
        @Field("refresh_token") refreshToken: String,
        @Field("client_id") clientId: String,
        @Field("client_secret") clientSecret: String
    ): Response<com.example.mymangadexreader.data.model.AuthResponse>
}

interface MangaDexApiService {
    @GET("manga")
    suspend fun getMangaList(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author"),
        @Query("order[followedCount]") orderFollowed: String = "desc",
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("availableTranslatedLanguage[]") availableTranslatedLanguage: List<String> = listOf("vi")
    ): Response<MangaListResponse>

    @GET("manga")
    suspend fun searchManga(
        @Query("title") title: String,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author"),
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("availableTranslatedLanguage[]") availableTranslatedLanguage: List<String> = listOf("vi")
    ): Response<MangaListResponse>

    @GET("manga")
    suspend fun discoverManga(
        @Query("title") title: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("status[]") status: List<String>? = null,
        @Query("includedTags[]") includedTags: List<String>? = null,
        @Query("excludedTags[]") excludedTags: List<String>? = null,
        @Query("originalLanguage[]") originalLanguage: List<String>? = null,
        @Query("publicationDemographic[]") publicationDemographic: List<String>? = null,
        @Query("authorOrArtist") authorOrArtist: String? = null,
        @QueryMap order: Map<String, String> = mapOf("order[followedCount]" to "desc"),
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author"),
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("availableTranslatedLanguage[]") availableTranslatedLanguage: List<String> = listOf("vi")
    ): Response<MangaListResponse>

    @GET("statistics/manga/{id}")
    suspend fun getMangaStatistics(
        @Path("id") mangaId: String
    ): Response<MangaStatisticsResponse>

    @GET("user/follows/manga/feed")
    suspend fun getFollowedMangaFeed(
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") languages: List<String> = listOf("vi"),
        @Query("order[publishAt]") order: String = "desc",
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("includes[]") includes: List<String> = listOf("scanlation_group", "user", "manga")
    ): Response<ChapterListResponse>

    @GET("manga/tag")
    suspend fun getMangaTags(): Response<TagListResponse>

    @GET("manga")
    suspend fun getMangaByIds(
        @Query("ids[]") ids: List<String>,
        @Query("limit") limit: Int = 100,
        @Query("includes[]") includes: List<String> = listOf("cover_art"),
        // Without this the server leaves out pornographic manga, even though they were asked for by id.
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica", "pornographic"),
        @QueryMap order: Map<String, String> = emptyMap()
    ): Response<MangaListResponse>

    @GET("manga/{id}")
    suspend fun getMangaDetail(
        @Path("id") id: String,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist")
    ): Response<MangaDetailResponse>

    @GET("manga/{id}/feed")
    suspend fun getMangaFeed(
        @Path("id") id: String,
        @Query("limit") limit: Int = 500,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") languages: List<String> = listOf("vi"),
        @Query("order[chapter]") order: String = "asc",
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("includes[]") includes: List<String> = listOf("scanlation_group", "user")
    ): Response<ChapterListResponse>

    @GET("at-home/server/{chapterId}")
    suspend fun getChapterPages(
        @Path("chapterId") chapterId: String
    ): Response<AtHomeResponse>

    @GET("user/me")
    suspend fun getUserProfile(): Response<UserResponse>

    @GET("user/list")
    suspend fun getUserLists(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<MdListResponse>

    @GET("manga/status")
    suspend fun getMangaStatuses(): Response<MangaStatusResponse>

    @POST("manga/{id}/status")
    suspend fun setMangaStatus(
        @Path("id") mangaId: String,
        @Body body: SetStatusRequest
    ): Response<SimpleResponse>

    // ───── MDList Management ─────
    @POST("list")
    suspend fun createList(
        @Body body: CreateMdListRequest
    ): Response<com.example.mymangadexreader.data.model.MdListSingleResponse>

    @PUT("list/{id}")
    suspend fun updateList(
        @Path("id") listId: String,
        @Body body: UpdateMdListRequest
    ): Response<com.example.mymangadexreader.data.model.MdListSingleResponse>

    @DELETE("list/{id}")
    suspend fun deleteList(
        @Path("id") listId: String
    ): Response<SimpleResponse>

    @POST("manga/{mangaId}/list/{listId}")
    suspend fun addMangaToList(
        @Path("mangaId") mangaId: String,
        @Path("listId") listId: String
    ): Response<SimpleResponse>

    @DELETE("manga/{mangaId}/list/{listId}")
    suspend fun removeMangaFromList(
        @Path("mangaId") mangaId: String,
        @Path("listId") listId: String
    ): Response<SimpleResponse>

    @POST("manga/{id}/read")
    suspend fun updateMangaReadMarkers(
        @Path("id") mangaId: String,
        @Body body: UpdateReadMarkersRequest
    ): Response<SimpleResponse>

    // ───── Follow & Rating ─────
    @GET("user/follows/manga/{id}")
    suspend fun checkMangaFollowed(
        @Path("id") mangaId: String
    ): Response<SimpleResponse>

    @POST("manga/{id}/follow")
    suspend fun followManga(
        @Path("id") mangaId: String
    ): Response<SimpleResponse>

    @DELETE("manga/{id}/follow")
    suspend fun unfollowManga(
        @Path("id") mangaId: String
    ): Response<SimpleResponse>

    @GET("rating")
    suspend fun getUserRatings(
        @Query("manga[]") mangaIds: List<String>
    ): Response<UserRatingResponse>

    @POST("rating/{mangaId}")
    suspend fun setMangaRating(
        @Path("mangaId") mangaId: String,
        @Body body: RatingRequest
    ): Response<SimpleResponse>

    @DELETE("rating/{mangaId}")
    suspend fun deleteMangaRating(
        @Path("mangaId") mangaId: String
    ): Response<SimpleResponse>

    // ───── Random Manga ─────
    @GET("manga/random")
    suspend fun getRandomManga(
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author"),
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica")
    ): Response<MangaDetailResponse>

    // ───── Two-way Read Markers ─────
    @GET("manga/{id}/read")
    suspend fun getMangaReadMarkers(
        @Path("id") mangaId: String
    ): Response<MangaReadMarkersResponse>

    // ───── Public Chapter Search / Latest Feed ─────
    @GET("chapter")
    suspend fun getChapters(
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") languages: List<String> = listOf("vi"),
        @Query("groups[]") groups: List<String>? = null,
        @Query("order[publishAt]") order: String = "desc",
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("includes[]") includes: List<String> = listOf("scanlation_group", "user", "manga")
    ): Response<ChapterListResponse>

    // ───── Cover Art Gallery ─────
    @GET("cover")
    suspend fun getMangaCovers(
        @Query("manga[]") mangaIds: List<String>,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("order[volume]") orderVolume: String = "asc"
    ): Response<CoverListResponse>

    // ───── Scanlation Group ─────
    @GET("group/{id}")
    suspend fun getScanlationGroup(
        @Path("id") groupId: String
    ): Response<ScanlationGroupResponse>

    @GET("user/follows/group/{id}")
    suspend fun checkGroupFollowed(
        @Path("id") groupId: String
    ): Response<SimpleResponse>

    @POST("group/{id}/follow")
    suspend fun followGroup(
        @Path("id") groupId: String
    ): Response<SimpleResponse>

    @DELETE("group/{id}/follow")
    suspend fun unfollowGroup(
        @Path("id") groupId: String
    ): Response<SimpleResponse>

    // ───── Public MDList & Feed ─────
    @GET("list/{id}")
    suspend fun getPublicList(
        @Path("id") listId: String
    ): Response<MdListSingleResponse>

    @GET("list/{id}/feed")
    suspend fun getListFeed(
        @Path("id") listId: String,
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") languages: List<String> = listOf("vi"),
        @Query("order[publishAt]") order: String = "desc",
        @Query("contentRating[]") contentRating: List<String> = listOf("safe", "suggestive", "erotica"),
        @Query("includes[]") includes: List<String> = listOf("scanlation_group", "user", "manga")
    ): Response<ChapterListResponse>

    // ───── Aggregate (Volumes & Chapters tree) ─────
    @GET("manga/{id}/aggregate")
    suspend fun getMangaAggregate(
        @Path("id") mangaId: String,
        @Query("translatedLanguage[]") languages: List<String> = emptyList()
    ): Response<AggregateResponse>

    // ───── Batch Statistics & Chapter Comments ─────
    @GET("statistics/manga")
    suspend fun getBatchMangaStatistics(
        @Query("manga[]") mangaIds: List<String>
    ): Response<MangaStatisticsResponse>

    @GET("statistics/chapter/{id}")
    suspend fun getChapterStatistics(
        @Path("id") chapterId: String
    ): Response<MangaStatisticsResponse>

    // ───── User Follows (Manga, MDList, Groups) & List Follow ─────
    @GET("user/follows/manga")
    suspend fun getFollowedManga(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("includes[]") includes: List<String> = listOf("cover_art")
    ): Response<MangaListResponse>

    @GET("user/follows/list")
    suspend fun getFollowedLists(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<MdListResponse>

    @POST("list/{id}/follow")
    suspend fun followList(
        @Path("id") listId: String
    ): Response<SimpleResponse>

    @DELETE("list/{id}/follow")
    suspend fun unfollowList(
        @Path("id") listId: String
    ): Response<SimpleResponse>

    @GET("user/follows/group")
    suspend fun getFollowedGroups(
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0
    ): Response<ScanlationGroupListResponse>

    // ───── Author & Group Search / Detail ─────
    @GET("author")
    suspend fun searchAuthors(
        @Query("name") name: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): Response<AuthorListResponse>

    @GET("author/{id}")
    suspend fun getAuthor(
        @Path("id") authorId: String
    ): Response<AuthorSingleResponse>

    @GET("group")
    suspend fun searchGroups(
        @Query("name") name: String? = null,
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0
    ): Response<ScanlationGroupListResponse>

    // ───── Batch Read Markers ─────
    @GET("manga/read")
    suspend fun getBatchMangaReadMarkers(
        @Query("ids[]") mangaIds: List<String>,
        @Query("grouped") grouped: Boolean = true
    ): Response<BatchReadMarkersResponse>

    // ───── Reports ─────
    @GET("report/reasons/{category}")
    suspend fun getReportReasons(
        @Path("category") category: String
    ): Response<ReportReasonListResponse>

    @POST("report")
    suspend fun submitReport(
        @Body body: CreateReportRequest
    ): Response<SimpleResponse>
}

data class UpdateReadMarkersRequest(
    val chapterIdsRead: List<String>? = null,
    val chapterIdsUnread: List<String>? = null
)

data class MangaDetailResponse(
    val result: String,
    val data: MangaData
)

