package com.example.mymangadexreader.data.secret

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class SecretCatalogSyncState(
    val isSyncing: Boolean = false,
    val currentTypeLabel: String = "",
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val savedInCurrentRun: Int = 0,
    val error: String? = null,
    val lastSyncedAt: Long = 0L
)

/**
 * Manages local Room persistence and rate-limit-aware syncing of nHentai tags and artists
 * via GET /api/v2/tags/{tag_type}.
 */
object SecretTagCatalogManager {
    private const val PAGE_SIZE = 100
    private const val KEY_LAST_SYNCED_AT = "secret_catalog_last_synced_at"
    private const val KEY_TAGS_FULLY_SEEDED = "secret_catalog_tags_fully_seeded"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var dao: SecretTagDao? = null
    private var syncJob: Job? = null

    private val _tagsFlow = MutableStateFlow<List<String>>(emptyList())
    val tagsFlow: StateFlow<List<String>> = _tagsFlow.asStateFlow()

    private val _artistsFlow = MutableStateFlow<List<String>>(emptyList())
    val artistsFlow: StateFlow<List<String>> = _artistsFlow.asStateFlow()

    private val _tagCountFlow = MutableStateFlow(0)
    val tagCountFlow: StateFlow<Int> = _tagCountFlow.asStateFlow()

    private val _artistCountFlow = MutableStateFlow(0)
    val artistCountFlow: StateFlow<Int> = _artistCountFlow.asStateFlow()

    private val _syncStateFlow = MutableStateFlow(SecretCatalogSyncState())
    val syncStateFlow: StateFlow<SecretCatalogSyncState> = _syncStateFlow.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (dao != null) return
        val database = SecretCatalogDatabase.getInstance(context)
        val tagDao = database.secretTagDao()
        dao = tagDao

        val lastSync = SecretAuthManager.getSharedPrefs()?.getLong(KEY_LAST_SYNCED_AT, 0L) ?: 0L
        _syncStateFlow.value = _syncStateFlow.value.copy(lastSyncedAt = lastSync)

        tagDao.observeByType("tag")
            .onEach { list ->
                _tagsFlow.value = list.map { it.name.lowercase() }.distinct()
                _tagCountFlow.value = list.size
            }
            .launchIn(scope)

        tagDao.observeByType("artist")
            .onEach { list ->
                _artistsFlow.value = list.map { it.name.lowercase() }.distinct()
                _artistCountFlow.value = list.size
            }
            .launchIn(scope)
    }

    fun seedInitialIfEmpty() {
        val tagDao = dao ?: return
        if (_syncStateFlow.value.isSyncing) return
        syncJob = scope.launch {
            val prefs = SecretAuthManager.getSharedPrefs()
            val tagsFullySeeded = prefs?.getBoolean(KEY_TAGS_FULLY_SEEDED, false) ?: false
            val artistCount = tagDao.countByType("artist")
            if (tagsFullySeeded && artistCount > 0) return@launch

            var totalSaved = 0
            _syncStateFlow.value = SecretCatalogSyncState(
                isSyncing = true,
                currentTypeLabel = "Tag",
                currentPage = 0,
                totalPages = 0,
                savedInCurrentRun = 0,
                error = null,
                lastSyncedAt = _syncStateFlow.value.lastSyncedAt
            )
            try {
                val hasKey = !SecretAuthManager.getNhentaiToken().isNullOrBlank()
                val paceDelayMs = if (hasKey) 2_100L else 4_100L

                if (artistCount == 0) {
                    fetchAndSavePage(tagDao, "artist", 1)
                }

                if (!tagsFullySeeded) {
                    var page = 1
                    var maxPages = 1
                    while (page <= maxPages) {
                        val resp = fetchWithRateLimitRetry(tagDao, "tag", page)
                            ?: throw IllegalStateException("Không thể tải Tag trang $page")
                        maxPages = resp.numPages.coerceAtLeast(1)
                        totalSaved += resp.result.size
                        _syncStateFlow.value = _syncStateFlow.value.copy(
                            currentTypeLabel = "Tag",
                            currentPage = page,
                            totalPages = maxPages,
                            savedInCurrentRun = totalSaved
                        )
                        page++
                        if (page <= maxPages) {
                            delay(paceDelayMs)
                        }
                    }
                    prefs?.edit()?.putBoolean(KEY_TAGS_FULLY_SEEDED, true)?.apply()
                }

                _syncStateFlow.value = _syncStateFlow.value.copy(
                    isSyncing = false,
                    currentTypeLabel = "",
                    savedInCurrentRun = totalSaved
                )
            } catch (e: CancellationException) {
                _syncStateFlow.value = _syncStateFlow.value.copy(
                    isSyncing = false,
                    currentTypeLabel = ""
                )
            } catch (e: Exception) {
                _syncStateFlow.value = _syncStateFlow.value.copy(
                    isSyncing = false,
                    currentTypeLabel = "",
                    error = e.localizedMessage
                )
            }
        }
    }

    fun startFullManualSync() {
        val tagDao = dao ?: return
        if (_syncStateFlow.value.isSyncing) return

        syncJob = scope.launch {
            var totalSaved = 0
            _syncStateFlow.value = SecretCatalogSyncState(
                isSyncing = true,
                currentTypeLabel = "Tag",
                currentPage = 0,
                totalPages = 0,
                savedInCurrentRun = 0,
                error = null,
                lastSyncedAt = _syncStateFlow.value.lastSyncedAt
            )
            try {
                val hasKey = !SecretAuthManager.getNhentaiToken().isNullOrBlank()
                val paceDelayMs = if (hasKey) 2_100L else 4_100L

                for ((type, label) in listOf("tag" to "Tag", "artist" to "Tác giả")) {
                    var page = 1
                    var maxPages = 1
                    while (page <= maxPages) {
                        val resp = fetchWithRateLimitRetry(tagDao, type, page)
                        if (resp == null) {
                            throw IllegalStateException("Không thể tải $label trang $page")
                        }
                        maxPages = resp.numPages.coerceAtLeast(1)
                        totalSaved += resp.result.size
                        _syncStateFlow.value = _syncStateFlow.value.copy(
                            currentTypeLabel = label,
                            currentPage = page,
                            totalPages = maxPages,
                            savedInCurrentRun = totalSaved
                        )
                        page++
                        if (page <= maxPages) {
                            delay(paceDelayMs)
                        }
                    }
                }

                val now = System.currentTimeMillis()
                SecretAuthManager.getSharedPrefs()?.edit()
                    ?.putLong(KEY_LAST_SYNCED_AT, now)
                    ?.putBoolean(KEY_TAGS_FULLY_SEEDED, true)
                    ?.apply()
                _syncStateFlow.value = SecretCatalogSyncState(
                    isSyncing = false,
                    savedInCurrentRun = totalSaved,
                    lastSyncedAt = now
                )
            } catch (e: CancellationException) {
                _syncStateFlow.value = _syncStateFlow.value.copy(
                    isSyncing = false,
                    currentTypeLabel = "",
                    error = "Đã dừng đồng bộ (đã lưu $totalSaved mục)"
                )
            } catch (e: Exception) {
                _syncStateFlow.value = _syncStateFlow.value.copy(
                    isSyncing = false,
                    currentTypeLabel = "",
                    error = e.localizedMessage ?: "Lỗi đồng bộ danh sách"
                )
            }
        }
    }

    fun cancelSync() {
        syncJob?.cancel()
        syncJob = null
    }

    private suspend fun fetchWithRateLimitRetry(
        tagDao: SecretTagDao,
        type: String,
        page: Int
    ): NhentaiTagPaginatedResponse? {
        repeat(3) { attempt ->
            val resp = NhentaiNetworkClient.apiService.getTagsByType(
                tagType = type,
                sort = "popular",
                page = page,
                perPage = PAGE_SIZE
            )
            if (resp.isSuccessful && resp.body() != null) {
                val body = resp.body()!!
                saveDtos(tagDao, type, body.result)
                return body
            }
            if (resp.code() == 429 && attempt < 2) {
                val retryAfterSec = resp.headers()["Retry-After"]?.toLongOrNull() ?: 15L
                delay((retryAfterSec.coerceIn(5L, 60L)) * 1000L)
            } else {
                throw IllegalStateException("HTTP ${resp.code()} khi tải $type trang $page")
            }
        }
        return null
    }

    private suspend fun fetchAndSavePage(
        tagDao: SecretTagDao,
        type: String,
        page: Int
    ) {
        val resp = NhentaiNetworkClient.apiService.getTagsByType(
            tagType = type,
            sort = "popular",
            page = page,
            perPage = PAGE_SIZE
        )
        val body = resp.body()
        if (resp.isSuccessful && body != null) {
            saveDtos(tagDao, type, body.result)
        }
    }

    private suspend fun saveDtos(tagDao: SecretTagDao, fallbackType: String, dtos: List<NhentaiTagDto>) {
        if (dtos.isEmpty()) return
        val now = System.currentTimeMillis()
        val entities = dtos.mapNotNull { dto ->
            val cleanName = dto.name.trim()
            if (dto.id <= 0L || cleanName.isBlank()) return@mapNotNull null
            SecretTagEntity(
                id = dto.id,
                type = (dto.type ?: fallbackType).lowercase(),
                name = cleanName,
                slug = dto.slug ?: cleanName.lowercase().replace(" ", "-"),
                count = dto.count,
                updatedAt = now
            )
        }
        if (entities.isNotEmpty()) {
            tagDao.upsertAll(entities)
        }
    }

    fun recordTagsFromGallery(gallery: NhentaiGalleryDto) {
        val tagDao = dao ?: return
        val relevant = gallery.tags.filter {
            it.type.equals("tag", ignoreCase = true) || it.type.equals("artist", ignoreCase = true)
        }
        if (relevant.isEmpty()) return
        scope.launch {
            val now = System.currentTimeMillis()
            val entities = relevant.mapNotNull { dto ->
                val cleanName = dto.name.trim()
                val t = dto.type?.lowercase() ?: return@mapNotNull null
                if (dto.id <= 0L || cleanName.isBlank()) return@mapNotNull null
                SecretTagEntity(
                    id = dto.id,
                    type = t,
                    name = cleanName,
                    slug = dto.slug ?: cleanName.lowercase().replace(" ", "-"),
                    count = dto.count,
                    updatedAt = now
                )
            }
            if (entities.isNotEmpty()) {
                tagDao.upsertAll(entities)
            }
        }
    }

    fun clearCatalog() {
        cancelSync()
        val tagDao = dao ?: return
        scope.launch {
            tagDao.clearAll()
            SecretAuthManager.getSharedPrefs()?.edit()
                ?.remove(KEY_LAST_SYNCED_AT)
                ?.remove(KEY_TAGS_FULLY_SEEDED)
                ?.apply()
            _syncStateFlow.value = SecretCatalogSyncState()
        }
    }
}
