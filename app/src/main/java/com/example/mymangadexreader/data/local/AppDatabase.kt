package com.example.mymangadexreader.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ReadingHistoryEntity::class,
        ReadChapterEntity::class,
        ChapterPageProgressEntity::class,
        DownloadedChapterEntity::class,
        SearchHistoryEntity::class,
        SavedFilterPresetEntity::class,
        MangaReaderSettingsEntity::class,
        CachedMangaEntity::class,
        CachedChaptersEntity::class,
        ReadingStatsSessionEntity::class,
        PageBookmarkEntity::class
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun readingHistoryDao(): ReadingHistoryDao
    abstract fun readChapterDao(): ReadChapterDao
    abstract fun chapterPageProgressDao(): ChapterPageProgressDao
    abstract fun downloadedChapterDao(): DownloadedChapterDao
    abstract fun searchFilterDao(): SearchFilterDao
    abstract fun mangaReaderSettingsDao(): MangaReaderSettingsDao
    abstract fun offlineCacheDao(): OfflineCacheDao
    abstract fun readingStatsDao(): ReadingStatsDao
    abstract fun pageBookmarkDao(): PageBookmarkDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mymangadex_reader.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
