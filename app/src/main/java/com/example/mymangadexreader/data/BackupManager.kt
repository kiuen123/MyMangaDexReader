package com.example.mymangadexreader.data

import android.content.Context
import android.net.Uri
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.MangaReaderSettingsEntity
import com.example.mymangadexreader.data.local.PageBookmarkEntity
import com.example.mymangadexreader.data.local.ReadingStatsSessionEntity
import com.example.mymangadexreader.ui.theme.ThemePreference
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

data class BackupPreferencesData(
    val readingMode: String = "SCROLL",
    val readingDirection: String = "LTR",
    val dataSaver: Boolean = false,
    val keepScreenOn: Boolean = false,
    val volumeKeyNavigation: Boolean = true,
    val doublePageSpread: Boolean = false,
    val blueLightFilter: Boolean = false,
    val autoDeleteOfflineAfterRead: Boolean = false,
    val syncReadingMarkers: Boolean = true,
    val autoCropBorders: Boolean = false,
    val autoDownloadNewChapters: Boolean = false,
    val downloadWifiOnly: Boolean = true,
    val downloadChargingOnly: Boolean = false,
    val appLockEnabled: Boolean = false,
    val hideInRecents: Boolean = false,
    val themeMode: String = AppThemeMode.SYSTEM.name,
    val languageCode: String = "vi",
    val contentRatings: List<String> = listOf("safe", "suggestive", "erotica")
)

data class BackupPayload(
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: BackupPreferencesData = BackupPreferencesData(),
    val historyEntries: List<ReadingHistoryEntry> = emptyList(),
    val readChapterIds: List<String> = emptyList(),
    val chapterPages: Map<String, Int> = emptyMap(),
    val searchHistory: List<String> = emptyList(),
    val savedFilterPresets: List<SavedFilterPreset> = emptyList(),
    val mangaReaderSettings: List<MangaReaderSettingsEntity> = emptyList(),
    val readingStatsSessions: List<ReadingStatsSessionEntity> = emptyList(),
    val pageBookmarks: List<PageBookmarkEntity> = emptyList()
)

object BackupManager {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun exportToJson(context: Context? = null): String {
        val db = context?.let { AppDatabase.getInstance(it) }
        val mangaSettings = db?.let {
            runBlocking { it.mangaReaderSettingsDao().getAll() }
        } ?: emptyList()
        val statsSessions = db?.let {
            runBlocking { it.readingStatsDao().getAll() }
        } ?: emptyList()
        val pageBookmarks = db?.let {
            runBlocking { it.pageBookmarkDao().getAll() }
        } ?: emptyList()

        val payload = BackupPayload(
            version = 2,
            preferences = BackupPreferencesData(
                readingMode = AppPreferences.readingMode,
                readingDirection = AppPreferences.readingDirection,
                dataSaver = AppPreferences.dataSaver,
                keepScreenOn = AppPreferences.keepScreenOn,
                volumeKeyNavigation = AppPreferences.volumeKeyNavigation,
                doublePageSpread = AppPreferences.doublePageSpread,
                blueLightFilter = AppPreferences.blueLightFilter,
                autoDeleteOfflineAfterRead = AppPreferences.autoDeleteOfflineAfterRead,
                syncReadingMarkers = AppPreferences.syncReadingMarkers,
                autoCropBorders = AppPreferences.autoCropBorders,
                autoDownloadNewChapters = AppPreferences.autoDownloadNewChapters,
                downloadWifiOnly = AppPreferences.downloadWifiOnly,
                downloadChargingOnly = AppPreferences.downloadChargingOnly,
                appLockEnabled = AppPreferences.appLockEnabled,
                hideInRecents = AppPreferences.hideInRecents,
                themeMode = AppPreferences.themeMode,
                languageCode = AppPreferences.languageCode,
                contentRatings = AppPreferences.contentRatings.toList()
            ),
            historyEntries = ReadingHistoryManager.entriesFlow.value,
            readChapterIds = ReadingHistoryManager.readChapterIdsFlow.value.toList(),
            chapterPages = ReadingHistoryManager.getChapterPagesSnapshot(),
            searchHistory = SearchFilterManager.searchHistoryFlow.value,
            savedFilterPresets = SearchFilterManager.savedPresetsFlow.value,
            mangaReaderSettings = mangaSettings,
            readingStatsSessions = statsSessions,
            pageBookmarks = pageBookmarks
        )
        return gson.toJson(payload)
    }

    fun importFromJson(json: String, context: Context? = null): Result<Int> {
        return try {
            val payload = gson.fromJson(json, BackupPayload::class.java)
                ?: return Result.failure(IllegalArgumentException("Tệp sao lưu không hợp lệ"))

            val p = payload.preferences
            AppPreferences.readingMode = p.readingMode
            AppPreferences.readingDirection = p.readingDirection
            AppPreferences.dataSaver = p.dataSaver
            AppPreferences.keepScreenOn = p.keepScreenOn
            AppPreferences.volumeKeyNavigation = p.volumeKeyNavigation
            AppPreferences.doublePageSpread = p.doublePageSpread
            AppPreferences.blueLightFilter = p.blueLightFilter
            AppPreferences.autoDeleteOfflineAfterRead = p.autoDeleteOfflineAfterRead
            AppPreferences.syncReadingMarkers = p.syncReadingMarkers
            AppPreferences.autoCropBorders = p.autoCropBorders
            AppPreferences.autoDownloadNewChapters = p.autoDownloadNewChapters
            AppPreferences.downloadWifiOnly = p.downloadWifiOnly
            AppPreferences.downloadChargingOnly = p.downloadChargingOnly
            AppPreferences.appLockEnabled = p.appLockEnabled
            AppPreferences.hideInRecents = p.hideInRecents
            AppPreferences.contentRatings = p.contentRatings.toSet()

            val theme = try {
                AppThemeMode.valueOf(p.themeMode)
            } catch (_: IllegalArgumentException) {
                AppThemeMode.SYSTEM
            }
            ThemePreference.setThemeMode(theme)
            LanguagePreference.setLanguage(LanguagePreference.findByCode(p.languageCode))

            ReadingHistoryManager.restoreFromBackup(
                entries = payload.historyEntries,
                readChapterIds = payload.readChapterIds.toSet(),
                restoredChapterPages = payload.chapterPages
            )

            // v2 fields (empty on v1 backups -> safely merged)
            if (payload.searchHistory.isNotEmpty() || payload.savedFilterPresets.isNotEmpty()) {
                val mergedHistory = (payload.searchHistory + SearchFilterManager.searchHistoryFlow.value).distinct()
                val mergedPresets = (payload.savedFilterPresets + SearchFilterManager.savedPresetsFlow.value).distinctBy { it.id }
                SearchFilterManager.replaceAll(mergedHistory, mergedPresets)
            }
            val db = context?.let { AppDatabase.getInstance(it) }
            if (db != null) {
                runBlocking {
                    if (payload.mangaReaderSettings.isNotEmpty()) {
                        db.mangaReaderSettingsDao().upsertAll(payload.mangaReaderSettings)
                    }
                    if (payload.readingStatsSessions.isNotEmpty()) {
                        val dao = db.readingStatsDao()
                        dao.insertAll(sessionsToRestore(dao.getAll(), payload.readingStatsSessions))
                    }
                    if (payload.pageBookmarks.isNotEmpty()) {
                        db.pageBookmarkDao().insertMissing(payload.pageBookmarks)
                    }
                }
            }

            Result.success(payload.historyEntries.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // NonCancellable: leaving the screen must not leave a half-written file or a half-restored backup.
    suspend fun exportToUri(context: Context, uri: Uri): Result<Unit> = withContext(NonCancellable + Dispatchers.IO) {
        try {
            val json = exportToJson(context)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: return@withContext Result.failure(IllegalStateException("Không thể ghi tệp"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<Int> = withContext(NonCancellable + Dispatchers.IO) {
        try {
            val json = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext Result.failure(IllegalStateException("Không thể đọc tệp"))
            importFromJson(json, context)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
