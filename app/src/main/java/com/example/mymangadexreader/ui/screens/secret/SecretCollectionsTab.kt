package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.ui.components.CoverGrid
import com.example.mymangadexreader.ui.components.CoverGridStyle
import com.example.mymangadexreader.ui.viewmodel.secret.SecretCollectionsViewModel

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
                    CoverGrid(
                        style = CoverGridStyle.Comfortable,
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
