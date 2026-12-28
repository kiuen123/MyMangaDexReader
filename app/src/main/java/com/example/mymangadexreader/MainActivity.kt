package com.example.mymangadexreader

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.AppReleaseInfo
import com.example.mymangadexreader.data.AppUpdateCheckResult
import com.example.mymangadexreader.data.AppUpdateManager
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.MangaReaderSettingsManager
import com.example.mymangadexreader.data.NetworkMonitor
import com.example.mymangadexreader.data.OfflineCacheManager
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.ReadingStatsManager
import com.example.mymangadexreader.data.SearchFilterManager
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretTagCatalogManager
import com.example.mymangadexreader.data.worker.AutoBackupWorker
import com.example.mymangadexreader.data.worker.ChapterUpdateWorker
import com.example.mymangadexreader.navigation.AppNavGraph
import com.example.mymangadexreader.ui.components.AppUpdateDialog
import com.example.mymangadexreader.ui.screens.MdListLinkParser
import com.example.mymangadexreader.ui.theme.MyMangaDexReaderTheme
import com.example.mymangadexreader.ui.theme.ThemePreference
import com.example.mymangadexreader.widget.ContinueReadingWidget
import com.example.mymangadexreader.widget.UpdatesWidget
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/** Survives a rotation but not the end of the process, so a restarted app is always locked again. */
internal class AppSessionViewModel : ViewModel() {
    var unlocked = false
    val availableAppUpdate = mutableStateOf<AppReleaseInfo?>(null)
    var hasCheckedAppUpdate = false
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    private val session: AppSessionViewModel by viewModels()
    private var isUnlockedState = mutableStateOf(true)
    private var promptUnlockOnResume = false
    private var pendingListIdState = mutableStateOf<String?>(null)
    private var pendingChapterState = mutableStateOf<ReadingHistoryEntry?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A rotated activity still holds the intent it already handled.
        if (savedInstanceState == null) handleIncomingIntent(intent)
        TokenManager.init(applicationContext)
        AppPreferences.init(applicationContext)
        LanguagePreference.init()
        ThemePreference.init()
        ReadingHistoryManager.init(applicationContext)
        ReadingStatsManager.init(applicationContext)
        DownloadManager.init(applicationContext)
        MangaReaderSettingsManager.init(applicationContext)
        OfflineCacheManager.init(applicationContext)
        NetworkMonitor.init(applicationContext)
        UpdateNotificationManager.init(applicationContext)
        SearchFilterManager.init(applicationContext)
        SecretAuthManager.init(applicationContext)
        SecretReadingHistoryManager.init()
        SecretFavoritesManager.init()
        SecretTagCatalogManager.init(applicationContext)
        ChapterUpdateWorker.schedule(
            applicationContext,
            AppPreferences.backgroundUpdatesEnabled,
            AppPreferences.backgroundUpdateIntervalHours
        )
        AutoBackupWorker.schedule(
            applicationContext,
            AppPreferences.autoBackupEnabled,
            AppPreferences.autoBackupIntervalHours
        )
        AppUpdateManager.cleanupOldApks(applicationContext)

        if (AppPreferences.appLockEnabled && !session.unlocked) {
            isUnlockedState.value = false
            promptBiometricUnlock()
        } else {
            session.unlocked = true
        }

        if (TokenManager.hasSavedCredentials() && !TokenManager.isLoggedIn()) {
            lifecycleScope.launch {
                val ok = MangaRepository.tryAutoLoginIfSaved()
                if (ok) {
                    UpdateNotificationManager.checkForUpdates(applicationContext)
                }
            }
        }

        enableEdgeToEdge()
        setContent {
            val themeMode by ThemePreference.themeModeFlow.collectAsStateWithLifecycle()
            val hideInRecents by AppPreferences.hideInRecentsFlow.collectAsStateWithLifecycle()
            val isSecretUnlocked by SecretModeManager.isUnlockedFlow.collectAsStateWithLifecycle()
            val isUnlocked by isUnlockedState
            val availableUpdate by session.availableAppUpdate

            LaunchedEffect(isUnlocked) {
                if (isUnlocked && AppPreferences.autoCheckAppUpdate && !session.hasCheckedAppUpdate) {
                    session.hasCheckedAppUpdate = true
                    val result = AppUpdateManager.checkForUpdate(forceManual = false)
                    if (result is AppUpdateCheckResult.UpdateAvailable) {
                        session.availableAppUpdate.value = result.release
                    }
                }
            }

            LaunchedEffect(hideInRecents, isSecretUnlocked) {
                if (hideInRecents || isSecretUnlocked) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            // Keeps the open screen while the lock screen replaces it.
            val appStateHolder = rememberSaveableStateHolder()

            MyMangaDexReaderTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (isUnlocked) {
                        val pendingListId by pendingListIdState
                        appStateHolder.SaveableStateProvider("app") {
                            AppNavGraph(
                                pendingListId = pendingListId,
                                onConsumePendingListId = { pendingListIdState.value = null },
                                pendingChapter = pendingChapterState.value,
                                onConsumePendingChapter = { pendingChapterState.value = null }
                            )
                        }
                        availableUpdate?.let { release ->
                            AppUpdateDialog(
                                release = release,
                                showSkipButton = true,
                                onDismiss = { session.availableAppUpdate.value = null }
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Ứng dụng đang được khóa",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Xác thực vân tay hoặc PIN thiết bị để tiếp tục.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(onClick = { promptBiometricUnlock() }) {
                                    Text("Mở khóa")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        chapterToOpen(intent::getStringExtra)?.let { pendingChapterState.value = it }
        val data = intent.data?.toString() ?: return
        val listId = MdListLinkParser.extractListId(data)
        if (listId != null) {
            pendingListIdState.value = listId
        }
    }

    override fun onResume() {
        super.onResume()
        if (promptUnlockOnResume) {
            promptUnlockOnResume = false
            promptBiometricUnlock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (shouldLockOnStop(AppPreferences.appLockEnabled, isUnlockedState.value, isChangingConfigurations)) {
            isUnlockedState.value = false
            session.unlocked = false
            promptUnlockOnResume = true
        }
        if (SecretModeManager.isUnlocked &&
            SecretAuthManager.autoLockOnBackground &&
            !isChangingConfigurations &&
            !SecretModeManager.consumeSuppressAutoLock()
        ) {
            SecretModeManager.lock(applicationContext)
        }
        lifecycleScope.launch {
            runCatching {
                ContinueReadingWidget().updateAll(applicationContext)
                UpdatesWidget().updateAll(applicationContext)
            }
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations && SecretModeManager.isUnlocked) {
            SecretModeManager.lock(applicationContext)
        }
        super.onDestroy()
    }

    private fun unlock() {
        session.unlocked = true
        isUnlockedState.value = true
    }

    private fun promptBiometricUnlock() {
        val authenticators = appLockAuthenticators(Build.VERSION.SDK_INT)
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            unlock()
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlock()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Mở khóa MangaDex Reader")
            .setSubtitle("Xác thực để truy cập ứng dụng")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}

/** The chapter the "continue reading" widget asks for, or null for any other launch. */
internal fun chapterToOpen(extra: (String) -> String?): ReadingHistoryEntry? {
    val chapterId = extra("open_chapter_id")?.takeIf { it.isNotBlank() } ?: return null
    return ReadingHistoryEntry(
        mangaId = extra("open_manga_id").orEmpty(),
        chapterId = chapterId,
        chapterTitle = extra("open_chapter_title")?.takeIf { it.isNotBlank() } ?: "Chương"
    )
}

internal fun shouldLockOnStop(lockEnabled: Boolean, unlocked: Boolean, changingConfigurations: Boolean): Boolean =
    lockEnabled && unlocked && !changingConfigurations

/** Android 9 and 10 reject BIOMETRIC_STRONG with DEVICE_CREDENTIAL, which would leave the app unlocked. */
internal fun appLockAuthenticators(sdk: Int): Int {
    val biometric = if (sdk == 28 || sdk == 29) {
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    } else {
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    }
    return biometric or BiometricManager.Authenticators.DEVICE_CREDENTIAL
}
