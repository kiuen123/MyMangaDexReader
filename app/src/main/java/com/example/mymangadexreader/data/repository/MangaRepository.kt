package com.example.mymangadexreader.data.repository

import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.api.MangaDetailResponse
import com.example.mymangadexreader.data.api.RetrofitInstance
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.api.UpdateReadMarkersRequest
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.model.AtHomeResponse
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.model.CreateMdListRequest
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.model.MdListResponse
import com.example.mymangadexreader.data.model.SetStatusRequest
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.data.model.UpdateMdListRequest
import com.example.mymangadexreader.data.model.UserResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val CLIENT_ID: String get() = BuildConfig.MANGADEX_CLIENT_ID
private val CLIENT_SECRET: String get() = BuildConfig.MANGADEX_CLIENT_SECRET

data class TrackedMangaItem(
    val manga: com.example.mymangadexreader.data.model.MangaData,
    val inLibrary: Boolean,
    val inMdList: Boolean,
    val mdListNames: List<String>
)

sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val message: String) : Result<Nothing>()
    object Loading : Result<Nothing>()
}

object MangaRepository {

    private val authApi = RetrofitInstance.authApiService
    private val api = RetrofitInstance.mangaDexApiService
    private val authMutex = Mutex()
    @Volatile
    private var cachedTags: List<Tag>? = null

    init {
        RetrofitInstance.tokenRefresher = { failedToken ->
            refreshTokenForAuthenticator(failedToken)
        }
    }

    /** Login with explicit credentials – saves them for re-auth */
    suspend fun authenticate(username: String, password: String, remember: Boolean = false): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = authApi.login(
                grantType = "password",
                username = username,
                password = password,
                clientId = CLIENT_ID,
                clientSecret = CLIENT_SECRET
            )
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                TokenManager.accessToken = body.accessToken
                TokenManager.refreshToken = body.refreshToken
                TokenManager.saveCredentials(username, password, remember)
                Result.Success(Unit)
            } else {
                Result.Error("Đăng nhập thất bại: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error("Lỗi kết nối: ${e.localizedMessage}")
        }
    }

    suspend fun getMangaList(offset: Int = 0): Result<MangaListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val lang = if (LanguagePreference.code == "all") emptyList() else listOf(LanguagePreference.code)
        try {
            val response = api.getMangaList(
                offset = offset,
                contentRating = AppPreferences.contentRatings.toList(),
                availableTranslatedLanguage = lang
            )
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun searchManga(query: String, offset: Int = 0): Result<MangaListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val lang = if (LanguagePreference.code == "all") emptyList() else listOf(LanguagePreference.code)
        try {
            val response = api.searchManga(
                title = query,
                offset = offset,
                contentRating = AppPreferences.contentRatings.toList(),
                availableTranslatedLanguage = lang
            )
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun discoverManga(
        query: String? = null,
        offset: Int = 0,
        statuses: Set<String> = emptySet(),
        includedTagIds: Set<String> = emptySet(),
        excludedTagIds: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        demographics: Set<String> = emptySet(),
        sortKey: String = "followedCount"
    ): Result<MangaListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val lang = if (LanguagePreference.code == "all") emptyList() else listOf(LanguagePreference.code)
        try {
            val response = api.discoverManga(
                title = query?.takeIf { it.isNotBlank() },
                offset = offset,
                status = statuses.takeIf { it.isNotEmpty() }?.toList(),
                includedTags = includedTagIds.takeIf { it.isNotEmpty() }?.toList(),
                excludedTags = excludedTagIds.takeIf { it.isNotEmpty() }?.toList(),
                originalLanguage = originalLanguages.takeIf { it.isNotEmpty() }?.toList(),
                publicationDemographic = demographics.takeIf { it.isNotEmpty() }?.toList(),
                order = mapOf("order[$sortKey]" to "desc"),
                contentRating = AppPreferences.contentRatings.toList(),
                availableTranslatedLanguage = lang
            )
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getMangaTags(): Result<List<Tag>> = withContext(Dispatchers.IO) {
        cachedTags?.let { return@withContext Result.Success(it) }
        try {
            val response = api.getMangaTags()
            if (response.isSuccessful && response.body() != null) {
                val tags = response.body()!!.data
                    .sortedBy { it.attributes?.getName() ?: "" }
                cachedTags = tags
                Result.Success(tags)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getMangaDetail(mangaId: String): Result<MangaDetailResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.getMangaDetail(mangaId)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getMangaStatistics(mangaId: String): Result<com.example.mymangadexreader.data.model.MangaStatisticsData?> = withContext(Dispatchers.IO) {
        try {
            val response = api.getMangaStatistics(mangaId)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.statistics[mangaId])
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getFollowedMangaFeed(limit: Int = 30, offset: Int = 0): Result<ChapterListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val lang = if (LanguagePreference.code == "all") emptyList() else listOf(LanguagePreference.code)
        try {
            val response = api.getFollowedMangaFeed(
                limit = limit,
                offset = offset,
                languages = lang,
                contentRating = AppPreferences.contentRatings.toList()
            )
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun markChapterReadOnServer(mangaId: String, chapterId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!AppPreferences.syncReadingMarkers) return@withContext Result.Success(Unit)
        ensureAuthenticated()
        try {
            val response = api.updateMangaReadMarkers(
                mangaId = mangaId,
                body = UpdateReadMarkersRequest(chapterIdsRead = listOf(chapterId))
            )
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getMangaChapters(mangaId: String, language: String? = null): Result<ChapterListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val lang = if (language == null || language == "all") emptyList() else listOf(language)
        try {
            val allChapters = mutableListOf<com.example.mymangadexreader.data.model.ChapterData>()
            val pageSize = 500
            var offset = 0
            var total = Int.MAX_VALUE

            while (offset < total) {
                val response = api.getMangaFeed(
                    mangaId,
                    limit = pageSize,
                    offset = offset,
                    languages = lang,
                    contentRating = AppPreferences.contentRatings.toList()
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    total = body.total
                    allChapters.addAll(body.data)
                    offset += body.data.size
                    if (body.data.isEmpty()) break
                } else {
                    return@withContext Result.Error("Lỗi tải chương: ${response.code()} ${response.message()}")
                }
            }

            Result.Success(
                ChapterListResponse(
                    result = "ok",
                    data = allChapters,
                    limit = pageSize,
                    offset = 0,
                    total = allChapters.size
                )
            )
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Lỗi mạng")
        }
    }

    suspend fun getChapterPages(chapterId: String): Result<AtHomeResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.getChapterPages(chapterId)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getUserProfile(): Result<UserResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.getUserProfile()
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getUserLists(): Result<MdListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.getUserLists()
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getMangaByIds(
        ids: List<String>,
        orderByLatestUpdate: Boolean = false
    ): Result<MangaListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        if (ids.isEmpty()) return@withContext Result.Success(
            MangaListResponse("ok", emptyList(), 0, 0, 0)
        )
        val orderMap = if (orderByLatestUpdate) {
            mapOf("order[latestUploadedChapter]" to "desc")
        } else {
            emptyMap()
        }
        try {
            val distinctIds = ids.distinct()
            val allManga = mutableListOf<com.example.mymangadexreader.data.model.MangaData>()
            for (chunk in distinctIds.chunked(100)) {
                val response = api.getMangaByIds(ids = chunk, order = orderMap)
                if (response.isSuccessful && response.body() != null) {
                    allManga.addAll(response.body()!!.data)
                } else {
                    return@withContext Result.Error("Error: ${response.code()} ${response.message()}")
                }
            }
            val sortedManga = if (orderByLatestUpdate && distinctIds.size > 100) {
                allManga.sortedByDescending { it.attributes.updatedAt ?: "" }
            } else {
                allManga
            }
            Result.Success(
                MangaListResponse(
                    result = "ok",
                    data = sortedManga,
                    limit = sortedManga.size,
                    offset = 0,
                    total = sortedManga.size
                )
            )
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getTrackedMangaUpdates(): Result<List<TrackedMangaItem>> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        coroutineScope {
            val statusesDeferred = async { getMangaStatuses() }
            val listsDeferred = async { getUserLists() }
            val statusesResult = statusesDeferred.await()
            val listsResult = listsDeferred.await()

            if (statusesResult is Result.Error && listsResult is Result.Error) {
                return@coroutineScope Result.Error(statusesResult.message)
            }

            val libraryIds = (statusesResult as? Result.Success)?.data?.keys ?: emptySet()
            val lists = (listsResult as? Result.Success)?.data?.data ?: emptyList()

            val mangaToLists = mutableMapOf<String, MutableList<String>>()
            lists.forEach { list ->
                val listName = list.attributes.name
                list.getMangaIds().forEach { mangaId ->
                    mangaToLists.getOrPut(mangaId) { mutableListOf() }.add(listName)
                }
            }

            val allIds = (libraryIds + mangaToLists.keys).distinct()
            if (allIds.isEmpty()) {
                return@coroutineScope Result.Success(emptyList())
            }

            when (val mangaResult = getMangaByIds(allIds, orderByLatestUpdate = true)) {
                is Result.Success -> {
                    val items = mangaResult.data.data.map { manga ->
                        val listNames = mangaToLists[manga.id]?.distinct() ?: emptyList()
                        TrackedMangaItem(
                            manga = manga,
                            inLibrary = manga.id in libraryIds,
                            inMdList = listNames.isNotEmpty(),
                            mdListNames = listNames
                        )
                    }
                    Result.Success(items)
                }
                is Result.Error -> Result.Error(mangaResult.message)
                else -> Result.Error("Không thể tải danh sách truyện")
            }
        }
    }

    suspend fun getMangaStatuses(): Result<Map<String, String>> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.getMangaStatuses()
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.statuses)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun setMangaStatus(mangaId: String, status: String?): Result<Unit> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.setMangaStatus(mangaId, SetStatusRequest(status))
            if (response.isSuccessful) {
                Result.Success(Unit)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun createMdList(name: String, visibility: String = "private"): Result<MdListData> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.createList(CreateMdListRequest(name, visibility))
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.data)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun updateMdList(listId: String, name: String, visibility: String, version: Int): Result<MdListData> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.updateList(listId, UpdateMdListRequest(name = name, visibility = visibility, version = version))
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.data)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun deleteMdList(listId: String): Result<Unit> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.deleteList(listId)
            if (response.isSuccessful) {
                Result.Success(Unit)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun addMangaToList(mangaId: String, listId: String): Result<Unit> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.addMangaToList(mangaId, listId)
            if (response.isSuccessful) {
                Result.Success(Unit)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun removeMangaFromList(mangaId: String, listId: String): Result<Unit> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.removeMangaFromList(mangaId, listId)
            if (response.isSuccessful) {
                Result.Success(Unit)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    private suspend fun refreshTokenForAuthenticator(failedToken: String?): String? {
        return authMutex.withLock {
            val current = TokenManager.accessToken
            if (current != null && current != failedToken) {
                return@withLock current
            }
            val refreshed = tryRefreshToken()
            if (!refreshed) {
                val u = TokenManager.savedUsername
                val p = TokenManager.savedPassword
                if (u != null && p != null) {
                    authenticate(u, p, remember = TokenManager.rememberLogin)
                } else {
                    TokenManager.accessToken = null
                }
            }
            TokenManager.accessToken
        }
    }

    private suspend fun ensureAuthenticated() {
        if (TokenManager.accessToken == null) {
            authMutex.withLock {
                if (TokenManager.accessToken == null) {
                    // Try refresh token first
                    val refreshed = tryRefreshToken()
                    if (!refreshed) {
                        // Fall back to username/password re-auth
                        val u = TokenManager.savedUsername ?: return
                        val p = TokenManager.savedPassword ?: return
                        authenticate(u, p, remember = TokenManager.rememberLogin)
                    }
                }
            }
        }
    }

    private suspend fun tryRefreshToken(): Boolean {
        val rToken = TokenManager.refreshToken ?: return false
        return try {
            val response = authApi.refreshToken(
                grantType = "refresh_token",
                refreshToken = rToken,
                clientId = CLIENT_ID,
                clientSecret = CLIENT_SECRET
            )
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                TokenManager.accessToken = body.accessToken
                if (body.refreshToken != null) {
                    TokenManager.refreshToken = body.refreshToken
                }
                true
            } else {
                TokenManager.refreshToken = null   // refresh token expired/invalid
                false
            }
        } catch (e: Exception) {
            false
        }
    }
}

