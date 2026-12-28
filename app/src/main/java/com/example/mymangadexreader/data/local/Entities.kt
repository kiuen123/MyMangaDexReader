package com.example.mymangadexreader.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.ReadingHistoryEntry

@Entity(tableName = "reading_history")
data class ReadingHistoryEntity(
    @PrimaryKey val mangaId: String,
    val mangaTitle: String,
    val coverUrl: String?,
    val chapterId: String,
    val chapterTitle: String,
    val currentPage: Int,
    val totalPages: Int,
    val lastReadAt: Long
) {
    fun toModel() = ReadingHistoryEntry(
        mangaId = mangaId,
        mangaTitle = mangaTitle,
        coverUrl = coverUrl,
        chapterId = chapterId,
        chapterTitle = chapterTitle,
        currentPage = currentPage,
        totalPages = totalPages,
        lastReadAt = lastReadAt
    )

    companion object {
        fun fromModel(entry: ReadingHistoryEntry) = ReadingHistoryEntity(
            mangaId = entry.mangaId,
            mangaTitle = entry.mangaTitle,
            coverUrl = entry.coverUrl,
            chapterId = entry.chapterId,
            chapterTitle = entry.chapterTitle,
            currentPage = entry.currentPage,
            totalPages = entry.totalPages,
            lastReadAt = entry.lastReadAt
        )
    }
}

@Entity(tableName = "read_chapters")
data class ReadChapterEntity(
    @PrimaryKey val chapterId: String,
    val mangaId: String? = null,
    val readAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chapter_page_progress")
data class ChapterPageProgressEntity(
    @PrimaryKey val chapterId: String,
    val currentPage: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_chapters")
data class DownloadedChapterEntity(
    @PrimaryKey val chapterId: String,
    val mangaId: String,
    val mangaTitle: String,
    val chapterTitle: String,
    val pageCount: Int,
    val totalBytes: Long,
    val downloadedAt: Long,
    val status: String = "COMPLETED", // QUEUED, DOWNLOADING, COMPLETED, PAUSED, FAILED
    val downloadedPages: Int = 0,
    val errorMessage: String? = null
) {
    fun toModel() = DownloadedChapterInfo(
        chapterId = chapterId,
        mangaId = mangaId,
        mangaTitle = mangaTitle,
        chapterTitle = chapterTitle,
        pageCount = pageCount,
        totalBytes = totalBytes,
        downloadedAt = downloadedAt
    )
}

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_filter_presets")
data class SavedFilterPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val statusesJson: String,
    val includedTagIdsJson: String,
    val excludedTagIdsJson: String,
    val originalLanguagesJson: String,
    val demographicsJson: String,
    val sortOption: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "manga_reader_settings")
data class MangaReaderSettingsEntity(
    @PrimaryKey val mangaId: String,
    val readingMode: String? = null,
    val readingDirection: String? = null,
    val doublePageSpread: Boolean? = null,
    val autoCropBorders: Boolean? = null
)

@Entity(tableName = "cached_manga")
data class CachedMangaEntity(
    @PrimaryKey val mangaId: String,
    val json: String,
    val cachedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_chapters")
data class CachedChaptersEntity(
    @PrimaryKey val cacheKey: String, // "$mangaId:$langCode"
    val mangaId: String,
    val langCode: String,
    val json: String,
    val cachedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reading_stats_sessions")
data class ReadingStatsSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mangaId: String,
    val mangaTitle: String,
    val chapterId: String,
    val durationSeconds: Long,
    val dateKey: String,
    val tagsJson: String = "[]",
    val recordedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "page_bookmarks", primaryKeys = ["chapterId", "pageIndex"])
data class PageBookmarkEntity(
    val chapterId: String,
    val pageIndex: Int,
    val mangaId: String,
    val mangaTitle: String,
    val chapterTitle: String,
    val coverUrl: String? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
