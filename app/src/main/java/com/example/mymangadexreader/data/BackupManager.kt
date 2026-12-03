package com.example.mymangadexreader.data

import android.content.Context
import android.net.Uri
import com.example.mymangadexreader.ui.theme.ThemePreference
import com.google.gson.Gson
import com.google.gson.GsonBuilder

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
    val themeMode: String = AppThemeMode.SYSTEM.name,
    val languageCode: String = "vi",
    val contentRatings: List<String> = listOf("safe", "suggestive", "erotica")
)

data class BackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val preferences: BackupPreferencesData = BackupPreferencesData(),
    val historyEntries: List<ReadingHistoryEntry> = emptyList(),
    val readChapterIds: List<String> = emptyList(),
    val chapterPages: Map<String, Int> = emptyMap()
)

object BackupManager {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun exportToJson(): String {
        val payload = BackupPayload(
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
                themeMode = AppPreferences.themeMode,
                languageCode = AppPreferences.languageCode,
                contentRatings = AppPreferences.contentRatings.toList()
            ),
            historyEntries = ReadingHistoryManager.entriesFlow.value,
            readChapterIds = ReadingHistoryManager.readChapterIdsFlow.value.toList(),
            chapterPages = ReadingHistoryManager.getChapterPagesSnapshot()
        )
        return gson.toJson(payload)
    }

    fun importFromJson(json: String): Result<Int> {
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
            Result.success(payload.historyEntries.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportToUri(context: Context, uri: Uri): Result<Unit> {
        return try {
            val json = exportToJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: return Result.failure(IllegalStateException("Không thể ghi tệp"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun importFromUri(context: Context, uri: Uri): Result<Int> {
        return try {
            val json = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: return Result.failure(IllegalStateException("Không thể đọc tệp"))
            importFromJson(json)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
