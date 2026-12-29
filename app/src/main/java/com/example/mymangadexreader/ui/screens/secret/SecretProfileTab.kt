package com.example.mymangadexreader.ui.screens.secret

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.NhentaiLanguageFilter
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretBackupManager
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.secret.SecretOfflineManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretTagCatalogManager
import com.example.mymangadexreader.ui.viewmodel.secret.SecretProfileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecretProfileTab(
    onOpenAuthDialog: () -> Unit,
    onOpenCloudflare: () -> Unit,
    onLockClick: () -> Unit,
    viewModel: SecretProfileViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyEntries by SecretReadingHistoryManager.entriesFlow.collectAsStateWithLifecycle()
    val localFavorites by SecretFavoritesManager.localFavoritesFlow.collectAsStateWithLifecycle()
    val collections by SecretFavoritesManager.collectionsFlow.collectAsStateWithLifecycle()
    val defaultLang by SecretAuthManager.defaultLanguageFlow.collectAsStateWithLifecycle()
    val dbTagCount by SecretTagCatalogManager.tagCountFlow.collectAsStateWithLifecycle()
    val dbArtistCount by SecretTagCatalogManager.artistCountFlow.collectAsStateWithLifecycle()
    val catalogSyncState by SecretTagCatalogManager.syncStateFlow.collectAsStateWithLifecycle()

    var autoLockBg by remember { mutableStateOf(SecretAuthManager.autoLockOnBackground) }
    var allowSaveGallery by remember { mutableStateOf(SecretAuthManager.allowSaveToGallery) }
    var blurBlacklisted by remember { mutableStateOf(SecretAuthManager.blurBlacklistedInsteadOfHide) }
    var amoledTheme by remember { mutableStateOf(SecretAuthManager.secretAmoledTheme) }
    val mainAutoBackupEnabled = AppPreferences.autoBackupEnabled
    var encryptedBackupEnabled by remember { mutableStateOf(SecretBackupManager.isEnabled) }
    var showEnableBackupDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var isRestoringBackup by remember { mutableStateOf(false) }
    var showChangePwd by remember { mutableStateOf(false) }
    var showKeysSessionsDialog by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        statusMessage = null
    }

    if (showChangePwd) {
        SecretUnlockDialog(
            mode = SecretAuthDialogMode.CHANGE_PASSWORD,
            onDismiss = { showChangePwd = false },
            onSuccess = {
                showChangePwd = false
                statusMessage = "Đã đổi mật khẩu riêng tư"
            }
        )
    }

    if (showKeysSessionsDialog) {
        AccountSecurityManagementDialog(
            onMessage = { statusMessage = it },
            onDismiss = { showKeysSessionsDialog = false }
        )
    }

    if (showEnableBackupDialog) {
        EnableEncryptedBackupDialog(
            onDismiss = { showEnableBackupDialog = false },
            onConfirm = { password ->
                val ok = withContext(Dispatchers.Default) {
                    SecretBackupManager.enable(password)
                }
                showEnableBackupDialog = false
                if (ok) {
                    encryptedBackupEnabled = true
                    statusMessage = "Đã bật sao lưu mã hóa"
                } else {
                    encryptedBackupEnabled = false
                    statusMessage = "Kho mã hóa không khả dụng trên thiết bị này, không thể bật sao lưu mã hóa"
                }
            }
        )
    }

    pendingRestoreUri?.let { uri ->
        RestoreEncryptedBackupDialog(
            isRestoring = isRestoringBackup,
            onDismiss = {
                if (!isRestoringBackup) pendingRestoreUri = null
            },
            onConfirm = { password ->
                if (!isRestoringBackup) {
                    isRestoringBackup = true
                    scope.launch {
                        try {
                            val res = SecretBackupManager.restore(context, uri, password)
                            pendingRestoreUri = null
                            statusMessage = res.fold(
                                onSuccess = { count -> "Đã khôi phục $count mục" },
                                onFailure = { err -> err.message ?: "Khôi phục thất bại" }
                            )
                        } finally {
                            isRestoringBackup = false
                        }
                    }
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Hồ sơ riêng tư",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onLockClick) {
                        Icon(Icons.Default.Lock, contentDescription = "Khóa ngay")
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Account Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                if (uiState.isLoggedIn) {
                                    Text(
                                        text = uiState.user?.username ?: uiState.cachedUsername ?: "Đã kết nối Token",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = uiState.user?.id?.let { "User ID #$it" }
                                            ?: if (SecretAuthManager.isStaticApiKey()) "API Key (nhk_...)" else "Bearer Token",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text("Chế độ khách", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Nhập Auth Token để đồng bộ Favorites, Blacklist và Bình luận",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (uiState.isLoggedIn) {
                                IconButton(onClick = viewModel::loadProfile) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                                }
                            }
                        }

                        if (uiState.isLoading) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        uiState.error?.let { err ->
                            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenAuthDialog,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (uiState.isLoggedIn) "Đổi Token" else "Nhập Auth Token")
                            }
                            if (uiState.isLoggedIn) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.logoutNhentai()
                                        statusMessage = "Đã xóa Auth Token"
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Xóa")
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenCloudflare,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Xác thực Cloudflare (WebView)")
                        }

                        if (uiState.isLoggedIn) {
                            OutlinedButton(
                                onClick = { showKeysSessionsDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Quản lý API Key & Phiên đăng nhập")
                            }
                        }
                    }
                }

                // Local Encrypted Stats
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${localFavorites.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Yêu thích", style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${collections.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Bộ sưu tập", style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${historyEntries.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Đã đọc", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Tag & Artist Catalog DB
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Dữ liệu Tag & Tác giả (DB cục bộ)", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Đã lưu: $dbTagCount Tag • $dbArtistCount Tác giả",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (catalogSyncState.lastSyncedAt > 0L) {
                            val formattedTime = remember(catalogSyncState.lastSyncedAt) {
                                SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                    .format(Date(catalogSyncState.lastSyncedAt))
                            }
                            Text(
                                text = "Cập nhật lần cuối: $formattedTime",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (catalogSyncState.isSyncing) {
                            val progress = if (catalogSyncState.totalPages > 0) {
                                (catalogSyncState.currentPage.toFloat() / catalogSyncState.totalPages.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Đang tải ${catalogSyncState.currentTypeLabel} trang ${catalogSyncState.currentPage}/${catalogSyncState.totalPages.coerceAtLeast(1)} (đã lưu ${catalogSyncState.savedInCurrentRun} mục)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedButton(
                                onClick = { SecretTagCatalogManager.cancelSync() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dừng cập nhật")
                            }
                        } else {
                            if (catalogSyncState.error != null) {
                                Text(
                                    text = catalogSyncState.error ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = { SecretTagCatalogManager.startFullManualSync() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cập nhật danh sách Tag & Tác giả")
                            }
                        }
                    }
                }

                // Language Filter
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ngôn ngữ lọc mặc định", fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            NhentaiLanguageFilter.entries.forEach { lang ->
                                FilterChip(
                                    selected = defaultLang == lang,
                                    onClick = { SecretAuthManager.defaultLanguage = lang },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }
                    }
                }

                // Encrypted Backup
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Sao lưu mã hóa", fontWeight = FontWeight.Bold)
                        SecretSwitchRow(
                            title = "Sao lưu mã hóa",
                            subtitle = "Ghi kèm mỗi lần tự động sao lưu, vào cùng thư mục",
                            checked = encryptedBackupEnabled,
                            enabled = mainAutoBackupEnabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    showEnableBackupDialog = true
                                } else {
                                    SecretBackupManager.disable()
                                    encryptedBackupEnabled = false
                                    statusMessage = "Đã tắt sao lưu mã hóa"
                                }
                            }
                        )
                        if (!mainAutoBackupEnabled) {
                            Text(
                                text = "Hãy bật Tự động sao lưu trong Cài đặt ứng dụng trước",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                SecretModeManager.suppressNextAutoLock()
                                restoreBackupLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Khôi phục từ file")
                        }
                    }
                }

                // Security & Data Cleanup
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Bảo mật & Dữ liệu", fontWeight = FontWeight.Bold)
                        SecretSwitchRow(
                            title = "Tự khóa khi thu nhỏ app",
                            subtitle = "Tự động quay về bình thường khi chuyển sang ứng dụng khác",
                            checked = autoLockBg,
                            onCheckedChange = {
                                autoLockBg = it
                                SecretAuthManager.autoLockOnBackground = it
                            }
                        )

                        SecretSwitchRow(
                            title = "Cho phép lưu ảnh về máy",
                            subtitle = "Tắt mặc định để tránh lưu ảnh nhạy cảm vào thư viện máy",
                            checked = allowSaveGallery,
                            onCheckedChange = {
                                allowSaveGallery = it
                                SecretAuthManager.allowSaveToGallery = it
                            }
                        )

                        SecretSwitchRow(
                            title = "Làm mờ truyện dính Blacklist",
                            subtitle = "Bật: làm mờ ảnh bìa vẫn cho xem • Tắt: ẩn hẳn khỏi danh sách",
                            checked = blurBlacklisted,
                            onCheckedChange = {
                                blurBlacklisted = it
                                SecretAuthManager.blurBlacklistedInsteadOfHide = it
                            }
                        )

                        SecretSwitchRow(
                            title = "Nền đen tuyền (AMOLED)",
                            subtitle = "Áp dụng nền đen #000000 riêng cho khu vực riêng tư",
                            checked = amoledTheme,
                            onCheckedChange = {
                                amoledTheme = it
                                SecretAuthManager.secretAmoledTheme = it
                            }
                        )

                        HorizontalDivider()

                        OutlinedButton(
                            onClick = { showChangePwd = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Đổi mật khẩu khu vực riêng tư")
                        }

                        OutlinedButton(
                            onClick = {
                                NhentaiImageLoader.clearCaches(context)
                                SecretReadingHistoryManager.clearAll()
                                SecretBookmarkManager.clearAll()
                                SecretBackupManager.disable()
                                encryptedBackupEnabled = false
                                SecretFavoritesManager.clearAll()
                                SecretAuthManager.clearSearchHistory()
                                SecretAuthManager.clearSavedFilters()
                                SecretTagCatalogManager.clearCatalog()
                                SecretOfflineManager.clearAll(context)
                                statusMessage = "Đã xóa sạch lịch sử, yêu thích, offline, DB tag/tác giả và cache ảnh"
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dọn sạch dữ liệu riêng tư trên máy")
                        }

                        Button(
                            onClick = onLockClick,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Khóa & Trở về bình thường")
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun SecretSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
