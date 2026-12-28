package com.example.mymangadexreader

import android.app.Application
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.MangaReaderSettingsManager
import com.example.mymangadexreader.data.NetworkMonitor
import com.example.mymangadexreader.data.OfflineCacheManager
import com.example.mymangadexreader.data.PageBookmarkManager
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.ReadingStatsManager
import com.example.mymangadexreader.data.SearchFilterManager
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.local.AppDatabase
import com.example.mymangadexreader.data.local.LegacyDataMigration
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretOfflineManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretTagCatalogManager
import com.example.mymangadexreader.ui.theme.ThemePreference
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.runBlocking

@HiltAndroidApp
class MyMangaDexApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        TokenManager.init(applicationContext)
        AppPreferences.init(applicationContext)
        LanguagePreference.init()
        ThemePreference.init()

        val db = AppDatabase.getInstance(applicationContext)
        runBlocking {
            LegacyDataMigration.migrateIfNeeded(applicationContext, db)
        }

        ReadingHistoryManager.init(applicationContext)
        ReadingStatsManager.init(applicationContext)
        PageBookmarkManager.init(applicationContext)
        DownloadManager.init(applicationContext)
        MangaReaderSettingsManager.init(applicationContext)
        OfflineCacheManager.init(applicationContext)
        NetworkMonitor.init(applicationContext)
        UpdateNotificationManager.init(applicationContext)
        SearchFilterManager.init(applicationContext)
        SecretAuthManager.init(applicationContext)
        SecretReadingHistoryManager.init()
        SecretBookmarkManager.init()
        SecretFavoritesManager.init()
        SecretTagCatalogManager.init(applicationContext)
        SecretOfflineManager.init(applicationContext)
    }
}
