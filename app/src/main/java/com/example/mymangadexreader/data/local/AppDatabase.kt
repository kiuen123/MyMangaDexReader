package com.example.mymangadexreader.data.local

import android.content.Context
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
        ReadingStatsSessionEntity::class
    ],
    version = 1,
    exportSchema = false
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
