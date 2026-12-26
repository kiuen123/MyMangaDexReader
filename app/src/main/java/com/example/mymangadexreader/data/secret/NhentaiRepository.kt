package com.example.mymangadexreader.data.secret

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response

enum class NhentaiErrorKind {
    NETWORK,
    CLOUDFLARE,
    UNAUTHORIZED,
    NOT_FOUND,
    RATE_LIMIT,
    OTHER
}

sealed class NhentaiResult<out T> {
    data class Success<T>(val data: T) : NhentaiResult<T>()
    data class Error(
        val message: String,
        val kind: NhentaiErrorKind = NhentaiErrorKind.OTHER,
        val httpCode: Int? = null
    ) : NhentaiResult<Nothing>()
}

object NhentaiRepository {
    private val api: NhentaiApiService
        get() = NhentaiNetworkClient.apiService

    private val gson = Gson()
    private val refreshMutex = Mutex()

    private val _blacklistedTagIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    val blacklistedTagIdsFlow: StateFlow<Set<Long>> = _blacklistedTagIdsFlow.asStateFlow()

    private val _remoteFavoriteIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    val remoteFavoriteIdsFlow: StateFlow<Set<Long>> = _remoteFavoriteIdsFlow.asStateFlow()

    private val galleryDetailCache = LinkedHashMap<Long, NhentaiGalleryDto>(32, 0.75f, true)

    init {
        NhentaiNetworkClient.tokenRefresher = { failedToken ->
            runBlocking { refreshAccessTokenLocked(failedToken) }
        }
        SecretModeManager.registerCleanupHook {
            clearSessionCaches()
        }
    }

    @Volatile
    private var cdnSyncedThisSession = false

    fun clearSessionCaches() {
        synchronized(galleryDetailCache) { galleryDetailCache.clear() }
        _blacklistedTagIdsFlow.value = emptySet()
        _remoteFavoriteIdsFlow.value = emptySet()
        cdnSyncedThisSession = false
        NhentaiNetworkClient.clearSessionCookies()
    }

    suspend fun syncCdnConfig(force: Boolean = false) {
        if (cdnSyncedThisSession && !force) return
        val res = safeCall { api.getCdnConfig() }
        if (res is NhentaiResult.Success) {
            NhentaiImageUrlResolver.updateCdnServers(res.data.imageServers, res.data.thumbServers)
            cdnSyncedThisSession = true
        }
    }

    private suspend fun refreshAccessTokenLocked(failedToken: String): String? = refreshMutex.withLock {
        val currentToken = SecretAuthManager.getNhentaiToken()
        if (!currentToken.isNullOrBlank() && currentToken != failedToken) {
            return@withLock currentToken
        }
        val refreshToken = SecretAuthManager.getNhentaiRefreshToken() ?: return@withLock null
        return@withLock try {
            val resp = NhentaiNetworkClient.refreshApiService.refreshToken(NhentaiRefreshRequest(refreshToken))
            if (resp.isSuccessful) {
                val body = resp.body()
                val newAccess = body?.accessToken ?: body?.token
                if (!newAccess.isNullOrBlank()) {
                    SecretAuthManager.saveNhentaiAuth(
                        accessToken = newAccess,
                        refreshToken = body?.refreshToken ?: refreshToken,
                        scheme = SecretAuthManager.getAuthHeaderScheme(),
                        username = SecretAuthManager.getCachedUsername()
                    )
                    newAccess
                } else null
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun <T> mapHttpError(response: Response<T>): NhentaiResult.Error {
        val code = response.code()
        val rawErr = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
        val isCfHeader = response.headers()["cf-mitigated"]?.contains("challenge", ignoreCase = true) == true
        val isCfBody = rawErr.contains("cf-browser-verification", ignoreCase = true) ||
            rawErr.contains("Just a moment", ignoreCase = true) ||
            rawErr.contains("Enable JavaScript and cookies", ignoreCase = true) ||
            rawErr.contains("cloudflare", ignoreCase = true)

        return when {
            isCfHeader || isCfBody || code == 503 -> NhentaiResult.Error(
                message = "Bị Cloudflare chặn (HTTP $code). Hãy xác thực trình duyệt để lấy cookie.",
                kind = NhentaiErrorKind.CLOUDFLARE,
                httpCode = code
            )
            code == 401 -> NhentaiResult.Error(
                message = "Auth Token không hợp lệ hoặc đã hết hạn (HTTP 401).",
                kind = NhentaiErrorKind.UNAUTHORIZED,
                httpCode = code
            )
            code == 403 -> NhentaiResult.Error(
                message = "Truy cập bị từ chối hoặc gặp Cloudflare (HTTP 403).",
                kind = NhentaiErrorKind.CLOUDFLARE,
                httpCode = code
            )
            code == 404 -> NhentaiResult.Error(
                message = "Không tìm thấy nội dung (HTTP 404).",
                kind = NhentaiErrorKind.NOT_FOUND,
                httpCode = code
            )
            code == 429 -> NhentaiResult.Error(
                message = "Quá nhiều yêu cầu (HTTP 429). Vui lòng nhập Auth Token hoặc thử lại sau.",
                kind = NhentaiErrorKind.RATE_LIMIT,
                httpCode = code
            )
            else -> NhentaiResult.Error(
                message = "Lỗi máy chủ (HTTP $code ${response.message()})",
                kind = NhentaiErrorKind.OTHER,
                httpCode = code
            )
        }
    }

    private suspend inline fun <T> safeCall(crossinline block: suspend () -> Response<T>): NhentaiResult<T> =
        withContext(Dispatchers.IO) {
            try {
                var resp = block()
                if (resp.code() == 429) {
                    val retryAfterSec = resp.headers()["Retry-After"]?.toLongOrNull() ?: 2L
                    delay(retryAfterSec.coerceIn(1L, 3L) * 1000L)
                    resp = block()
                }
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    NhentaiResult.Success(body)
                } else {
                    mapHttpError(resp)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NhentaiResult.Error(
                    message = e.localizedMessage ?: "Lỗi kết nối mạng",
                    kind = NhentaiErrorKind.NETWORK
                )
            }
        }

    /**
     * Verifies a user-provided API key / bearer token against GET /api/v2/user,
     * probing supported header schemes (Key, Bearer, X-API-Key) to detect the exact format accepted.
     */
    suspend fun verifyAndSaveToken(
        rawToken: String,
        refreshToken: String? = null
    ): NhentaiResult<NhentaiUserDto> = withContext(Dispatchers.IO) {
        val clean = SecretAuthManager.sanitizeTokenInput(rawToken)
        if (clean.isBlank()) {
            return@withContext NhentaiResult.Error("Vui lòng nhập Auth Token hợp lệ")
        }
        if (clean.any { it.code !in 0x21..0x7E }) {
            return@withContext NhentaiResult.Error("Auth Token chứa ký tự không hợp lệ")
        }

        val schemes = if (clean.startsWith("nhk_")) {
            listOf(NhentaiAuthHeaderScheme.KEY, NhentaiAuthHeaderScheme.BEARER, NhentaiAuthHeaderScheme.X_API_KEY)
        } else {
            listOf(NhentaiAuthHeaderScheme.BEARER, NhentaiAuthHeaderScheme.KEY, NhentaiAuthHeaderScheme.X_API_KEY)
        }

        var lastError: NhentaiResult.Error? = null
        for (scheme in schemes) {
            val headers = mapOf(scheme.headerName to "${scheme.prefix}$clean")
            val attempt = safeCall { api.getCurrentUser(headers) }
            when (attempt) {
                is NhentaiResult.Success -> {
                    val user = attempt.data
                    SecretAuthManager.saveNhentaiAuth(
                        accessToken = clean,
                        refreshToken = refreshToken,
                        scheme = scheme,
                        username = user.username ?: user.slug
                    )
                    runCatching { syncBlacklistIdsInternal() }
                    return@withContext attempt
                }
                is NhentaiResult.Error -> {
                    lastError = attempt
                    if (attempt.kind == NhentaiErrorKind.CLOUDFLARE || attempt.kind == NhentaiErrorKind.NETWORK) {
                        return@withContext attempt
                    }
                }
            }
        }
        lastError ?: NhentaiResult.Error("Không thể xác thực Auth Token", NhentaiErrorKind.UNAUTHORIZED)
    }

    suspend fun getCurrentUser(): NhentaiResult<NhentaiUserDto> {
        val res = safeCall { api.getCurrentUser() }
        if (res is NhentaiResult.Success) {
            SecretAuthManager.updateCachedUsername(res.data.username ?: res.data.slug)
        }
        return res
    }

    suspend fun getGalleries(
        page: Int = 1,
        languageFilter: NhentaiLanguageFilter = SecretAuthManager.defaultLanguage,
        sort: NhentaiSortOption = NhentaiSortOption.NEWEST
    ): NhentaiResult<NhentaiGalleryListResponse> {
        val langToken = languageFilter.queryToken
        return when {
            langToken == null && sort == NhentaiSortOption.NEWEST -> {
                safeCall { api.getGalleries(page = page) }.filterBlacklisted()
            }
            langToken == null && sort == NhentaiSortOption.POPULAR_TODAY && page == 1 -> {
                when (val pop = safeCall { api.getPopularGalleries() }) {
                    is NhentaiResult.Success -> NhentaiResult.Success(
                        NhentaiGalleryListResponse(
                            result = applyBlacklist(pop.data),
                            numPages = 1,
                            perPage = pop.data.size.coerceAtLeast(25),
                            total = pop.data.size
                        )
                    )
                    is NhentaiResult.Error -> searchGalleries(query = "*", sort = sort, page = page, languageFilter = NhentaiLanguageFilter.ALL)
                }
            }
            else -> {
                val query = langToken ?: "*"
                searchGalleries(query = query, sort = sort, page = page, languageFilter = NhentaiLanguageFilter.ALL)
            }
        }
    }

    suspend fun searchGalleries(
        query: String,
        sort: NhentaiSortOption = NhentaiSortOption.NEWEST,
        page: Int = 1,
        languageFilter: NhentaiLanguageFilter = SecretAuthManager.defaultLanguage,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        includedArtists: Set<String> = emptySet(),
        excludedArtists: Set<String> = emptySet()
    ): NhentaiResult<NhentaiGalleryListResponse> {
        val effectiveQuery = buildSearchQuery(
            query = query,
            languageFilter = languageFilter,
            includedTags = includedTags,
            excludedTags = excludedTags,
            includedArtists = includedArtists,
            excludedArtists = excludedArtists
        )
        return safeCall {
            api.searchGalleries(query = effectiveQuery, sort = sort.apiValue, page = page)
        }.filterBlacklisted()
    }

    internal fun buildSearchQuery(
        query: String,
        languageFilter: NhentaiLanguageFilter = NhentaiLanguageFilter.ALL,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        includedArtists: Set<String> = emptySet(),
        excludedArtists: Set<String> = emptySet()
    ): String {
        val parts = mutableListOf<String>()
        val cleanQuery = query.trim()
        if (cleanQuery.isNotBlank()) parts.add(cleanQuery)
        languageFilter.queryToken?.let { token ->
            if (!cleanQuery.contains("language:", ignoreCase = true)) {
                parts.add(token)
            }
        }
        includedTags.forEach { tag -> parts.add(formatScopedToken("tag", tag, exclude = false)) }
        excludedTags.forEach { tag -> parts.add(formatScopedToken("tag", tag, exclude = true)) }
        includedArtists.forEach { artist -> parts.add(formatScopedToken("artist", artist, exclude = false)) }
        excludedArtists.forEach { artist -> parts.add(formatScopedToken("artist", artist, exclude = true)) }

        return parts.joinToString(" ").ifBlank { "*" }
    }

    private fun formatScopedToken(scope: String, rawValue: String, exclude: Boolean): String {
        val clean = rawValue.trim()
        val hasScopePrefix = clean.contains(":")
        val scoped = if (hasScopePrefix) {
            clean
        } else {
            val quoted = if (clean.contains(" ")) "\"$clean\"" else clean
            "$scope:$quoted"
        }
        return if (exclude) "-$scoped" else scoped
    }

    suspend fun getTaggedGalleries(
        tagId: Long,
        sort: NhentaiSortOption = NhentaiSortOption.NEWEST,
        page: Int = 1
    ): NhentaiResult<NhentaiGalleryListResponse> =
        safeCall { api.getTaggedGalleries(tagId = tagId, sort = sort.apiValue, page = page) }.filterBlacklisted()

    suspend fun getGalleryDetail(
        id: Long,
        forceRefresh: Boolean = false
    ): NhentaiResult<NhentaiGalleryDto> {
        if (!forceRefresh) {
            synchronized(galleryDetailCache) { galleryDetailCache[id] }?.let { cached ->
                return NhentaiResult.Success(cached)
            }
        }
        val res = safeCall { api.getGalleryDetail(id = id, include = "comments") }
        if (res is NhentaiResult.Success) {
            synchronized(galleryDetailCache) { galleryDetailCache[id] = res.data }
            SecretTagCatalogManager.recordTagsFromGallery(res.data)
            if (res.data.isFavorited == true) {
                _remoteFavoriteIdsFlow.value = _remoteFavoriteIdsFlow.value + id
            }
        }
        return res
    }

    suspend fun getRelatedGalleries(id: Long): NhentaiResult<List<NhentaiGalleryDto>> =
        when (val res = safeCall { api.getRelatedGalleries(id) }) {
            is NhentaiResult.Success -> NhentaiResult.Success(applyBlacklist(res.data.result))
            is NhentaiResult.Error -> res
        }

    suspend fun getRandomGallery(): NhentaiResult<NhentaiGalleryDto> {
        val res = safeCall { api.getRandomGallery() }
        if (res is NhentaiResult.Success) {
            synchronized(galleryDetailCache) { galleryDetailCache[res.data.id] = res.data }
        }
        return res
    }

    suspend fun getFavorites(page: Int = 1): NhentaiResult<NhentaiGalleryListResponse> {
        val res = safeCall { api.getFavorites(page = page) }
        if (res is NhentaiResult.Success) {
            val ids = res.data.result.map { it.id }.toSet()
            _remoteFavoriteIdsFlow.value = if (page <= 1) ids else (_remoteFavoriteIdsFlow.value + ids)
        }
        return res
    }

    suspend fun toggleFavorite(galleryId: Long, currentlyFavorited: Boolean? = null): NhentaiResult<Boolean> {
        val res = safeCall { api.toggleOrAddFavorite(galleryId) }
        return when (res) {
            is NhentaiResult.Success -> {
                val nextFav = res.data.favorited ?: res.data.isFavorited ?: !(currentlyFavorited ?: false)
                _remoteFavoriteIdsFlow.value = if (nextFav) {
                    _remoteFavoriteIdsFlow.value + galleryId
                } else {
                    _remoteFavoriteIdsFlow.value - galleryId
                }
                NhentaiResult.Success(nextFav)
            }
            is NhentaiResult.Error -> {
                if (currentlyFavorited == true && res.httpCode == 405) {
                    when (val del = safeCall { api.removeFavorite(galleryId) }) {
                        is NhentaiResult.Success -> {
                            _remoteFavoriteIdsFlow.value = _remoteFavoriteIdsFlow.value - galleryId
                            NhentaiResult.Success(false)
                        }
                        is NhentaiResult.Error -> del
                    }
                } else {
                    res
                }
            }
        }
    }

    suspend fun postComment(galleryId: Long, body: String): NhentaiResult<NhentaiCommentDto> {
        val res = safeCall { api.postComment(galleryId, NhentaiCommentRequest(body.trim())) }
        if (res is NhentaiResult.Success) {
            synchronized(galleryDetailCache) { galleryDetailCache.remove(galleryId) }
        }
        return res
    }

    suspend fun getBlacklistTags(): NhentaiResult<List<NhentaiTagDto>> {
        val res = safeCall { api.getBlacklist() }
        return when (res) {
            is NhentaiResult.Success -> {
                val tags = parseBlacklistTags(res.data)
                _blacklistedTagIdsFlow.value = tags.map { it.id }.toSet()
                NhentaiResult.Success(tags)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun syncBlacklistIds(): NhentaiResult<Set<Long>> = syncBlacklistIdsInternal()

    private suspend fun syncBlacklistIdsInternal(): NhentaiResult<Set<Long>> {
        if (SecretAuthManager.getNhentaiToken().isNullOrBlank()) {
            _blacklistedTagIdsFlow.value = emptySet()
            return NhentaiResult.Success(emptySet())
        }
        val res = safeCall { api.getBlacklistIds() }
        return when (res) {
            is NhentaiResult.Success -> {
                val ids = parseBlacklistIds(res.data)
                _blacklistedTagIdsFlow.value = ids
                NhentaiResult.Success(ids)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun addBlacklistTag(tagId: Long): NhentaiResult<Unit> {
        val res = safeCall { api.addBlacklistTag(NhentaiBlacklistRequest(tagId)) }
        return when (res) {
            is NhentaiResult.Success -> {
                _blacklistedTagIdsFlow.value = _blacklistedTagIdsFlow.value + tagId
                NhentaiResult.Success(Unit)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun removeBlacklistTag(tagId: Long): NhentaiResult<Unit> {
        val res = safeCall { api.removeBlacklistTag(tagId) }
        return when (res) {
            is NhentaiResult.Success -> {
                _blacklistedTagIdsFlow.value = _blacklistedTagIdsFlow.value - tagId
                NhentaiResult.Success(Unit)
            }
            is NhentaiResult.Error -> res
        }
    }

    private fun NhentaiResult<NhentaiGalleryListResponse>.filterBlacklisted(): NhentaiResult<NhentaiGalleryListResponse> {
        return when (this) {
            is NhentaiResult.Success -> NhentaiResult.Success(
                data.copy(result = applyBlacklist(data.result))
            )
            is NhentaiResult.Error -> this
        }
    }

    fun isGalleryBlacklisted(gallery: NhentaiGalleryDto): Boolean {
        if (gallery.blacklisted == true) return true
        val blocked = _blacklistedTagIdsFlow.value
        if (blocked.isEmpty()) return false
        @Suppress("USELESS_ELVIS")
        val tags = gallery.tags ?: emptyList()
        @Suppress("USELESS_ELVIS")
        val tagIds = gallery.tagIds ?: emptyList()
        return tags.any { it.id in blocked } || tagIds.any { it in blocked }
    }

    private fun applyBlacklist(list: List<NhentaiGalleryDto>): List<NhentaiGalleryDto> {
        if (SecretAuthManager.blurBlacklistedInsteadOfHide) return list
        return list.filterNot { isGalleryBlacklisted(it) }
    }

    suspend fun getRandomFavoriteId(): NhentaiResult<Long> {
        return when (val res = safeCall { api.getRandomFavorite() }) {
            is NhentaiResult.Success -> {
                val elem = res.data
                val id = when {
                    elem.isJsonPrimitive && elem.asJsonPrimitive.isNumber -> elem.asLong
                    elem.isJsonObject -> {
                        val obj = elem.asJsonObject
                        obj.get("id")?.takeIf { it.isJsonPrimitive }?.asLong
                            ?: obj.get("gallery_id")?.takeIf { it.isJsonPrimitive }?.asLong
                    }
                    else -> null
                }
                if (id != null && id > 0L) NhentaiResult.Success(id)
                else NhentaiResult.Error("Danh sách yêu thích trên tài khoản đang trống")
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun getGalleryDownloadUrl(galleryId: Long): NhentaiResult<NhentaiDownloadResponse> =
        safeCall { api.getGalleryDownloadUrl(galleryId) }

    suspend fun searchTagsServer(type: String?, query: String, limit: Int = 30): NhentaiResult<List<NhentaiTagDto>> {
        val res = safeCall { api.searchTags(NhentaiTagSearchRequest(type = type, query = query, limit = limit)) }
        return when (res) {
            is NhentaiResult.Success -> NhentaiResult.Success(parseTagListElement(res.data))
            is NhentaiResult.Error -> res
        }
    }

    suspend fun getTagsByIds(ids: List<Long>): NhentaiResult<List<NhentaiTagDto>> {
        val distinct = ids.filter { it > 0L }.distinct().take(100)
        if (distinct.isEmpty()) return NhentaiResult.Success(emptyList())
        val res = safeCall { api.getTagsByIds(distinct.joinToString(",")) }
        return when (res) {
            is NhentaiResult.Success -> NhentaiResult.Success(parseTagListElement(res.data))
            is NhentaiResult.Error -> res
        }
    }

    suspend fun getGalleryComments(galleryId: Long, page: Int = 1): NhentaiResult<List<NhentaiCommentDto>> {
        val res = safeCall { api.getGalleryComments(galleryId = galleryId, page = page, perPage = 25) }
        return when (res) {
            is NhentaiResult.Success -> {
                val elem = res.data
                val arr = when {
                    elem.isJsonArray -> elem.asJsonArray
                    elem.isJsonObject -> elem.asJsonObject.safeJsonArray("result")
                        ?: elem.asJsonObject.safeJsonArray("comments")
                    else -> null
                }
                val parsed = arr?.mapNotNull {
                    runCatching { gson.fromJson(it, NhentaiCommentDto::class.java) }.getOrNull()
                } ?: emptyList()
                NhentaiResult.Success(parsed)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun deleteComment(commentId: Long, galleryId: Long? = null): NhentaiResult<Unit> {
        val res = safeCall { api.deleteComment(commentId) }
        return when (res) {
            is NhentaiResult.Success -> {
                if (galleryId != null) synchronized(galleryDetailCache) { galleryDetailCache.remove(galleryId) }
                NhentaiResult.Success(Unit)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun flagComment(commentId: Long, category: String, reason: String): NhentaiResult<Unit> {
        val res = safeCall { api.flagComment(commentId, NhentaiFlagCommentRequest(category, reason)) }
        return when (res) {
            is NhentaiResult.Success -> NhentaiResult.Success(Unit)
            is NhentaiResult.Error -> res
        }
    }

    suspend fun getPublicUserProfile(userId: Long, slug: String): NhentaiResult<NhentaiPublicUserProfileDto> =
        safeCall { api.getPublicUserProfile(userId, slug.ifBlank { "user" }) }

    suspend fun getGallerySuggestions(galleryId: Long): NhentaiResult<List<NhentaiSuggestionDto>> {
        val res = safeCall { api.getGallerySuggestions(galleryId) }
        return when (res) {
            is NhentaiResult.Success -> {
                val elem = res.data
                val arr = when {
                    elem.isJsonArray -> elem.asJsonArray
                    elem.isJsonObject -> elem.asJsonObject.safeJsonArray("result")
                        ?: elem.asJsonObject.safeJsonArray("suggestions")
                    else -> null
                }
                val list = arr?.mapNotNull {
                    runCatching { gson.fromJson(it, NhentaiSuggestionDto::class.java) }.getOrNull()
                } ?: emptyList()
                NhentaiResult.Success(list)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun voteSuggestion(galleryId: Long, suggestionId: String, vote: Int): NhentaiResult<NhentaiSuggestionDto> =
        safeCall { api.voteSuggestion(galleryId, suggestionId, NhentaiSuggestionVoteRequest(vote)) }

    suspend fun getApiKeys(): NhentaiResult<List<NhentaiApiKeyDto>> {
        val res = safeCall { api.getApiKeys() }
        return when (res) {
            is NhentaiResult.Success -> {
                val elem = res.data
                val arr = when {
                    elem.isJsonArray -> elem.asJsonArray
                    elem.isJsonObject -> elem.asJsonObject.safeJsonArray("keys")
                        ?: elem.asJsonObject.safeJsonArray("result")
                    else -> null
                }
                val list = arr?.mapNotNull {
                    runCatching { gson.fromJson(it, NhentaiApiKeyDto::class.java) }.getOrNull()
                } ?: emptyList()
                NhentaiResult.Success(list)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun createApiKey(name: String, purpose: String = "reader"): NhentaiResult<NhentaiApiKeyDto> =
        safeCall { api.createApiKey(NhentaiCreateApiKeyRequest(name = name, purpose = purpose)) }

    suspend fun revokeApiKey(keyId: String): NhentaiResult<Unit> =
        when (val res = safeCall { api.revokeApiKey(keyId) }) {
            is NhentaiResult.Success -> NhentaiResult.Success(Unit)
            is NhentaiResult.Error -> res
        }

    suspend fun getAuthSessions(): NhentaiResult<List<NhentaiSessionDto>> {
        val res = safeCall { api.getAuthSessions() }
        return when (res) {
            is NhentaiResult.Success -> {
                val elem = res.data
                val arr = when {
                    elem.isJsonArray -> elem.asJsonArray
                    elem.isJsonObject -> elem.asJsonObject.safeJsonArray("sessions")
                        ?: elem.asJsonObject.safeJsonArray("result")
                    else -> null
                }
                val list = arr?.mapNotNull {
                    runCatching { gson.fromJson(it, NhentaiSessionDto::class.java) }.getOrNull()
                } ?: emptyList()
                NhentaiResult.Success(list)
            }
            is NhentaiResult.Error -> res
        }
    }

    suspend fun revokeSession(sessionId: String): NhentaiResult<Unit> =
        when (val res = safeCall { api.revokeSession(sessionId) }) {
            is NhentaiResult.Success -> NhentaiResult.Success(Unit)
            is NhentaiResult.Error -> res
        }

    suspend fun logoutAllSessions(): NhentaiResult<Unit> =
        when (val res = safeCall { api.logoutAllSessions() }) {
            is NhentaiResult.Success -> NhentaiResult.Success(Unit)
            is NhentaiResult.Error -> res
        }

    private fun parseTagListElement(elem: JsonElement): List<NhentaiTagDto> {
        val array = when {
            elem.isJsonArray -> elem.asJsonArray
            elem.isJsonObject -> {
                val obj = elem.asJsonObject
                obj.safeJsonArray("tags")
                    ?: obj.safeJsonArray("result")
                    ?: obj.safeJsonArray("data")
            }
            else -> null
        } ?: return emptyList()

        return array.mapNotNull { item ->
            runCatching { gson.fromJson(item, NhentaiTagDto::class.java) }.getOrNull()
        }
    }

    private fun JsonObject.safeJsonArray(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    internal fun parseBlacklistTags(elem: JsonElement): List<NhentaiTagDto> {
        val array = when {
            elem.isJsonArray -> elem.asJsonArray
            elem.isJsonObject -> {
                val obj = elem.asJsonObject
                obj.safeJsonArray("tags")
                    ?: obj.safeJsonArray("result")
                    ?: obj.safeJsonArray("data")
            }
            else -> null
        } ?: return emptyList()

        return array.mapNotNull { item ->
            runCatching { gson.fromJson(item, NhentaiTagDto::class.java) }.getOrNull()
        }
    }

    internal fun parseBlacklistIds(elem: JsonElement): Set<Long> {
        val array = when {
            elem.isJsonArray -> elem.asJsonArray
            elem.isJsonObject -> {
                val obj = elem.asJsonObject
                obj.safeJsonArray("ids")
                    ?: obj.safeJsonArray("tag_ids")
                    ?: obj.safeJsonArray("result")
            }
            else -> null
        } ?: return emptySet()

        return array.mapNotNull { item ->
            runCatching { item.asLong }.getOrNull()
        }.toSet()
    }
}
