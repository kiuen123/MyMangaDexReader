package com.example.mymangadexreader.data.api

import com.example.mymangadexreader.data.model.AtHomeResponse
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.model.CreateMdListRequest
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MangaStatisticsResponse
import com.example.mymangadexreader.data.model.MangaStatusResponse
import com.example.mymangadexreader.data.model.MdListSingleResponse
import com.example.mymangadexreader.data.model.MdListResponse
import com.example.mymangadexreader.data.model.SetStatusRequest
import com.example.mymangadexreader.data.model.SimpleResponse
import com.example.mymangadexreader.data.model.TagListResponse
import com.example.mymangadexreader.data.model.UpdateMdListRequest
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
}

data class UpdateReadMarkersRequest(
    val chapterIdsRead: List<String>
)

data class MangaDetailResponse(
    val result: String,
    val data: MangaData
)

