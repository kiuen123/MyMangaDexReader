package com.example.mymangadexreader.di

import android.content.Context
import com.example.mymangadexreader.data.api.AuthApiService
import com.example.mymangadexreader.data.api.MangaDexApiService
import com.example.mymangadexreader.data.api.RetrofitInstance
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.ChapterPageProgressDao
import com.example.mymangadexreader.data.local.DownloadedChapterDao
import com.example.mymangadexreader.data.local.MangaReaderSettingsDao
import com.example.mymangadexreader.data.local.OfflineCacheDao
import com.example.mymangadexreader.data.local.ReadChapterDao
import com.example.mymangadexreader.data.local.ReadingHistoryDao
import com.example.mymangadexreader.data.local.ReadingStatsDao
import com.example.mymangadexreader.data.local.SearchFilterDao
import com.example.mymangadexreader.data.repository.MangaRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        AppDatabase.getInstance(context)

    @Provides
    fun provideReadingHistoryDao(db: AppDatabase): ReadingHistoryDao = db.readingHistoryDao()

    @Provides
    fun provideReadChapterDao(db: AppDatabase): ReadChapterDao = db.readChapterDao()

    @Provides
    fun provideChapterPageProgressDao(db: AppDatabase): ChapterPageProgressDao = db.chapterPageProgressDao()

    @Provides
    fun provideDownloadedChapterDao(db: AppDatabase): DownloadedChapterDao = db.downloadedChapterDao()

    @Provides
    fun provideSearchFilterDao(db: AppDatabase): SearchFilterDao = db.searchFilterDao()

    @Provides
    fun provideMangaReaderSettingsDao(db: AppDatabase): MangaReaderSettingsDao = db.mangaReaderSettingsDao()

    @Provides
    fun provideOfflineCacheDao(db: AppDatabase): OfflineCacheDao = db.offlineCacheDao()

    @Provides
    fun provideReadingStatsDao(db: AppDatabase): ReadingStatsDao = db.readingStatsDao()

    @Provides
    @Singleton
    fun provideAuthApiService(): AuthApiService = RetrofitInstance.authApiService

    @Provides
    @Singleton
    fun provideMangaDexApiService(): MangaDexApiService = RetrofitInstance.mangaDexApiService

    @Provides
    @Singleton
    fun provideMangaRepository(): MangaRepository = MangaRepository
}
