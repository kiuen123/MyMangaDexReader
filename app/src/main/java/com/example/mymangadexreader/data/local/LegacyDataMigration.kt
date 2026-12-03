package com.example.mymangadexreader.data.local

import android.content.Context
import androidx.room.withTransaction
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.SavedFilterPreset
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

object LegacyDataMigration {
    private const val MIGRATION_PREFS = "room_migration_prefs"
    private const val KEY_MIGRATED_V1 = "migrated_to_room_v1"

    private const val LEGACY_HISTORY_PREFS = "reading_history"
    private const val KEY_ENTRIES = "entries"
    private const val KEY_READ_CHAPTERS = "read_chapters"
    private const val KEY_CHAPTER_PAGES = "chapter_pages"

    private const val LEGACY_SEARCH_PREFS = "search_filter_prefs"
    private const val KEY_HISTORY = "search_history"
    private const val KEY_PRESETS = "saved_presets"

    private val gson = Gson()

    suspend fun migrateIfNeeded(context: Context, db: AppDatabase) {
        val migrationPrefs = context.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
        if (migrationPrefs.getBoolean(KEY_MIGRATED_V1, false)) return

        val historyPrefs = context.getSharedPreferences(LEGACY_HISTORY_PREFS, Context.MODE_PRIVATE)
        val searchPrefs = context.getSharedPreferences(LEGACY_SEARCH_PREFS, Context.MODE_PRIVATE)

        val entries = parseEntries(historyPrefs.getString(KEY_ENTRIES, null))
        val readChapterIds = parseStringList(historyPrefs.getString(KEY_READ_CHAPTERS, null))
        val chapterPages = parseChapterPages(historyPrefs.getString(KEY_CHAPTER_PAGES, null))
        val searchHistory = parseStringList(searchPrefs.getString(KEY_HISTORY, null))
        val presets = parsePresets(searchPrefs.getString(KEY_PRESETS, null))
        val downloads = scanLegacyDownloads(context)

        db.withTransaction {
            if (entries.isNotEmpty()) {
                db.readingHistoryDao().upsertAll(entries.map { ReadingHistoryEntity.fromModel(it) })
            }
            if (readChapterIds.isNotEmpty()) {
                db.readChapterDao().insertAll(readChapterIds.map { ReadChapterEntity(chapterId = it) })
            }
            if (chapterPages.isNotEmpty()) {
                db.chapterPageProgressDao().upsertAll(
                    chapterPages.map { (id, page) -> ChapterPageProgressEntity(chapterId = id, currentPage = page) }
                )
            }
            if (searchHistory.isNotEmpty()) {
                val now = System.currentTimeMillis()
                db.searchFilterDao().upsertSearchQueries(
                    searchHistory.mapIndexed { idx, q ->
                        SearchHistoryEntity(query = q, searchedAt = now - idx)
                    }
                )
            }
            if (presets.isNotEmpty()) {
                db.searchFilterDao().upsertPresets(
                    presets.map { p ->
                        SavedFilterPresetEntity(
                            id = p.id,
                            name = p.name,
                            statusesJson = gson.toJson(p.statuses),
                            includedTagIdsJson = gson.toJson(p.includedTagIds),
                            excludedTagIdsJson = gson.toJson(p.excludedTagIds),
                            originalLanguagesJson = gson.toJson(p.originalLanguages),
                            demographicsJson = gson.toJson(p.demographics),
                            sortOption = p.sortOption
                        )
                    }
                )
            }
            if (downloads.isNotEmpty()) {
                db.downloadedChapterDao().upsertAll(
                    downloads.map { info ->
                        DownloadedChapterEntity(
                            chapterId = info.chapterId,
                            mangaId = info.mangaId,
                            mangaTitle = info.mangaTitle,
                            chapterTitle = info.chapterTitle,
                            pageCount = info.pageCount,
                            totalBytes = info.totalBytes,
                            downloadedAt = info.downloadedAt,
                            status = "COMPLETED",
                            downloadedPages = info.pageCount
                        )
                    }
                )
            }
        }

        // Only mark migrated & clear legacy prefs after transaction succeeds
        migrationPrefs.edit().putBoolean(KEY_MIGRATED_V1, true).apply()
        historyPrefs.edit().clear().apply()
        searchPrefs.edit().clear().apply()
    }

    private fun parseEntries(json: String?): List<ReadingHistoryEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<ReadingHistoryEntry>>() {}.type
            gson.fromJson<List<ReadingHistoryEntry>>(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseStringList(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseChapterPages(json: String?): Map<String, Int> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, Int>>() {}.type
            gson.fromJson<Map<String, Int>>(json, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parsePresets(json: String?): List<SavedFilterPreset> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<SavedFilterPreset>>() {}.type
            gson.fromJson<List<SavedFilterPreset>>(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun scanLegacyDownloads(context: Context): List<DownloadedChapterInfo> {
        val baseDir = File(context.applicationContext.filesDir, "downloads")
        if (!baseDir.exists()) return emptyList()
        val result = mutableListOf<DownloadedChapterInfo>()
        baseDir.listFiles()?.forEach { dir ->
            if (dir.isDirectory) {
                val meta = File(dir, "metadata.json")
                if (meta.exists()) {
                    try {
                        val info = gson.fromJson(meta.readText(), DownloadedChapterInfo::class.java)
                        if (info != null && info.chapterId.isNotBlank()) {
                            result.add(info)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return result
    }
}
