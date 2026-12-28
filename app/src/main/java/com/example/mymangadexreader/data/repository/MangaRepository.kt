package com.example.mymangadexreader.data.repository

import androidx.work.ExistingWorkPolicy
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.OfflineCacheManager
import com.example.mymangadexreader.data.PendingRead
import com.example.mymangadexreader.data.PendingReadSync
import com.example.mymangadexreader.data.api.MangaDetailResponse
import com.example.mymangadexreader.data.api.MangaDexApiService
import com.example.mymangadexreader.data.api.RetrofitInstance
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.api.UpdateReadMarkersRequest
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.model.AggregateGapDetector
import com.example.mymangadexreader.data.model.AtHomeResponse
import com.example.mymangadexreader.data.model.AuthorData
import com.example.mymangadexreader.data.model.BatchReadMarkersParser
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.model.CoverData
import com.example.mymangadexreader.data.model.CreateMdListRequest
import com.example.mymangadexreader.data.model.CreateReportRequest
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaListResponse
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.model.MdListResponse
import com.example.mymangadexreader.data.model.RatingRequest
import com.example.mymangadexreader.data.model.ReportReasonData
import com.example.mymangadexreader.data.model.ScanlationGroupData
import com.example.mymangadexreader.data.model.SetStatusRequest
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.data.model.UpdateMdListRequest
import com.example.mymangadexreader.data.model.UserResponse
import com.example.mymangadexreader.data.shouldRetryReadMarkers
import com.example.mymangadexreader.data.worker.ReadSyncWorker
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response

const val AUTH_REQUIRED_MSG = "Vui lòng đăng nhập để sử dụng tính năng này"

data class TrackedMangaItem(
    val manga: com.example.mymangadexreader.data.model.MangaData,
    val inLibrary: Boolean,
    val inMdList: Boolean,
    val mdListNames: List<String>
)

sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val message: String, val code: Int? = null) : Result<Nothing>()
    object Loading : Result<Nothing>()
}

/** Other errors (rate limit, server down) say nothing about the token, so it must be kept for the next try. */
internal fun isRefreshTokenRejected(httpCode: Int): Boolean = httpCode == 400 || httpCode == 401

/**
 * The server sorts only within one [pages] entry, so several of them need one order for the whole list.
 * It gives no date for the latest chapter; the last change of the manga is the closest there is.
 */
internal fun mergeMangaPages(pages: List<List<MangaData>>): List<MangaData> {
    val merged = pages.flatten().distinctBy { it.id }
    return if (pages.size > 1) merged.sortedByDescending { it.attributes.updatedAt ?: "" } else merged
}

/** For manga the user did not pick: looking them up by id returns every rating, also those the filter excludes. */
internal fun List<MangaData>.withinContentFilter(
    allowed: Set<String> = AppPreferences.contentRatings
): List<MangaData> = filter { it.attributes.contentRating == null || it.attributes.contentRating in allowed }

object MangaRepository {

    private val authApi = RetrofitInstance.authApiService

    /** Only tests replace it, to talk to a local server. */
    internal var api: MangaDexApiService = RetrofitInstance.mangaDexApiService

    private val authMutex = Mutex()

    /** Marks reach the server in order, and no list of marks is fetched while one is on its way. */
    private val readMarkerMutex = Mutex()

    @Volatile
    private var cachedTags: List<Tag>? = null

    init {
        RetrofitInstance.tokenRefresher = { failedToken ->
            refreshTokenForAuthenticator(failedToken)
        }
    }

    /** Login with explicit credentials – saves them for re-auth */
    suspend fun authenticate(
        username: String,
        password: String,
        remember: Boolean = false,
        clientId: String? = null,
        clientSecret: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (clientId != null || clientSecret != null) {
            TokenManager.saveClientCredentials(clientId ?: "", clientSecret ?: "")
        }
        val effectiveClientId = TokenManager.getEffectiveClientId()
        val effectiveClientSecret = TokenManager.getEffectiveClientSecret()
        if (effectiveClientId.isBlank() || effectiveClientSecret.isBlank()) {
            return@withContext Result.Error(
                "Chưa cấu hình Client ID / Client Secret. Mở mục \"Cấu hình API Client\" để nhập Personal Client từ MangaDex."
            )
        }
        try {
            val response = authApi.login(
                grantType = "password",
                username = username,
                password = password,
                clientId = effectiveClientId,
                clientSecret = effectiveClientSecret
            )
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                TokenManager.accessToken = body.accessToken
                TokenManager.refreshToken = body.refreshToken
                val previousUser = TokenManager.savedUsername
                if (previousUser != null && !previousUser.equals(username, ignoreCase = true)) PendingReadSync.clear()
                TokenManager.saveCredentials(username, password, remember)
                PendingReadSync.scheduleIfPending(ExistingWorkPolicy.KEEP)
                Result.Success(Unit)
            } else {
                Result.Error("Đăng nhập thất bại: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error("Lỗi kết nối: ${e.localizedMessage}")
        }
    }

    suspend fun tryAutoLoginIfSaved(): Boolean = withContext(Dispatchers.IO) {
        if (TokenManager.isLoggedIn()) return@withContext true
        ensureAuthenticated()
        TokenManager.isLoggedIn()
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
        authorOrArtistId: String? = null,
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
                authorOrArtist = authorOrArtistId?.takeIf { it.isNotBlank() },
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

    suspend fun getMangaByAuthorOrArtist(authorOrArtistId: String, offset: Int = 0): Result<MangaListResponse> =
        discoverManga(offset = offset, authorOrArtistId = authorOrArtistId)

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
                val body = response.body()!!
                OfflineCacheManager.cacheMangaDetail(body)
                Result.Success(body)
            } else {
                OfflineCacheManager.getCachedMangaDetail(mangaId)?.let { return@withContext Result.Success(it) }
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            OfflineCacheManager.getCachedMangaDetail(mangaId)?.let { return@withContext Result.Success(it) }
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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

    suspend fun markChapterReadOnServer(mangaId: String, chapterId: String): Result<Unit> =
        updateMangaReadMarkersBatch(mangaId, readIds = listOf(chapterId))

    /** Marks that do not reach the server stay in [PendingReadSync] and are sent later by [ReadSyncWorker]. */
    suspend fun updateMangaReadMarkersBatch(
        mangaId: String,
        readIds: List<String> = emptyList(),
        unreadIds: List<String> = emptyList()
    ): Result<Unit> {
        if (readIds.isEmpty() && unreadIds.isEmpty()) return Result.Success(Unit)
        if (!AppPreferences.syncReadingMarkers || !hasSession()) {
            // An older mark must not be sent later on: it no longer matches what the user chose here.
            PendingReadSync.forget(readIds + unreadIds)
            return Result.Success(Unit)
        }
        // Recorded before anything suspends, so that marks keep the order in which they were made.
        val marks = PendingReadSync.record(mangaId, readIds, unreadIds)
        return try {
            withContext(Dispatchers.IO) {
                if (requireAuthenticated()) sendReadMarkers(mangaId, marks) else Result.Error(AUTH_REQUIRED_MSG)
            }
        } finally {
            // Also when the caller was cancelled, e.g. because the reader was closed.
            if (PendingReadSync.stillPending(marks).isNotEmpty()) {
                PendingReadSync.scheduleIfPending(ExistingWorkPolicy.REPLACE)
            }
        }
    }

    private suspend fun sendReadMarkers(mangaId: String, marks: Map<String, PendingRead>): Result<Unit> =
        readMarkerMutex.withLock {
            val current = PendingReadSync.stillPending(marks)
            if (current.isEmpty()) return@withLock Result.Success(Unit)
            val (read, unread) = current.keys.partition { current.getValue(it).read }
            try {
                val response = api.updateMangaReadMarkers(
                    mangaId = mangaId,
                    body = UpdateReadMarkersRequest(
                        chapterIdsRead = read.takeIf { it.isNotEmpty() },
                        chapterIdsUnread = unread.takeIf { it.isNotEmpty() }
                    )
                )
                if (response.isSuccessful || !shouldRetryReadMarkers(response.code())) PendingReadSync.settle(current)
                if (response.isSuccessful) Result.Success(Unit)
                else Result.Error("Error: ${response.code()}", code = response.code())
            } catch (e: IOException) {
                Result.Error(e.localizedMessage ?: "Network error")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The server answered, only its answer could not be read: sending again would not help.
                PendingReadSync.settle(current)
                Result.Error(e.localizedMessage ?: "Network error")
            }
        }

    /** False when marks are left that are worth another try. */
    internal suspend fun flushPendingReadMarkers(): Boolean = withContext(Dispatchers.IO) {
        val pending = PendingReadSync.snapshot()
        if (pending.isEmpty() || !AppPreferences.syncReadingMarkers) return@withContext true
        // Without a session only a new login helps, and that schedules the work again.
        if (!requireAuthenticated()) return@withContext !hasSession()
        pending.entries.groupBy({ it.value.mangaId }, { it.toPair() }).forEach { (mangaId, marks) ->
            sendReadMarkers(mangaId, marks.toMap())
        }
        PendingReadSync.stillPending(pending).isEmpty()
    }

    suspend fun getMangaChapters(mangaId: String, language: String? = null): Result<ChapterListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val langCode = language ?: "all"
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
                    OfflineCacheManager.getCachedChapters(mangaId, langCode)?.let {
                        return@withContext Result.Success(it)
                    }
                    return@withContext Result.Error("Lỗi tải chương: ${response.code()} ${response.message()}")
                }
            }

            OfflineCacheManager.cacheChapters(mangaId, langCode, allChapters)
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
            OfflineCacheManager.getCachedChapters(mangaId, langCode)?.let {
                return@withContext Result.Success(it)
            }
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
                Result.Error("Error: ${response.code()} ${response.message()}", code = response.code())
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getUserProfile(): Result<UserResponse> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            when (val lists = fetchAllPages({ api.getUserLists(limit = 100, offset = it) }, { it.data }, { it.total })) {
                is Result.Success -> Result.Success(
                    MdListResponse("ok", lists.data, limit = lists.data.size, offset = 0, total = lists.data.size)
                )
                is Result.Error -> lists
                is Result.Loading -> lists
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
            val pages = mutableListOf<List<MangaData>>()
            for (chunk in distinctIds.chunked(100)) {
                val response = api.getMangaByIds(ids = chunk, order = orderMap)
                if (response.isSuccessful && response.body() != null) {
                    pages.add(response.body()!!.data)
                } else {
                    return@withContext Result.Error("Error: ${response.code()} ${response.message()}")
                }
            }
            val sortedManga = mergeMangaPages(pages)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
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

    // ───── Follow & Rating ─────
    suspend fun isFollowingManga(mangaId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.checkMangaFollowed(mangaId)
            when {
                response.isSuccessful -> Result.Success(true)
                response.code() == 404 -> Result.Success(false)
                else -> Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun followManga(mangaId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.followManga(mangaId)
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()} ${response.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun unfollowManga(mangaId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.unfollowManga(mangaId)
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()} ${response.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getUserMangaRating(mangaId: String): Result<Int?> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.getUserRatings(listOf(mangaId))
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.ratings[mangaId]?.rating)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun setMangaRating(mangaId: String, rating: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.setMangaRating(mangaId, RatingRequest(rating.coerceIn(1, 10)))
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()} ${response.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun deleteMangaRating(mangaId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.deleteMangaRating(mangaId)
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()} ${response.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Random Manga (filtered or pure /manga/random) ─────
    suspend fun getRandomManga(
        query: String? = null,
        statuses: Set<String> = emptySet(),
        includedTagIds: Set<String> = emptySet(),
        excludedTagIds: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        demographics: Set<String> = emptySet()
    ): Result<MangaData> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val langCode = LanguagePreference.code
        val hasExtraFilters = !query.isNullOrBlank() ||
            statuses.isNotEmpty() ||
            includedTagIds.isNotEmpty() ||
            excludedTagIds.isNotEmpty() ||
            originalLanguages.isNotEmpty() ||
            demographics.isNotEmpty() ||
            langCode != "all"

        try {
            if (!hasExtraFilters) {
                val res = api.getRandomManga(contentRating = AppPreferences.contentRatings.toList())
                if (res.isSuccessful && res.body() != null) {
                    return@withContext Result.Success(res.body()!!.data)
                }
            }

            val lang = if (langCode == "all") emptyList() else listOf(langCode)
            val probe = api.discoverManga(
                title = query?.takeIf { it.isNotBlank() },
                limit = 1,
                offset = 0,
                status = statuses.takeIf { it.isNotEmpty() }?.toList(),
                includedTags = includedTagIds.takeIf { it.isNotEmpty() }?.toList(),
                excludedTags = excludedTagIds.takeIf { it.isNotEmpty() }?.toList(),
                originalLanguage = originalLanguages.takeIf { it.isNotEmpty() }?.toList(),
                publicationDemographic = demographics.takeIf { it.isNotEmpty() }?.toList(),
                contentRating = AppPreferences.contentRatings.toList(),
                availableTranslatedLanguage = lang
            )
            if (!probe.isSuccessful || probe.body() == null) {
                return@withContext Result.Error("Error: ${probe.code()} ${probe.message()}")
            }
            val total = probe.body()!!.total.coerceAtMost(9999)
            if (total <= 0) {
                return@withContext Result.Error("Không tìm thấy truyện phù hợp với bộ lọc hiện tại")
            }
            val randomOffset = kotlin.random.Random.nextInt(total)
            val pick = api.discoverManga(
                title = query?.takeIf { it.isNotBlank() },
                limit = 1,
                offset = randomOffset,
                status = statuses.takeIf { it.isNotEmpty() }?.toList(),
                includedTags = includedTagIds.takeIf { it.isNotEmpty() }?.toList(),
                excludedTags = excludedTagIds.takeIf { it.isNotEmpty() }?.toList(),
                originalLanguage = originalLanguages.takeIf { it.isNotEmpty() }?.toList(),
                publicationDemographic = demographics.takeIf { it.isNotEmpty() }?.toList(),
                contentRating = AppPreferences.contentRatings.toList(),
                availableTranslatedLanguage = lang
            )
            val manga = pick.body()?.data?.firstOrNull()
                ?: probe.body()?.data?.firstOrNull()
            if (pick.isSuccessful && manga != null) {
                Result.Success(manga)
            } else {
                Result.Error("Không thể chọn truyện ngẫu nhiên")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Two-way Read Markers ─────
    suspend fun getMangaReadMarkers(mangaId: String): Result<List<String>> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            readMarkerMutex.withLock {
                val response = api.getMangaReadMarkers(mangaId)
                if (response.isSuccessful && response.body() != null) {
                    Result.Success(PendingReadSync.withoutPendingUnread(response.body()!!.data))
                } else {
                    Result.Error("Error: ${response.code()} ${response.message()}")
                }
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Public Chapter Feed / Group Chapters ─────
    suspend fun getLatestChapters(
        limit: Int = 30,
        offset: Int = 0,
        groupId: String? = null
    ): Result<ChapterListResponse> = withContext(Dispatchers.IO) {
        val lang = if (LanguagePreference.code == "all") emptyList() else listOf(LanguagePreference.code)
        try {
            val response = api.getChapters(
                limit = limit,
                offset = offset,
                languages = lang,
                groups = groupId?.let { listOf(it) },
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

    // ───── Cover Art Gallery ─────
    suspend fun getMangaCovers(mangaId: String): Result<List<CoverData>> = withContext(Dispatchers.IO) {
        try {
            val allCovers = mutableListOf<CoverData>()
            var offset = 0
            var total = Int.MAX_VALUE
            while (offset < total) {
                val response = api.getMangaCovers(mangaIds = listOf(mangaId), limit = 100, offset = offset)
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    total = body.total
                    allCovers.addAll(body.data)
                    offset += body.data.size
                    if (body.data.isEmpty()) break
                } else {
                    return@withContext Result.Error("Error: ${response.code()} ${response.message()}")
                }
            }
            Result.Success(allCovers)
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Scanlation Group ─────
    suspend fun getScanlationGroup(groupId: String): Result<ScanlationGroupData> = withContext(Dispatchers.IO) {
        try {
            val response = api.getScanlationGroup(groupId)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.data)
            } else {
                Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun isFollowingGroup(groupId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.checkGroupFollowed(groupId)
            when {
                response.isSuccessful -> Result.Success(true)
                response.code() == 404 -> Result.Success(false)
                else -> Result.Error("Error: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun followGroup(groupId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.followGroup(groupId)
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()} ${response.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun unfollowGroup(groupId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val response = api.unfollowGroup(groupId)
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${response.code()} ${response.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Public MDList & Feed ─────
    suspend fun getPublicMdList(listId: String): Result<MdListData> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        try {
            val response = api.getPublicList(listId)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.data)
            } else {
                Result.Error("Không thể tải danh sách: ${response.code()} ${response.message()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getMdListFeed(listId: String, limit: Int = 30, offset: Int = 0): Result<ChapterListResponse> = withContext(Dispatchers.IO) {
        ensureAuthenticated()
        val lang = if (LanguagePreference.code == "all") emptyList() else listOf(LanguagePreference.code)
        try {
            val response = api.getListFeed(
                listId = listId,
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

    // ───── Aggregate Missing Chapters ─────
    suspend fun getMissingChapters(mangaId: String, langCode: String): Result<List<Int>> = withContext(Dispatchers.IO) {
        val languages = if (langCode == "all") emptyList() else listOf(langCode)
        try {
            val response = api.getMangaAggregate(mangaId, languages = languages)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(AggregateGapDetector.findMissingChapterNumbers(response.body()!!.volumes))
            } else {
                Result.Error("Error: ${response.code()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Batch Statistics & Chapter Comments ─────
    suspend fun getBatchMangaStatistics(mangaIds: List<String>): Result<Map<String, MangaStatisticsData>> = withContext(Dispatchers.IO) {
        if (mangaIds.isEmpty()) return@withContext Result.Success(emptyMap())
        try {
            val merged = mutableMapOf<String, MangaStatisticsData>()
            var succeeded = 0
            var lastErrorCode: Int? = null
            for (chunk in mangaIds.distinct().chunked(100)) {
                val response = api.getBatchMangaStatistics(chunk)
                if (response.isSuccessful && response.body() != null) {
                    merged.putAll(response.body()!!.statistics)
                    succeeded++
                } else {
                    lastErrorCode = response.code()
                }
            }
            if (succeeded == 0 && lastErrorCode != null) {
                Result.Error("Error: $lastErrorCode", lastErrorCode)
            } else {
                Result.Success(merged)
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getChapterStatistics(chapterId: String): Result<MangaStatisticsData?> = withContext(Dispatchers.IO) {
        try {
            val response = api.getChapterStatistics(chapterId)
            if (response.isSuccessful && response.body() != null) {
                Result.Success(response.body()!!.statistics[chapterId])
            } else {
                Result.Error("Error: ${response.code()}")
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Followed Manga, Followed Lists, Followed Groups ─────
    suspend fun getFollowedManga(): Result<List<MangaData>> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val pages = mutableListOf<List<MangaData>>()
            var offset = 0
            var total = Int.MAX_VALUE
            while (offset < total) {
                val res = api.getFollowedManga(limit = 100, offset = offset)
                if (res.isSuccessful && res.body() != null) {
                    val body = res.body()!!
                    total = body.total
                    if (body.data.isEmpty()) break
                    pages.add(body.data)
                    offset += body.data.size
                } else {
                    return@withContext Result.Error("Error: ${res.code()} ${res.message()}")
                }
            }
            Result.Success(mergeMangaPages(pages))
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getFollowedLists(): Result<List<MdListData>> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            fetchAllPages({ api.getFollowedLists(limit = 100, offset = it) }, { it.data }, { it.total })
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun followList(listId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val res = api.followList(listId)
            if (res.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun unfollowList(listId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val res = api.unfollowList(listId)
            if (res.isSuccessful) Result.Success(Unit)
            else Result.Error("Error: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getFollowedGroups(): Result<List<ScanlationGroupData>> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            fetchAllPages({ api.getFollowedGroups(limit = 100, offset = it) }, { it.data }, { it.total })
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Author & Group Search / Detail ─────
    suspend fun searchAuthors(name: String, offset: Int = 0): Result<List<AuthorData>> = withContext(Dispatchers.IO) {
        try {
            val res = api.searchAuthors(name = name.trim().takeIf { it.isNotEmpty() }, offset = offset)
            if (res.isSuccessful && res.body() != null) Result.Success(res.body()!!.data)
            else Result.Error("Error: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun getAuthor(authorId: String): Result<AuthorData> = withContext(Dispatchers.IO) {
        try {
            val res = api.getAuthor(authorId)
            if (res.isSuccessful && res.body() != null) Result.Success(res.body()!!.data)
            else Result.Error("Error: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun searchGroups(name: String, offset: Int = 0): Result<List<ScanlationGroupData>> = withContext(Dispatchers.IO) {
        try {
            val res = api.searchGroups(name = name.trim().takeIf { it.isNotEmpty() }, offset = offset)
            if (res.isSuccessful && res.body() != null) Result.Success(res.body()!!.data)
            else Result.Error("Error: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Batch Read Markers ─────
    suspend fun getBatchMangaReadMarkers(mangaIds: List<String>): Result<Map<String, List<String>>> = withContext(Dispatchers.IO) {
        if (mangaIds.isEmpty()) return@withContext Result.Success(emptyMap())
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            readMarkerMutex.withLock {
                val merged = mutableMapOf<String, List<String>>()
                var succeeded = 0
                var lastErrorCode: Int? = null
                for (chunk in mangaIds.distinct().chunked(100)) {
                    val res = api.getBatchMangaReadMarkers(chunk, grouped = true)
                    if (res.isSuccessful && res.body() != null) {
                        merged.putAll(BatchReadMarkersParser.parseGrouped(res.body()!!.data))
                        succeeded++
                    } else {
                        lastErrorCode = res.code()
                    }
                }
                if (succeeded == 0 && lastErrorCode != null) {
                    Result.Error("Error: $lastErrorCode", lastErrorCode)
                } else {
                    Result.Success(merged.mapValues { PendingReadSync.withoutPendingUnread(it.value) })
                }
            }
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    // ───── Reports ─────
    suspend fun getReportReasons(category: String): Result<List<ReportReasonData>> = withContext(Dispatchers.IO) {
        try {
            val res = api.getReportReasons(category)
            if (res.isSuccessful && res.body() != null) Result.Success(res.body()!!.data)
            else Result.Error("Error: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    suspend fun submitReport(
        category: String,
        reasonId: String,
        objectId: String,
        details: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!requireAuthenticated()) return@withContext Result.Error(AUTH_REQUIRED_MSG)
        try {
            val res = api.submitReport(
                CreateReportRequest(
                    category = category,
                    reason = reasonId,
                    objectId = objectId,
                    details = details.trim()
                )
            )
            if (res.isSuccessful) Result.Success(Unit)
            else Result.Error("Gửi báo cáo thất bại: ${res.code()} ${res.message()}")
        } catch (e: Exception) {
            Result.Error(e.localizedMessage ?: "Network error")
        }
    }

    private suspend fun <R, T> fetchAllPages(
        request: suspend (offset: Int) -> Response<R>,
        items: (R) -> List<T>,
        total: (R) -> Int
    ): Result<List<T>> {
        val all = mutableListOf<T>()
        while (true) {
            val response = request(all.size)
            val body = response.body()
            if (!response.isSuccessful || body == null) {
                return Result.Error("Error: ${response.code()} ${response.message()}")
            }
            val page = items(body)
            all.addAll(page)
            if (page.isEmpty() || all.size >= total(body)) return Result.Success(all.distinct())
        }
    }

    /** Also true offline, while the saved login has not been exchanged for a token yet. */
    private fun hasSession(): Boolean =
        TokenManager.isLoggedIn() || TokenManager.refreshToken != null || TokenManager.hasSavedCredentials()

    private suspend fun requireAuthenticated(): Boolean {
        ensureAuthenticated()
        return TokenManager.isLoggedIn()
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
                if (u != null && p != null && TokenManager.hasClientConfig()) {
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
                    val refreshed = tryRefreshToken()
                    if (!refreshed) {
                        val u = TokenManager.savedUsername ?: return
                        val p = TokenManager.savedPassword ?: return
                        if (!TokenManager.hasClientConfig()) return
                        authenticate(u, p, remember = TokenManager.rememberLogin)
                    }
                }
            }
        }
    }

    private suspend fun tryRefreshToken(): Boolean {
        val rToken = TokenManager.refreshToken ?: return false
        val effectiveClientId = TokenManager.getEffectiveClientId()
        val effectiveClientSecret = TokenManager.getEffectiveClientSecret()
        if (effectiveClientId.isBlank() || effectiveClientSecret.isBlank()) return false
        return try {
            val response = authApi.refreshToken(
                grantType = "refresh_token",
                refreshToken = rToken,
                clientId = effectiveClientId,
                clientSecret = effectiveClientSecret
            )
            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                TokenManager.accessToken = body.accessToken
                if (body.refreshToken != null) {
                    TokenManager.refreshToken = body.refreshToken
                }
                true
            } else {
                if (isRefreshTokenRejected(response.code())) TokenManager.refreshToken = null
                false
            }
        } catch (e: Exception) {
            false
        }
    }
}

