package com.example.mymangadexreader.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingHistoryDao {
    @Query("SELECT * FROM reading_history ORDER BY lastReadAt DESC")
    fun observeAll(): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT * FROM reading_history ORDER BY lastReadAt DESC")
    suspend fun getAll(): List<ReadingHistoryEntity>

    @Query("SELECT * FROM reading_history WHERE mangaTitle LIKE '%' || :query || '%' ORDER BY lastReadAt DESC")
    fun searchByTitle(query: String): Flow<List<ReadingHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReadingHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ReadingHistoryEntity>)

    @Query("UPDATE reading_history SET currentPage = :currentPage, totalPages = :totalPages, lastReadAt = :lastReadAt WHERE chapterId = :chapterId")
    suspend fun updateProgressByChapterId(chapterId: String, currentPage: Int, totalPages: Int, lastReadAt: Long)

    @Query("DELETE FROM reading_history WHERE mangaId = :mangaId")
    suspend fun deleteByMangaId(mangaId: String)

    @Query("DELETE FROM reading_history")
    suspend fun clearAll()
}

@Dao
interface ReadChapterDao {
    @Query("SELECT chapterId FROM read_chapters")
    fun observeAllIds(): Flow<List<String>>

    @Query("SELECT chapterId FROM read_chapters")
    suspend fun getAllIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: ReadChapterEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(entities: List<ReadChapterEntity>)

    @Query("DELETE FROM read_chapters WHERE chapterId IN (:chapterIds)")
    suspend fun deleteByIds(chapterIds: List<String>)
}

@Dao
interface ChapterPageProgressDao {
    @Query("SELECT * FROM chapter_page_progress")
    suspend fun getAll(): List<ChapterPageProgressEntity>

    @Query("SELECT currentPage FROM chapter_page_progress WHERE chapterId = :chapterId LIMIT 1")
    suspend fun getPage(chapterId: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ChapterPageProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ChapterPageProgressEntity>)
}

@Dao
interface DownloadedChapterDao {
    @Query("SELECT * FROM downloaded_chapters ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<DownloadedChapterEntity>>

    @Query("SELECT * FROM downloaded_chapters WHERE status = 'COMPLETED' ORDER BY downloadedAt DESC")
    fun observeCompleted(): Flow<List<DownloadedChapterEntity>>

    @Query("SELECT * FROM downloaded_chapters WHERE chapterId = :chapterId LIMIT 1")
    suspend fun getById(chapterId: String): DownloadedChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedChapterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DownloadedChapterEntity>)

    @Query("DELETE FROM downloaded_chapters WHERE chapterId = :chapterId")
    suspend fun deleteById(chapterId: String)

    @Query("DELETE FROM downloaded_chapters")
    suspend fun deleteAll()
}

@Dao
interface SearchFilterDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 10")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC")
    suspend fun getSearchHistory(): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQuery(entity: SearchHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchQueries(entities: List<SearchHistoryEntity>)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("SELECT * FROM saved_filter_presets ORDER BY createdAt DESC")
    fun observePresets(): Flow<List<SavedFilterPresetEntity>>

    @Query("SELECT * FROM saved_filter_presets ORDER BY createdAt DESC")
    suspend fun getPresets(): List<SavedFilterPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(entity: SavedFilterPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPresets(entities: List<SavedFilterPresetEntity>)

    @Query("DELETE FROM saved_filter_presets WHERE id = :id")
    suspend fun deletePreset(id: String)
}

@Dao
interface MangaReaderSettingsDao {
    @Query("SELECT * FROM manga_reader_settings WHERE mangaId = :mangaId LIMIT 1")
    suspend fun getForManga(mangaId: String): MangaReaderSettingsEntity?

    @Query("SELECT * FROM manga_reader_settings WHERE mangaId = :mangaId LIMIT 1")
    fun observeForManga(mangaId: String): Flow<MangaReaderSettingsEntity?>

    @Query("SELECT * FROM manga_reader_settings")
    suspend fun getAll(): List<MangaReaderSettingsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MangaReaderSettingsEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<MangaReaderSettingsEntity>)

    @Query("DELETE FROM manga_reader_settings WHERE mangaId = :mangaId")
    suspend fun deleteForManga(mangaId: String)
}

@Dao
interface OfflineCacheDao {
    @Query("SELECT * FROM cached_manga WHERE mangaId = :mangaId LIMIT 1")
    suspend fun getManga(mangaId: String): CachedMangaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertManga(entity: CachedMangaEntity)

    @Query("SELECT * FROM cached_chapters WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getChapters(cacheKey: String): CachedChaptersEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapters(entity: CachedChaptersEntity)

    @Query("DELETE FROM cached_manga WHERE cachedAt < :cutoff AND mangaId NOT IN (SELECT mangaId FROM downloaded_chapters)")
    suspend fun deleteMangaBefore(cutoff: Long)

    @Query("DELETE FROM cached_chapters WHERE cachedAt < :cutoff AND mangaId NOT IN (SELECT mangaId FROM downloaded_chapters)")
    suspend fun deleteChaptersBefore(cutoff: Long)
}

@Dao
interface ReadingStatsDao {
    @Query("SELECT * FROM reading_stats_sessions ORDER BY recordedAt DESC")
    fun observeAll(): Flow<List<ReadingStatsSessionEntity>>

    @Query("SELECT * FROM reading_stats_sessions ORDER BY recordedAt DESC")
    suspend fun getAll(): List<ReadingStatsSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ReadingStatsSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ReadingStatsSessionEntity>)
}

@Dao
interface PageBookmarkDao {
    @Query("SELECT * FROM page_bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PageBookmarkEntity>>

    @Query("SELECT * FROM page_bookmarks ORDER BY createdAt DESC")
    suspend fun getAll(): List<PageBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PageBookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(entities: List<PageBookmarkEntity>)

    @Query("DELETE FROM page_bookmarks WHERE chapterId = :chapterId AND pageIndex = :pageIndex")
    suspend fun delete(chapterId: String, pageIndex: Int)
}
