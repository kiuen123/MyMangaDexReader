package com.example.mymangadexreader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.worker.ChapterUpdateWorker
import com.example.mymangadexreader.navigation.AppNavGraph
import com.example.mymangadexreader.ui.theme.MyMangaDexReaderTheme
import com.example.mymangadexreader.ui.theme.ThemePreference

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TokenManager.init(applicationContext)
        AppPreferences.init(applicationContext)
        LanguagePreference.init()
        ThemePreference.init()
        ReadingHistoryManager.init(applicationContext)
        DownloadManager.init(applicationContext)
        UpdateNotificationManager.init(applicationContext)
        ChapterUpdateWorker.schedule(
            applicationContext,
            AppPreferences.backgroundUpdatesEnabled,
            AppPreferences.backgroundUpdateIntervalHours
        )
        enableEdgeToEdge()
        setContent {
            val themeMode by ThemePreference.themeModeFlow.collectAsStateWithLifecycle()
            MyMangaDexReaderTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavGraph()
                }
            }
        }
    }
}
