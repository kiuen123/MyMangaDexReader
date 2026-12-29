package com.example.mymangadexreader.ui.screens

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.AppReleaseInfo
import com.example.mymangadexreader.data.AppUpdateCheckResult
import com.example.mymangadexreader.data.AppUpdateManager
import com.example.mymangadexreader.data.AutoBackupManager
import com.example.mymangadexreader.data.AutoBackupResult
import com.example.mymangadexreader.data.BackupManager
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.worker.AutoBackupWorker
import com.example.mymangadexreader.ui.components.AppTopBar
import com.example.mymangadexreader.ui.components.AppUpdateDialog
import com.example.mymangadexreader.ui.components.LanguagePickerDialog
import com.example.mymangadexreader.ui.components.SettingsSectionCard
import com.example.mymangadexreader.ui.components.TopBarTitle
import com.example.mymangadexreader.ui.screens.secret.SecretAuthDialogMode
import com.example.mymangadexreader.ui.screens.secret.SecretUnlockDialog
import com.example.mymangadexreader.ui.screens.settings.AppUpdateSection
import com.example.mymangadexreader.ui.screens.settings.AppearanceSection
import com.example.mymangadexreader.ui.screens.settings.BackupSection
import com.example.mymangadexreader.ui.screens.settings.LanguageContentSection
import com.example.mymangadexreader.ui.screens.settings.NotificationsSection
import com.example.mymangadexreader.ui.screens.settings.PrivateModeSection
import com.example.mymangadexreader.ui.screens.settings.ReaderDefaultsSection
import com.example.mymangadexreader.ui.screens.settings.SecuritySection
import com.example.mymangadexreader.ui.screens.settings.StorageSection
import com.example.mymangadexreader.ui.theme.ThemePreference
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onDownloadsClick: () -> Unit = {},
    onBackgroundSettingsChanged: (enabled: Boolean, intervalHours: Long) -> Unit = { _, _ -> },
    onOpenSecretMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val themeMode by ThemePreference.themeModeFlow.collectAsStateWithLifecycle()
    val currentLanguage by LanguagePreference.selectedLanguageFlow.collectAsStateWithLifecycle()

    var showLangPicker by remember { mutableStateOf(false) }
    var readingMode by remember { mutableStateOf(AppPreferences.readingMode) }
    var readingDirection by remember { mutableStateOf(AppPreferences.readingDirection) }
    var dataSaver by remember { mutableStateOf(AppPreferences.dataSaver) }
    var volumeKeyNav by remember { mutableStateOf(AppPreferences.volumeKeyNavigation) }
    var keepScreenOn by remember { mutableStateOf(AppPreferences.keepScreenOn) }
    var selectedRatings by remember { mutableStateOf(AppPreferences.contentRatings) }
    var bgUpdatesEnabled by remember { mutableStateOf(AppPreferences.backgroundUpdatesEnabled) }
    var bgIntervalHours by remember { mutableLongStateOf(AppPreferences.backgroundUpdateIntervalHours) }
    var autoDeleteOffline by remember { mutableStateOf(AppPreferences.autoDeleteOfflineAfterRead) }
    var syncReadingMarkers by remember { mutableStateOf(AppPreferences.syncReadingMarkers) }
    var autoCropBorders by remember { mutableStateOf(AppPreferences.autoCropBorders) }
    var autoDownloadNew by remember { mutableStateOf(AppPreferences.autoDownloadNewChapters) }
    var downloadWifiOnly by remember { mutableStateOf(AppPreferences.downloadWifiOnly) }
    var downloadChargingOnly by remember { mutableStateOf(AppPreferences.downloadChargingOnly) }
    var appLockEnabled by remember { mutableStateOf(AppPreferences.appLockEnabled) }
    var hideInRecents by remember { mutableStateOf(AppPreferences.hideInRecents) }
    var autoBackupEnabled by remember { mutableStateOf(AppPreferences.autoBackupEnabled) }
    var autoBackupIntervalHours by remember { mutableLongStateOf(AppPreferences.autoBackupIntervalHours) }
    var autoBackupFolderUri by remember { mutableStateOf(AppPreferences.autoBackupFolderUri) }
    var hasAutoBackupAccess by remember { mutableStateOf(AutoBackupManager.hasFolderAccess(context)) }
    var lastAutoBackupAt by remember { mutableLongStateOf(AppPreferences.lastAutoBackupAt) }
    var lastAutoBackupError by remember { mutableStateOf(AppPreferences.lastAutoBackupError) }
    var isAutoBackingUp by remember { mutableStateOf(false) }
    var autoCheckAppUpdate by remember { mutableStateOf(AppPreferences.autoCheckAppUpdate) }
    var isCheckingAppUpdate by remember { mutableStateOf(false) }
    var availableAppUpdate by rememberSaveable { mutableStateOf<AppReleaseInfo?>(null) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    val isSecretUnlocked by SecretModeManager.isUnlockedFlow.collectAsStateWithLifecycle()
    var secretDialogMode by remember { mutableStateOf<SecretAuthDialogMode?>(null) }
    var secretTapCount by remember { mutableIntStateOf(0) }
    var lastSecretTapMs by remember { mutableLongStateOf(0L) }
    var autoLockOnBg by remember { mutableStateOf(SecretAuthManager.autoLockOnBackground) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // The app lock removes this screen while the file picker is open, so backup work belongs to the activity.
    val backupScope = (LocalActivity.current as? ComponentActivity)?.lifecycleScope ?: scope
    val showBackupResult: (String) -> Unit = {
        Toast.makeText(context.applicationContext, it, Toast.LENGTH_LONG).show()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) backupScope.launch {
            val res = BackupManager.exportToUri(context, uri)
            showBackupResult(
                if (res.isSuccess) "Đã xuất sao lưu thành công"
                else "Xuất sao lưu thất bại: ${res.exceptionOrNull()?.localizedMessage}"
            )
        }
    }

    val autoBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                AutoBackupManager.selectFolder(context, uri)
                autoBackupFolderUri = AppPreferences.autoBackupFolderUri
                hasAutoBackupAccess = AutoBackupManager.hasFolderAccess(context)
                lastAutoBackupError = AppPreferences.lastAutoBackupError
                autoBackupEnabled = true
                AppPreferences.autoBackupEnabled = true
                AutoBackupWorker.schedule(context, true, autoBackupIntervalHours)
            } catch (e: Exception) {
                showBackupResult("Không thể lưu quyền thư mục: ${e.localizedMessage ?: "Lỗi không xác định"}")
            }
        } else if (!hasAutoBackupAccess) {
            autoBackupEnabled = false
            AppPreferences.autoBackupEnabled = false
            AutoBackupWorker.schedule(context, false, autoBackupIntervalHours)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) backupScope.launch {
            val res = BackupManager.importFromUri(context, uri)
            val message = if (res.isSuccess) {
                readingMode = AppPreferences.readingMode
                readingDirection = AppPreferences.readingDirection
                dataSaver = AppPreferences.dataSaver
                volumeKeyNav = AppPreferences.volumeKeyNavigation
                keepScreenOn = AppPreferences.keepScreenOn
                selectedRatings = AppPreferences.contentRatings
                autoDeleteOffline = AppPreferences.autoDeleteOfflineAfterRead
                syncReadingMarkers = AppPreferences.syncReadingMarkers
                autoCropBorders = AppPreferences.autoCropBorders
                autoDownloadNew = AppPreferences.autoDownloadNewChapters
                downloadWifiOnly = AppPreferences.downloadWifiOnly
                downloadChargingOnly = AppPreferences.downloadChargingOnly
                appLockEnabled = AppPreferences.appLockEnabled
                hideInRecents = AppPreferences.hideInRecents
                "Đã khôi phục ${res.getOrNull() ?: 0} mục lịch sử & cài đặt"
            } else {
                "Khôi phục thất bại: ${res.exceptionOrNull()?.localizedMessage}"
            }
            showBackupResult(message)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(msg)
        snackbarMessage = null
    }

    if (showLangPicker) {
        LanguagePickerDialog(
            currentLanguage = currentLanguage,
            onLanguageSelected = { lang -> LanguagePreference.setLanguage(lang) },
            onDismiss = { showLangPicker = false }
        )
    }

    availableAppUpdate?.let { release ->
        AppUpdateDialog(
            release = release,
            showSkipButton = true,
            onDismiss = { availableAppUpdate = null },
            onInstallError = { snackbarMessage = it }
        )
    }

    secretDialogMode?.let { dialogMode ->
        SecretUnlockDialog(
            mode = dialogMode,
            onDismiss = { secretDialogMode = null },
            onSuccess = {
                secretDialogMode = null
                if (dialogMode == SecretAuthDialogMode.CHANGE_PASSWORD) {
                    snackbarMessage = "Đã cập nhật mật khẩu riêng tư"
                } else {
                    onOpenSecretMode()
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(onBack = onBack) {
                TopBarTitle(text = "Cài đặt", maxLines = Int.MAX_VALUE)
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ── Giao diện ──
            SettingsSectionCard(title = "Giao diện", icon = Icons.Default.Palette) {
                AppearanceSection(
                    themeMode = themeMode,
                    onThemeModeChange = { ThemePreference.setThemeMode(it) }
                )
            }

            // ── Ngôn ngữ & Nội dung ──
            SettingsSectionCard(title = "Ngôn ngữ & Nội dung", icon = Icons.Default.Language) {
                LanguageContentSection(
                    languageFlag = currentLanguage.flag,
                    languageDisplayName = currentLanguage.displayName,
                    selectedRatings = selectedRatings,
                    onOpenLanguagePicker = { showLangPicker = true },
                    onRatingsChange = { finalSet ->
                        selectedRatings = finalSet
                        AppPreferences.contentRatings = finalSet
                    }
                )
            }

            // ── Trình đọc mặc định ──
            SettingsSectionCard(title = "Trình đọc mặc định") {
                ReaderDefaultsSection(
                    readingMode = readingMode,
                    readingDirection = readingDirection,
                    dataSaver = dataSaver,
                    volumeKeyNav = volumeKeyNav,
                    keepScreenOn = keepScreenOn,
                    autoCropBorders = autoCropBorders,
                    syncReadingMarkers = syncReadingMarkers,
                    onReadingModeChange = {
                        readingMode = it
                        AppPreferences.readingMode = it
                    },
                    onReadingDirectionChange = {
                        readingDirection = it
                        AppPreferences.readingDirection = it
                    },
                    onDataSaverChange = {
                        dataSaver = it
                        AppPreferences.dataSaver = it
                    },
                    onVolumeKeyNavChange = {
                        volumeKeyNav = it
                        AppPreferences.volumeKeyNavigation = it
                    },
                    onKeepScreenOnChange = {
                        keepScreenOn = it
                        AppPreferences.keepScreenOn = it
                    },
                    onAutoCropBordersChange = {
                        autoCropBorders = it
                        AppPreferences.autoCropBorders = it
                    },
                    onSyncReadingMarkersChange = {
                        syncReadingMarkers = it
                        AppPreferences.syncReadingMarkers = it
                    }
                )
            }

            // ── Thông báo nền ──
            SettingsSectionCard(title = "Thông báo chapter mới", icon = Icons.Default.NotificationsActive) {
                NotificationsSection(
                    bgUpdatesEnabled = bgUpdatesEnabled,
                    bgIntervalHours = bgIntervalHours,
                    onBgUpdatesEnabledChange = {
                        bgUpdatesEnabled = it
                        AppPreferences.backgroundUpdatesEnabled = it
                        onBackgroundSettingsChanged(it, bgIntervalHours)
                    },
                    onBgIntervalHoursChange = { hours ->
                        bgIntervalHours = hours
                        AppPreferences.backgroundUpdateIntervalHours = hours
                        onBackgroundSettingsChanged(bgUpdatesEnabled, hours)
                    }
                )
            }

            // ── Lưu trữ & Offline ──
            SettingsSectionCard(title = "Lưu trữ & Offline", icon = Icons.Default.Download) {
                StorageSection(
                    autoDeleteOffline = autoDeleteOffline,
                    autoDownloadNew = autoDownloadNew,
                    downloadWifiOnly = downloadWifiOnly,
                    downloadChargingOnly = downloadChargingOnly,
                    onDownloadsClick = onDownloadsClick,
                    onAutoDeleteOfflineChange = {
                        autoDeleteOffline = it
                        AppPreferences.autoDeleteOfflineAfterRead = it
                    },
                    onAutoDownloadNewChange = {
                        autoDownloadNew = it
                        AppPreferences.autoDownloadNewChapters = it
                    },
                    onDownloadWifiOnlyChange = {
                        downloadWifiOnly = it
                        AppPreferences.downloadWifiOnly = it
                    },
                    onDownloadChargingOnlyChange = {
                        downloadChargingOnly = it
                        AppPreferences.downloadChargingOnly = it
                    },
                    onCacheCleared = { snackbarMessage = "Đã xóa bộ nhớ đệm ảnh" }
                )
            }

            // ── Sao lưu & Khôi phục ──
            SettingsSectionCard(title = "Sao lưu & Khôi phục (JSON)", icon = Icons.Default.Backup) {
                BackupSection(
                    autoBackupEnabled = autoBackupEnabled,
                    autoBackupIntervalHours = autoBackupIntervalHours,
                    autoBackupFolderUri = autoBackupFolderUri,
                    hasAutoBackupAccess = hasAutoBackupAccess,
                    lastAutoBackupAt = lastAutoBackupAt,
                    lastAutoBackupError = lastAutoBackupError,
                    isAutoBackingUp = isAutoBackingUp,
                    onExportClick = { exportLauncher.launch("mangadex_backup.json") },
                    onImportClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onAutoBackupEnabledChange = { enabled ->
                        if (enabled) {
                            if (AutoBackupManager.hasFolderAccess(context)) {
                                hasAutoBackupAccess = true
                                autoBackupEnabled = true
                                AppPreferences.autoBackupEnabled = true
                                AutoBackupWorker.schedule(context, true, autoBackupIntervalHours)
                            } else {
                                autoBackupFolderLauncher.launch(null)
                            }
                        } else {
                            autoBackupEnabled = false
                            AppPreferences.autoBackupEnabled = false
                            AutoBackupWorker.schedule(context, false, autoBackupIntervalHours)
                        }
                    },
                    onAutoBackupIntervalHoursChange = { hours ->
                        autoBackupIntervalHours = hours
                        AppPreferences.autoBackupIntervalHours = hours
                        AutoBackupWorker.schedule(context, autoBackupEnabled, hours)
                    },
                    onChangeFolderClick = { autoBackupFolderLauncher.launch(null) },
                    onBackupNowClick = {
                        if (!isAutoBackingUp) {
                            isAutoBackingUp = true
                            backupScope.launch {
                                try {
                                    val res = AutoBackupManager.backUpNow(context)
                                    lastAutoBackupAt = AppPreferences.lastAutoBackupAt
                                    lastAutoBackupError = AppPreferences.lastAutoBackupError
                                    hasAutoBackupAccess = AutoBackupManager.hasFolderAccess(context)
                                    showBackupResult(
                                        when (res) {
                                            is AutoBackupResult.Success -> "Đã tự động sao lưu thành công"
                                            AutoBackupResult.FolderUnavailable -> AutoBackupManager.FOLDER_UNAVAILABLE_MESSAGE
                                            is AutoBackupResult.Failed -> "Sao lưu thất bại: ${res.message}"
                                        }
                                    )
                                } finally {
                                    isAutoBackingUp = false
                                }
                            }
                        }
                    }
                )
            }

            // ── Bảo mật & Riêng tư ──
            SettingsSectionCard(title = "Bảo mật & Riêng tư", icon = Icons.Default.Lock) {
                SecuritySection(
                    appLockEnabled = appLockEnabled,
                    hideInRecents = hideInRecents,
                    onAppLockEnabledChange = {
                        appLockEnabled = it
                        AppPreferences.appLockEnabled = it
                    },
                    onHideInRecentsChange = {
                        hideInRecents = it
                        AppPreferences.hideInRecents = it
                    }
                )
            }

            // ── Quản lý chế độ bí mật (chỉ hiển thị khi đã mở khóa) ──
            if (isSecretUnlocked) {
                SettingsSectionCard(title = "Chế độ riêng tư", icon = Icons.Default.Lock) {
                    PrivateModeSection(
                        autoLockOnBg = autoLockOnBg,
                        onAutoLockOnBgChange = {
                            autoLockOnBg = it
                            SecretAuthManager.autoLockOnBackground = it
                        },
                        onOpenSecretMode = onOpenSecretMode,
                        onChangePasswordClick = { secretDialogMode = SecretAuthDialogMode.CHANGE_PASSWORD },
                        onLockNowClick = {
                            SecretModeManager.lock(context)
                            snackbarMessage = "Đã khóa và trở về chế độ bình thường"
                        }
                    )
                }
            }

            // ── Cập nhật ứng dụng ──
            SettingsSectionCard(title = "Cập nhật ứng dụng", icon = Icons.Default.SystemUpdate) {
                AppUpdateSection(
                    autoCheckAppUpdate = autoCheckAppUpdate,
                    isCheckingAppUpdate = isCheckingAppUpdate,
                    onVersionClick = {
                        val now = System.currentTimeMillis()
                        val nextCount = if (now - lastSecretTapMs > 2_000L) 1 else secretTapCount + 1
                        lastSecretTapMs = now
                        if (nextCount >= 5) {
                            secretTapCount = 0
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            snackbarHostState.currentSnackbarData?.dismiss()
                            if (SecretModeManager.isUnlocked) {
                                onOpenSecretMode()
                            } else {
                                secretDialogMode = if (SecretAuthManager.isPasswordConfigured()) {
                                    SecretAuthDialogMode.UNLOCK
                                } else {
                                    SecretAuthDialogMode.SETUP
                                }
                            }
                        } else {
                            secretTapCount = nextCount
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (nextCount >= 3) {
                                snackbarMessage = "Còn ${5 - nextCount} lần chạm nữa..."
                            }
                        }
                    },
                    onAutoCheckAppUpdateChange = {
                        autoCheckAppUpdate = it
                        AppPreferences.autoCheckAppUpdate = it
                    },
                    onCheckUpdateNowClick = {
                        if (!isCheckingAppUpdate) {
                            isCheckingAppUpdate = true
                            scope.launch {
                                when (val res = AppUpdateManager.checkForUpdate(forceManual = true)) {
                                    is AppUpdateCheckResult.UpdateAvailable -> {
                                        availableAppUpdate = res.release
                                    }
                                    AppUpdateCheckResult.UpToDate -> {
                                        snackbarMessage = "Bạn đang dùng phiên bản mới nhất (v${BuildConfig.VERSION_NAME})"
                                    }
                                    is AppUpdateCheckResult.Error -> {
                                        snackbarMessage = res.message
                                    }
                                }
                                isCheckingAppUpdate = false
                            }
                        }
                    }
                )
            }
        }
    }
}
