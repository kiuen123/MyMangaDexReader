package com.example.mymangadexreader.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.AppReleaseInfo
import com.example.mymangadexreader.data.AppThemeMode
import com.example.mymangadexreader.data.AppUpdateCheckResult
import com.example.mymangadexreader.data.AppUpdateManager
import com.example.mymangadexreader.data.AutoBackupManager
import com.example.mymangadexreader.data.AutoBackupResult
import com.example.mymangadexreader.data.BackupManager
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.worker.AutoBackupWorker
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.ui.components.AppUpdateDialog
import com.example.mymangadexreader.ui.components.LanguagePickerDialog
import com.example.mymangadexreader.ui.screens.secret.SecretAuthDialogMode
import com.example.mymangadexreader.ui.screens.secret.SecretUnlockDialog
import com.example.mymangadexreader.ui.theme.ThemePreference
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalCoilApi::class)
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
    var cacheSizeBytes by remember { mutableLongStateOf(getCoilCacheSizeBytes(context)) }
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
            TopAppBar(
                title = { Text("Cài đặt", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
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
                Text(
                    "Chế độ màu",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val options = listOf(
                        AppThemeMode.SYSTEM to "Hệ thống",
                        AppThemeMode.LIGHT to "Sáng",
                        AppThemeMode.DARK to "Tối",
                        AppThemeMode.AMOLED to "AMOLED Đen"
                    )
                    options.forEach { (mode, label) ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { ThemePreference.setThemeMode(mode) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // ── Ngôn ngữ & Nội dung ──
            SettingsSectionCard(title = "Ngôn ngữ & Nội dung", icon = Icons.Default.Language) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLangPicker = true }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Ngôn ngữ dịch mặc định", fontWeight = FontWeight.Medium)
                        Text(
                            "${currentLanguage.flag} ${currentLanguage.displayName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(onClick = { showLangPicker = true }) {
                        Text("Thay đổi")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text("Phân loại nội dung hiển thị", fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val ratingOptions = listOf(
                        "safe" to "An toàn (Safe)",
                        "suggestive" to "Nhạy cảm nhẹ",
                        "erotica" to "18+ (Erotica)"
                    )
                    ratingOptions.forEach { (key, label) ->
                        val selected = key in selectedRatings
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) selectedRatings - key else selectedRatings + key
                                val finalSet = if (next.isEmpty()) setOf("safe") else next
                                selectedRatings = finalSet
                                AppPreferences.contentRatings = finalSet
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            // ── Trình đọc mặc định ──
            SettingsSectionCard(title = "Trình đọc mặc định") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Chế độ đọc", fontWeight = FontWeight.Medium)
                    FilledTonalButton(onClick = {
                        readingMode = if (readingMode == "SCROLL") "PAGE" else "SCROLL"
                        AppPreferences.readingMode = readingMode
                    }) {
                        Text(if (readingMode == "SCROLL") "Cuộn dọc" else "Lật trang")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hướng lật trang", fontWeight = FontWeight.Medium)
                    FilledTonalButton(onClick = {
                        readingDirection = if (readingDirection == "LTR") "RTL" else "LTR"
                        AppPreferences.readingDirection = readingDirection
                    }) {
                        Text(if (readingDirection == "LTR") "Trái → Phải" else "Phải → Trái")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                SettingsSwitchRow(
                    title = "Tiết kiệm dữ liệu (Data Saver)",
                    subtitle = "Tải ảnh chất lượng nhẹ hơn",
                    checked = dataSaver,
                    onCheckedChange = {
                        dataSaver = it
                        AppPreferences.dataSaver = it
                    }
                )
                SettingsSwitchRow(
                    title = "Chuyển trang bằng nút âm lượng",
                    subtitle = "Dùng phím +/- để sang trang khi đọc",
                    checked = volumeKeyNav,
                    onCheckedChange = {
                        volumeKeyNav = it
                        AppPreferences.volumeKeyNavigation = it
                    }
                )
                SettingsSwitchRow(
                    title = "Giữ màn hình luôn sáng",
                    subtitle = "Không tự tắt màn hình trong trình đọc",
                    checked = keepScreenOn,
                    onCheckedChange = {
                        keepScreenOn = it
                        AppPreferences.keepScreenOn = it
                    }
                )
                SettingsSwitchRow(
                    title = "Tự cắt viền trắng",
                    subtitle = "Loại bỏ khoảng trắng dư ở mép trang truyện",
                    checked = autoCropBorders,
                    onCheckedChange = {
                        autoCropBorders = it
                        AppPreferences.autoCropBorders = it
                    }
                )
                SettingsSwitchRow(
                    title = "Đồng bộ đã đọc lên MangaDex",
                    subtitle = "Tự động đánh dấu chương đã đọc trên tài khoản",
                    checked = syncReadingMarkers,
                    onCheckedChange = {
                        syncReadingMarkers = it
                        AppPreferences.syncReadingMarkers = it
                    }
                )
            }

            // ── Thông báo nền ──
            SettingsSectionCard(title = "Thông báo chapter mới", icon = Icons.Default.NotificationsActive) {
                SettingsSwitchRow(
                    title = "Tự động kiểm tra nền",
                    subtitle = "Kiểm tra truyện theo dõi định kỳ bằng WorkManager",
                    checked = bgUpdatesEnabled,
                    onCheckedChange = {
                        bgUpdatesEnabled = it
                        AppPreferences.backgroundUpdatesEnabled = it
                        onBackgroundSettingsChanged(it, bgIntervalHours)
                    }
                )
                if (bgUpdatesEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Chu kỳ kiểm tra", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(6L, 12L, 24L).forEach { hours ->
                            FilterChip(
                                selected = bgIntervalHours == hours,
                                onClick = {
                                    bgIntervalHours = hours
                                    AppPreferences.backgroundUpdateIntervalHours = hours
                                    onBackgroundSettingsChanged(bgUpdatesEnabled, hours)
                                },
                                label = { Text("${hours} giờ") }
                            )
                        }
                    }
                }
            }

            // ── Lưu trữ & Offline ──
            SettingsSectionCard(title = "Lưu trữ & Offline", icon = Icons.Default.Download) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDownloadsClick() }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Quản lý truyện đã tải", fontWeight = FontWeight.Medium)
                        Text(
                            "Xem và xóa các chương đã lưu offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDownloadsClick) {
                        Text("Mở")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                SettingsSwitchRow(
                    title = "Tự động xóa chương offline khi đọc xong",
                    subtitle = "Xóa file tải về sau khi đọc tới trang cuối và thoát",
                    checked = autoDeleteOffline,
                    onCheckedChange = {
                        autoDeleteOffline = it
                        AppPreferences.autoDeleteOfflineAfterRead = it
                    }
                )
                SettingsSwitchRow(
                    title = "Tự tải chương mới (Thư viện / MDList)",
                    subtitle = "Tự động tải chương mới nhất khi kiểm tra nền phát hiện cập nhật",
                    checked = autoDownloadNew,
                    onCheckedChange = {
                        autoDownloadNew = it
                        AppPreferences.autoDownloadNewChapters = it
                    }
                )
                SettingsSwitchRow(
                    title = "Chỉ tải khi dùng Wi-Fi",
                    subtitle = "Tiết kiệm dữ liệu di động khi tải chương",
                    checked = downloadWifiOnly,
                    onCheckedChange = {
                        downloadWifiOnly = it
                        AppPreferences.downloadWifiOnly = it
                    }
                )
                SettingsSwitchRow(
                    title = "Chỉ tải khi đang sạc",
                    subtitle = "Hạn chế hao pin khi tải hàng loạt chương",
                    checked = downloadChargingOnly,
                    onCheckedChange = {
                        downloadChargingOnly = it
                        AppPreferences.downloadChargingOnly = it
                    }
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bộ nhớ đệm ảnh (Coil)", fontWeight = FontWeight.Medium)
                        Text(
                            formatBytes(cacheSizeBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            context.imageLoader.memoryCache?.clear()
                            context.imageLoader.diskCache?.clear()
                            cacheSizeBytes = getCoilCacheSizeBytes(context)
                            snackbarMessage = "Đã xóa bộ nhớ đệm ảnh"
                        }
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Xóa cache")
                    }
                }
            }

            // ── Sao lưu & Khôi phục ──
            SettingsSectionCard(title = "Sao lưu & Khôi phục (JSON)", icon = Icons.Default.Backup) {
                Text(
                    "Xuất hoặc nhập lịch sử đọc, danh sách chương đã đọc và toàn bộ cài đặt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch("mangadex_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Xuất JSON")
                    }
                    Button(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Nhập JSON")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                SettingsSwitchRow(
                    title = "Tự động sao lưu",
                    subtitle = "Lưu định kỳ vào thư mục bạn chọn, giữ 5 bản mới nhất",
                    checked = autoBackupEnabled,
                    onCheckedChange = { enabled ->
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
                    }
                )

                if (autoBackupEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Chu kỳ sao lưu", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(24L to "Hằng ngày", 168L to "Hằng tuần").forEach { (hours, label) ->
                            FilterChip(
                                selected = autoBackupIntervalHours == hours,
                                onClick = {
                                    autoBackupIntervalHours = hours
                                    AppPreferences.autoBackupIntervalHours = hours
                                    AutoBackupWorker.schedule(context, autoBackupEnabled, hours)
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Thư mục sao lưu", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = formatBackupFolderLabel(autoBackupFolderUri),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { autoBackupFolderLauncher.launch(null) }) {
                            Text("Đổi thư mục")
                        }
                    }

                    val statusText = when {
                        !hasAutoBackupAccess -> AutoBackupManager.FOLDER_UNAVAILABLE_MESSAGE
                        !lastAutoBackupError.isNullOrBlank() -> lastAutoBackupError!!
                        lastAutoBackupAt > 0L -> "Lần gần nhất: ${formatBackupTimestamp(lastAutoBackupAt)}"
                        else -> "Chưa sao lưu lần nào"
                    }
                    val isStatusError = !hasAutoBackupAccess || !lastAutoBackupError.isNullOrBlank()
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isStatusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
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
                        },
                        enabled = !isAutoBackingUp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isAutoBackingUp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đang sao lưu...")
                        } else {
                            Text("Sao lưu ngay")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "File sao lưu không được mã hóa và chứa lịch sử đọc của bạn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ── Bảo mật & Riêng tư ──
            SettingsSectionCard(title = "Bảo mật & Riêng tư", icon = Icons.Default.Lock) {
                SettingsSwitchRow(
                    title = "Khóa ứng dụng (Vân tay / PIN)",
                    subtitle = "Yêu cầu xác thực thiết bị khi mở ứng dụng",
                    checked = appLockEnabled,
                    onCheckedChange = {
                        appLockEnabled = it
                        AppPreferences.appLockEnabled = it
                    }
                )
                SettingsSwitchRow(
                    title = "Ẩn nội dung trong đa nhiệm",
                    subtitle = "Che màn hình xem trước và chặn chụp ảnh màn hình (FLAG_SECURE)",
                    checked = hideInRecents,
                    onCheckedChange = {
                        hideInRecents = it
                        AppPreferences.hideInRecents = it
                    }
                )
            }

            // ── Quản lý chế độ bí mật (chỉ hiển thị khi đã mở khóa) ──
            if (isSecretUnlocked) {
                SettingsSectionCard(title = "Chế độ riêng tư", icon = Icons.Default.Lock) {
                    SettingsSwitchRow(
                        title = "Tự khóa khi thu nhỏ ứng dụng",
                        subtitle = "Tự động quay về chế độ bình thường khi chuyển sang app khác",
                        checked = autoLockOnBg,
                        onCheckedChange = {
                            autoLockOnBg = it
                            SecretAuthManager.autoLockOnBackground = it
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenSecretMode,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mở kho")
                        }
                        OutlinedButton(
                            onClick = { secretDialogMode = SecretAuthDialogMode.CHANGE_PASSWORD },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Đổi mật khẩu")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            SecretModeManager.lock(context)
                            snackbarMessage = "Đã khóa và trở về chế độ bình thường"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Khóa & Về bình thường ngay")
                    }
                }
            }

            // ── Cập nhật ứng dụng ──
            SettingsSectionCard(title = "Cập nhật ứng dụng", icon = Icons.Default.SystemUpdate) {
                Text(
                    text = "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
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
                        }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                SettingsSwitchRow(
                    title = "Tự kiểm tra khi mở ứng dụng",
                    subtitle = "Thông báo khi có bản phát hành mới trên GitHub",
                    checked = autoCheckAppUpdate,
                    onCheckedChange = {
                        autoCheckAppUpdate = it
                        AppPreferences.autoCheckAppUpdate = it
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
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
                    },
                    enabled = !isCheckingAppUpdate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isCheckingAppUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Đang kiểm tra...")
                    } else {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Kiểm tra cập nhật ngay")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalCoilApi::class)
private fun getCoilCacheSizeBytes(context: Context): Long {
    return context.imageLoader.diskCache?.size ?: 0L
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
    else String.format(Locale.US, "%.0f KB", kb)
}

private fun formatBackupFolderLabel(uriString: String?): String {
    if (uriString.isNullOrBlank()) return "Chưa chọn thư mục"
    return runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(uriString))
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uriString
}

private fun formatBackupTimestamp(timestamp: Long): String {
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))
}
