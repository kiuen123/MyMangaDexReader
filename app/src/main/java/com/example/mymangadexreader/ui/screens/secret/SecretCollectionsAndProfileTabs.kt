package com.example.mymangadexreader.ui.screens.secret

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.secret.NhentaiApiKeyDto
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.NhentaiLanguageFilter
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiSessionDto
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretBackupManager
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.secret.SecretOfflineManager
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.data.secret.SecretTagCatalogManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.mymangadexreader.ui.viewmodel.secret.SecretCollectionsViewModel
import com.example.mymangadexreader.ui.viewmodel.secret.SecretProfileViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SecretCollectionsTab(
    onGalleryClick: (Long) -> Unit,
    onOpenAuthDialog: () -> Unit,
    viewModel: SecretCollectionsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var subTab by remember { mutableIntStateOf(0) } // 0 = Bộ sưu tập, 1 = Blacklist
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingCollection by remember { mutableStateOf<SecretCollection?>(null) }
    var showOpenIdDialog by remember { mutableStateOf(false) }
    var showAddBlacklistDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    if (showCreateDialog) {
        CollectionEditDialog(
            initialName = "",
            initialDescription = "",
            title = "Tạo bộ sưu tập mới",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc ->
                showCreateDialog = false
                viewModel.createCollection(name, desc)
            }
        )
    }

    editingCollection?.let { col ->
        CollectionEditDialog(
            initialName = col.name,
            initialDescription = col.description,
            title = "Sửa bộ sưu tập",
            onDismiss = { editingCollection = null },
            onConfirm = { name, desc ->
                editingCollection = null
                viewModel.updateCollection(col.id, name, desc)
            }
        )
    }

    if (showOpenIdDialog) {
        NumericIdPromptDialog(
            title = "Mở nhanh theo mã số",
            label = "Mã số Gallery (vd: 177013)",
            onDismiss = { showOpenIdDialog = false },
            onConfirm = { id ->
                showOpenIdDialog = false
                onGalleryClick(id)
            }
        )
    }

    if (showAddBlacklistDialog) {
        NumericIdPromptDialog(
            title = "Thêm Tag vào Blacklist",
            label = "Tag ID",
            onDismiss = { showAddBlacklistDialog = false },
            onConfirm = { tagId ->
                showAddBlacklistDialog = false
                viewModel.addBlacklistTagById(tagId)
            }
        )
    }

    val selectedCollection = uiState.selectedCollection

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (selectedCollection != null) {
                            IconButton(onClick = { viewModel.openCollection(null) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                            }
                        }
                        Text(
                            text = selectedCollection?.name ?: "Bộ sưu tập & Chặn",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalButton(onClick = { showOpenIdDialog = true }) {
                            Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mở #id")
                        }
                        if (selectedCollection == null && subTab == 0) {
                            IconButton(onClick = { showCreateDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = "Tạo bộ sưu tập")
                            }
                        }
                    }
                }
            }

            if (selectedCollection != null) {
                if (selectedCollection.items.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Bộ sưu tập trống. Mở chi tiết truyện để thêm vào đây.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(selectedCollection.items, key = { it.id }) { item ->
                            SecretGalleryCard(
                                item = item,
                                onClick = { onGalleryClick(item.id) },
                                onLongClick = { viewModel.removeFromSelectedCollection(item.id) }
                            )
                        }
                    }
                }
            } else {
                TabRow(selectedTabIndex = subTab) {
                    Tab(
                        selected = subTab == 0,
                        onClick = { subTab = 0 },
                        text = { Text("Bộ sưu tập (${uiState.collections.size})") }
                    )
                    Tab(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        text = { Text("Blacklist (${uiState.blacklistTags.size})") }
                    )
                }

                if (subTab == 0) {
                    if (uiState.collections.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.CollectionsBookmark,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text("Chưa có bộ sưu tập riêng nào")
                                Button(onClick = { showCreateDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tạo bộ sưu tập")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.collections, key = { it.id }) { col ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.openCollection(col.id) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(col.name, fontWeight = FontWeight.Bold)
                                            if (col.description.isNotBlank()) {
                                                Text(
                                                    col.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2
                                                )
                                            }
                                            Text(
                                                "${col.items.size} truyện",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = { editingCollection = col }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Sửa")
                                        }
                                        IconButton(onClick = { viewModel.deleteCollection(col.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Xóa")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (!uiState.isLoggedIn) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(56.dp))
                                Text("Đồng bộ Blacklist từ tài khoản", fontWeight = FontWeight.Bold)
                                Text(
                                    "Nhập Auth Token (nhk_...) để tải và quản lý các tag bị chặn trên nHentai.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(onClick = onOpenAuthDialog) {
                                    Text("Nhập Auth Token")
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Tag đang chặn", fontWeight = FontWeight.SemiBold)
                                Row {
                                    IconButton(onClick = { showAddBlacklistDialog = true }) {
                                        Icon(Icons.Default.Add, contentDescription = "Thêm Tag ID")
                                    }
                                    IconButton(onClick = viewModel::loadBlacklist) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Tải lại")
                                    }
                                }
                            }
                            if (uiState.isLoadingBlacklist) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            uiState.blacklistError?.let { err ->
                                Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            ) {
                                uiState.blacklistTags.forEach { tag ->
                                    InputChip(
                                        selected = false,
                                        onClick = { viewModel.removeBlacklistTag(tag.id) },
                                        label = {
                                            Text(tag.name.ifBlank { "#${tag.id}" })
                                        },
                                        trailingIcon = {
                                            Icon(Icons.Default.Delete, contentDescription = "Bỏ chặn", modifier = Modifier.size(14.dp))
                                        }
                                    )
                                }
                            }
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
private fun CollectionEditDialog(
    initialName: String,
    initialDescription: String,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên bộ sưu tập") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Ghi chú (tùy chọn)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name, description) }
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun NumericIdPromptDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { ch -> ch.isDigit() } },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = input.toLongOrNull()?.let { it > 0L } == true,
                onClick = { input.toLongOrNull()?.let(onConfirm) }
            ) {
                Text("Xác nhận")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Sao lưu mã hóa", fontWeight = FontWeight.Medium)
                                Text(
                                    "Ghi kèm mỗi lần tự động sao lưu, vào cùng thư mục",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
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
                        }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Tự khóa khi thu nhỏ app", fontWeight = FontWeight.Medium)
                                Text(
                                    "Tự động quay về bình thường khi chuyển sang ứng dụng khác",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoLockBg,
                                onCheckedChange = {
                                    autoLockBg = it
                                    SecretAuthManager.autoLockOnBackground = it
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Cho phép lưu ảnh về máy", fontWeight = FontWeight.Medium)
                                Text(
                                    "Tắt mặc định để tránh lưu ảnh nhạy cảm vào thư viện máy",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = allowSaveGallery,
                                onCheckedChange = {
                                    allowSaveGallery = it
                                    SecretAuthManager.allowSaveToGallery = it
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Làm mờ truyện dính Blacklist", fontWeight = FontWeight.Medium)
                                Text(
                                    "Bật: làm mờ ảnh bìa vẫn cho xem • Tắt: ẩn hẳn khỏi danh sách",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = blurBlacklisted,
                                onCheckedChange = {
                                    blurBlacklisted = it
                                    SecretAuthManager.blurBlacklistedInsteadOfHide = it
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("Nền đen tuyền (AMOLED)", fontWeight = FontWeight.Medium)
                                Text(
                                    "Áp dụng nền đen #000000 riêng cho khu vực riêng tư",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = amoledTheme,
                                onCheckedChange = {
                                    amoledTheme = it
                                    SecretAuthManager.secretAmoledTheme = it
                                }
                            )
                        }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountSecurityManagementDialog(
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tabIndex by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var keys by remember { mutableStateOf<List<NhentaiApiKeyDto>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<NhentaiSessionDto>>(emptyList()) }
    var newKeyName by remember { mutableStateOf("") }
    var createdKeySecret by remember { mutableStateOf<String?>(null) }

    fun reload() {
        isLoading = true
        error = null
        scope.launch {
            if (tabIndex == 0) {
                when (val res = NhentaiRepository.getApiKeys()) {
                    is NhentaiResult.Success -> keys = res.data
                    is NhentaiResult.Error -> error = res.message
                }
            } else {
                when (val res = NhentaiRepository.getAuthSessions()) {
                    is NhentaiResult.Success -> sessions = res.data
                    is NhentaiResult.Error -> error = res.message
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(tabIndex) {
        reload()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("API Key & Phiên đăng nhập", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = tabIndex) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("API Keys") })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Phiên") })
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else if (error != null) {
                    Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } else if (tabIndex == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newKeyName,
                            onValueChange = { newKeyName = it },
                            label = { Text("Tên Key mới") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = newKeyName.isNotBlank(),
                            onClick = {
                                val label = newKeyName.trim()
                                newKeyName = ""
                                scope.launch {
                                    when (val res = NhentaiRepository.createApiKey(label)) {
                                        is NhentaiResult.Success -> {
                                            createdKeySecret = res.data.key
                                            reload()
                                        }
                                        is NhentaiResult.Error -> onMessage(res.message)
                                    }
                                }
                            }
                        ) { Text("Tạo") }
                    }

                    createdKeySecret?.let { sec ->
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Key mới: $sec",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(keys, key = { it.id }) { k ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(k.name.ifBlank { k.id }, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        k.prefix?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            when (val res = NhentaiRepository.revokeApiKey(k.id)) {
                                                is NhentaiResult.Success -> {
                                                    onMessage("Đã thu hồi API Key")
                                                    reload()
                                                }
                                                is NhentaiResult.Error -> onMessage(res.message)
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Thu hồi", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                when (val res = NhentaiRepository.logoutAllSessions()) {
                                    is NhentaiResult.Success -> {
                                        onMessage("Đã đăng xuất tất cả phiên")
                                        reload()
                                    }
                                    is NhentaiResult.Error -> onMessage(res.message)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Đăng xuất tất cả thiết bị khác")
                    }

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sessions, key = { it.id }) { s ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = (s.userAgent ?: s.id).take(48),
                                            fontWeight = if (s.current) FontWeight.Bold else FontWeight.Medium,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = buildString {
                                                s.ipAddress?.let { append(it) }
                                                if (s.current) append(" • Hiện tại")
                                            }.ifBlank { s.id },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!s.current) {
                                        IconButton(onClick = {
                                            scope.launch {
                                                when (val res = NhentaiRepository.revokeSession(s.id)) {
                                                    is NhentaiResult.Success -> {
                                                        onMessage("Đã thu hồi phiên")
                                                        reload()
                                                    }
                                                    is NhentaiResult.Error -> onMessage(res.message)
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Thu hồi", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
private fun EnableEncryptedBackupDialog(
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    val tooShort = password.length < 8
    val mismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val canConfirm = !isSaving && !tooShort && password == confirmPassword

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Bật sao lưu mã hóa", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Quên mật khẩu này thì không thể khôi phục. Không nên trùng với mật khẩu mở khóa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Mật khẩu sao lưu (tối thiểu 8 ký tự)") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Nhập lại mật khẩu sao lưu") },
                    singleLine = true,
                    enabled = !isSaving,
                    isError = mismatch,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                if (mismatch) {
                    Text(
                        text = "Hai mật khẩu chưa khớp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canConfirm,
                onClick = {
                    isSaving = true
                    scope.launch {
                        try {
                            onConfirm(password)
                        } finally {
                            isSaving = false
                        }
                    }
                }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đang bật...")
                } else {
                    Text("Bật")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
private fun RestoreEncryptedBackupDialog(
    isRestoring: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Khôi phục từ file mã hóa", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Mật khẩu sao lưu") },
                singleLine = true,
                enabled = !isRestoring,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = !isRestoring && password.isNotEmpty(),
                onClick = { onConfirm(password) }
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đang khôi phục...")
                } else {
                    Text("Khôi phục")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isRestoring, onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
