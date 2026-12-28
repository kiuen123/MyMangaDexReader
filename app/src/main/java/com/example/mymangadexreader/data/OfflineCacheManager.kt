package com.example.mymangadexreader.data

import android.content.Context
import com.example.mymangadexreader.data.api.MangaDetailResponse
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.CachedChaptersEntity
import com.example.mymangadexreader.data.local.CachedMangaEntity
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.ChapterListResponse
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.buildCoverUrl
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal fun MangaData.genreNames(): List<String> =
    attributes.tags?.mapNotNull { it.attributes?.getName() }.orEmpty()

internal fun MangaData.coverUrl(): String? =
    relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName?.let { buildCoverUrl(id, it, 512) }

object OfflineCacheManager {
    private const val CACHE_RETENTION_MS = 60L * 24L * 60L * 60L * 1000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var db: AppDatabase? = null
    private val gson = Gson()

    fun init(context: Context) {
        if (db == null) {
            val database = AppDatabase.getInstance(context)
            db = database
            val cutoff = System.currentTimeMillis() - CACHE_RETENTION_MS
            scope.launch {
                try {
                    database.offlineCacheDao().deleteMangaBefore(cutoff)
                    database.offlineCacheDao().deleteChaptersBefore(cutoff)
                } catch (_: Exception) {
                }
            }
        }
    }

    suspend fun cacheMangaDetail(response: MangaDetailResponse) {
        val database = db ?: return
        try {
            database.offlineCacheDao().upsertManga(
                CachedMangaEntity(
                    mangaId = response.data.id,
                    json = gson.toJson(response)
                )
            )
        } catch (_: Exception) {
        }
    }

    suspend fun getCachedMangaDetail(mangaId: String): MangaDetailResponse? {
        val database = db ?: return null
        return try {
            val entity = database.offlineCacheDao().getManga(mangaId) ?: return null
            gson.fromJson(entity.json, MangaDetailResponse::class.java)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun cacheChapters(mangaId: String, langCode: String, chapters: List<ChapterData>) {
        val database = db ?: return
        try {
            database.offlineCacheDao().upsertChapters(
                CachedChaptersEntity(
                    cacheKey = "$mangaId:$langCode",
                    mangaId = mangaId,
                    langCode = langCode,
                    json = gson.toJson(chapters)
                )
            )
        } catch (_: Exception) {
        }
    }

    suspend fun getCachedChapters(mangaId: String, langCode: String): ChapterListResponse? {
        val database = db ?: return null
        val entity = database.offlineCacheDao().getChapters("$mangaId:$langCode") ?: return null
        return try {
            val type = object : TypeToken<List<ChapterData>>() {}.type
            val list: List<ChapterData> = gson.fromJson(entity.json, type) ?: emptyList()
            ChapterListResponse(
                result = "ok",
                data = list,
                limit = list.size,
                offset = 0,
                total = list.size
            )
        } catch (_: Exception) {
            null
        }
    }
}
