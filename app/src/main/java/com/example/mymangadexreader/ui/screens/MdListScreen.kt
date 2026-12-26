package com.example.mymangadexreader.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.ui.components.GuestLoginPrompt
import com.example.mymangadexreader.ui.viewmodel.MdListViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MdListTab(
    modifier: Modifier = Modifier,
    onMangaClick: (String) -> Unit,
    onOpenPublicList: (String) -> Unit = {},
    onLoginClick: () -> Unit = {},
    viewModel: MdListViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showOpenPublicDialog by remember { mutableStateOf(false) }

    if (showOpenPublicDialog) {
        OpenPublicMdListDialog(
            onDismiss = { showOpenPublicDialog = false },
            onConfirm = { listId ->
                showOpenPublicDialog = false
                onOpenPublicList(listId)
            }
        )
    }

    if (!uiState.isLoggedIn) {
        Column(modifier = modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "MDLists",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalButton(onClick = { showOpenPublicDialog = true }) {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mở list bạn bè")
                    }
                }
            }
            GuestLoginPrompt(
                title = "MDLists của tôi",
                description = "Đăng nhập tài khoản MangaDex để tạo danh sách cá nhân, hoặc nhấn \"Mở list bạn bè\" để xem MDList công khai qua ID/link.",
                onLoginClick = onLoginClick,
                modifier = Modifier.weight(1f)
            )
        }
        return
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var listToEdit by remember { mutableStateOf<MdListData?>(null) }
    var listToDelete by remember { mutableStateOf<MdListData?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    // Handle back button when a list is selected
    BackHandler(enabled = uiState.selectedList != null) {
        viewModel.clearSelectedList()
    }

    if (showCreateDialog) {
        MdListEditDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, vis ->
                viewModel.createList(name, vis)
                showCreateDialog = false
            }
        )
    }

    if (listToEdit != null) {
        MdListEditDialog(
            initialName = listToEdit!!.attributes.name,
            initialVisibility = listToEdit!!.attributes.visibility,
            isEdit = true,
            onDismiss = { listToEdit = null },
            onConfirm = { name, vis ->
                viewModel.updateList(listToEdit!!.id, name, vis, listToEdit!!.attributes.version)
                listToEdit = null
            }
        )
    }

    if (listToDelete != null) {
        AlertDialog(
            onDismissRequest = { listToDelete = null },
            title = { Text("Xóa danh sách?") },
            text = {
                Text("Bạn có chắc muốn xóa danh sách \"${listToDelete!!.attributes.name}\"? Hành động này không thể hoàn tác.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteList(listToDelete!!.id)
                        listToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Xóa")
                }
            },
            dismissButton = {
                TextButton(onClick = { listToDelete = null }) {
                    Text("Hủy")
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top bar
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.selectedList != null) {
                        val currentList = uiState.selectedList!!
                        IconButton(onClick = { viewModel.clearSelectedList() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = currentList.attributes.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { listToEdit = currentList }) {
                            Icon(Icons.Default.Edit, contentDescription = "Sửa danh sách")
                        }
                        IconButton(onClick = { listToDelete = currentList }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Xóa danh sách",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        Text(
                            "MDLists của tôi",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        IconButton(onClick = { showOpenPublicDialog = true }) {
                            Icon(Icons.Default.Link, contentDescription = "Mở MDList công khai")
                        }
                        IconButton(onClick = { showCreateDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Tạo danh sách")
                        }
                    }
                }
            }

            if (uiState.isMutating) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    // ── List overview ──────────────────────────────────────────────
                    uiState.selectedList == null -> {
                        when {
                            uiState.isLoading -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }
                            uiState.error != null -> {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = uiState.error ?: "Lỗi",
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                    Button(onClick = viewModel::loadLists) { Text("Thử lại") }
                                }
                            }
                            uiState.lists.isEmpty() && uiState.followedLists.isEmpty() -> {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Chưa có danh sách nào.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(onClick = { showCreateDialog = true }) {
                                        Icon(Icons.Default.Add, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Tạo danh sách mới")
                                    }
                                }
                            }
                            else -> {
                                LazyColumn(contentPadding = PaddingValues(12.dp)) {
                                    if (uiState.lists.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = "Danh sách của tôi (${uiState.lists.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(bottom = 8.dp)
                                            )
                                        }
                                        items(uiState.lists, key = { it.id }) { list ->
                                            MdListCard(
                                                list = list,
                                                onClick = { viewModel.selectList(list) },
                                                onEdit = { listToEdit = list },
                                                onDelete = { listToDelete = list }
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }
                                    }
                                    if (uiState.followedLists.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = "MDList đang theo dõi (${uiState.followedLists.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp)
                                            )
                                        }
                                        items(uiState.followedLists, key = { "f_${it.id}" }) { list ->
                                            Card(
                                                onClick = { onOpenPublicList(list.id) },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        Icons.Default.Public,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = list.attributes.name,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${list.getMangaCount()} truyện • Đang theo dõi",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Selected list manga grid ────────────────────────────────────
                    else -> {
                        when {
                            uiState.isMangaLoading -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }
                            uiState.mangaError != null -> {
                                Column(
                                    modifier = Modifier.align(Alignment.Center),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        uiState.mangaError ?: "Lỗi",
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                    Button(onClick = { viewModel.selectList(uiState.selectedList!!) }) {
                                        Text("Thử lại")
                                    }
                                }
                            }
                            uiState.listManga.isEmpty() -> {
                                Text(
                                    "Danh sách này trống.",
                                    modifier = Modifier.align(Alignment.Center),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            else -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 150.dp),
                                    contentPadding = PaddingValues(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(uiState.listManga, key = { it.id }) { manga ->
                                        Box {
                                            MangaCard(
                                                manga = manga,
                                                onClick = { onMangaClick(manga.id) }
                                            )
                                            IconButton(
                                                onClick = { viewModel.removeMangaFromSelectedList(manga.id) },
                                                modifier = Modifier.align(Alignment.TopEnd)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                                    tonalElevation = 2.dp,
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Xóa khỏi danh sách",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MdListCard(
    list: MdListData,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isPublic = list.attributes.visibility == "public"
    var showMenu by remember { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isPublic) Icons.Default.Public else Icons.Default.Lock,
                contentDescription = null,
                tint = if (isPublic) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = list.attributes.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${list.getMangaCount()} truyện • ${if (isPublic) "Công khai" else "Riêng tư"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu")
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Sửa danh sách") },
                        onClick = {
                            showMenu = false
                            onEdit()
                        },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = { Text("Xóa", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MdListEditDialog(
    initialName: String = "",
    initialVisibility: String = "private",
    isEdit: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var visibility by remember { mutableStateOf(initialVisibility) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Sửa danh sách" else "Tạo danh sách mới") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên danh sách") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = visibility == "public",
                        onCheckedChange = { visibility = if (it) "public" else "private" }
                    )
                    Text("Công khai")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), visibility) },
                enabled = name.isNotBlank()
            ) {
                Text(if (isEdit) "Lưu" else "Tạo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun OpenPublicMdListDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    val extractedId = remember(input) { MdListLinkParser.extractListId(input) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mở MDList công khai") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Dán đường dẫn mangadex.org/list/... hoặc nhập UUID danh sách công khai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Link hoặc ID danh sách") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    isError = input.isNotBlank() && extractedId == null
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { extractedId?.let(onConfirm) },
                enabled = extractedId != null
            ) { Text("Mở") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
