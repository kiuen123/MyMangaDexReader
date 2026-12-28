package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.SecretBookmark
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretGallerySummary
import com.example.mymangadexreader.data.secret.SecretHistoryEntry
import com.example.mymangadexreader.data.secret.SecretReadingHistoryManager
import com.example.mymangadexreader.ui.screens.formatRelativeTime
import com.example.mymangadexreader.ui.viewmodel.secret.SecretFavoritesFilterTab
import com.example.mymangadexreader.ui.viewmodel.secret.SecretFavoritesViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretFavoritesTab(
    onGalleryClick: (Long) -> Unit,
    onOpenTag: (tagId: Long, tagName: String) -> Unit = { _, _ -> },
    onOpenAuthDialog: () -> Unit,
    onOpenCloudflare: () -> Unit,
    viewModel: SecretFavoritesViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()
    var itemToRemove by remember { mutableStateOf<SecretGallerySummary?>(null) }
    var showAddArtistDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    val shouldLoadMoreCloud by remember {
        derivedStateOf {
            if (uiState.selectedTab != SecretFavoritesFilterTab.CLOUD_FAVORITES) return@derivedStateOf false
            val layoutInfo = gridState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4 && uiState.hasMoreCloud && !uiState.isLoadingCloud && !uiState.isLoadingMoreCloud
        }
    }
    LaunchedEffect(shouldLoadMoreCloud) {
        if (shouldLoadMoreCloud) viewModel.loadMoreCloudFavorites()
    }

    itemToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToRemove = null },
            title = { Text("Xóa khỏi danh sách?") },
            text = { Text("Bỏ \"${target.title}\" khỏi mục \"${uiState.selectedTab.label}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    itemToRemove = null
                    viewModel.removeFavoriteItem(target)
                }) {
                    Text("Xóa", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToRemove = null }) { Text("Hủy") }
            }
        )
    }

    if (showAddArtistDialog) {
        var artistInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddArtistDialog = false },
            title = { Text("Thêm tác giả yêu thích", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = artistInput,
                    onValueChange = { artistInput = it },
                    label = { Text("Tên tác giả (Artist)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = artistInput.isNotBlank(),
                    onClick = {
                        viewModel.addFavoriteArtist(artistInput)
                        showAddArtistDialog = false
                    }
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showAddArtistDialog = false }) { Text("Hủy") }
            }
        )
    }

    val selectedTabIndex = SecretFavoritesFilterTab.entries.indexOf(uiState.selectedTab).coerceAtLeast(0)
    val visibleItems = remember(uiState) { uiState.visibleItems() }
    val visibleArtists = remember(uiState) { uiState.visibleArtists() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Thư viện yêu thích",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            if (uiState.selectedTab == SecretFavoritesFilterTab.CLOUD_FAVORITES && uiState.isLoggedIn) {
                                IconButton(
                                    onClick = { viewModel.pickRandomCloudFavorite(onGalleryClick) },
                                    enabled = !uiState.isPickingRandom
                                ) {
                                    if (uiState.isPickingRandom) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Casino, contentDescription = "Ngẫu nhiên trong Yêu thích")
                                    }
                                }
                            }
                            if (uiState.selectedTab == SecretFavoritesFilterTab.FAVORITE_ARTISTS) {
                                IconButton(onClick = { showAddArtistDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = "Thêm tác giả")
                                }
                            }
                            if (!uiState.isLoggedIn) {
                                TextButton(onClick = onOpenAuthDialog) {
                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Nhập Token")
                                }
                            } else {
                                IconButton(
                                    onClick = viewModel::refresh,
                                    enabled = !uiState.isLoadingCloud
                                ) {
                                    if (uiState.isLoadingCloud) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Sync, contentDescription = "Đồng bộ")
                                    }
                                }
                            }
                            IconButton(onClick = viewModel::refresh) {
                                Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.filterQuery,
                        onValueChange = viewModel::onFilterQueryChange,
                        placeholder = { Text("Lọc nhanh trong danh sách...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.filterQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onFilterQueryChange("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Xóa")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp,
                divider = {}
            ) {
                SecretFavoritesFilterTab.entries.forEach { tab ->
                    val count = uiState.countFor(tab)
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = tab.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (uiState.selectedTab == tab) FontWeight.SemiBold else FontWeight.Normal
                                )
                                if (count > 0) {
                                    Badge { Text("$count", fontSize = 10.sp) }
                                }
                            }
                        }
                    )
                }
            }

            HorizontalDivider()

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isCloudTab = uiState.selectedTab == SecretFavoritesFilterTab.CLOUD_FAVORITES
                val isArtistTab = uiState.selectedTab == SecretFavoritesFilterTab.FAVORITE_ARTISTS
                when {
                    isArtistTab -> {
                        if (visibleArtists.isEmpty()) {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = "Chưa có tác giả yêu thích nào",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Bấm nút ❤️ khi xem truyện theo tác giả hoặc bấm + ở góc trên để lưu.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                                Button(onClick = { showAddArtistDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Thêm tác giả")
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(visibleArtists, key = { it.name.lowercase() }) { artist ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenTag(artist.tagId, artist.name) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = artist.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "Lưu ${formatRelativeTime(artist.addedAt)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { viewModel.removeFavoriteArtist(artist.name) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa tác giả")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    isCloudTab && !uiState.isLoggedIn -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("Đồng bộ Yêu thích từ tài khoản", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Nhập Auth Token (nhk_...) để tải và đồng bộ danh sách Yêu thích trên tài khoản nHentai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onOpenAuthDialog) {
                                Text("Nhập Auth Token")
                            }
                        }
                    }

                    isCloudTab && uiState.isLoadingCloud && visibleItems.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    isCloudTab && uiState.error != null && visibleItems.isEmpty() -> {
                        SecretErrorState(
                            message = uiState.error ?: "Lỗi đồng bộ",
                            isCloudflareBlocked = uiState.isCloudflareBlocked,
                            onRetry = viewModel::refresh,
                            onOpenCloudflare = onOpenCloudflare,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    visibleItems.isEmpty() -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.outlineVariant
                            )
                            Text(
                                text = "Chưa có truyện nào",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Nhấn giữ vào thẻ truyện để bỏ khỏi danh sách",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 160.dp),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleItems, key = { "${uiState.selectedTab.name}_${it.id}" }) { item ->
                                SecretGalleryCard(
                                    item = item,
                                    onClick = { onGalleryClick(item.id) },
                                    onLongClick = { itemToRemove = item }
                                )
                            }
                            if (isCloudTab && uiState.isLoadingMoreCloud) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    }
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
fun SecretHistoryTab(
    onOpenReader: (galleryId: Long, initialPage: Int) -> Unit,
    onOpenDetail: (Long) -> Unit
) {
    val entries by SecretReadingHistoryManager.entriesFlow.collectAsStateWithLifecycle()
    val bookmarks by SecretBookmarkManager.bookmarksFlow.collectAsStateWithLifecycle()
    var selectedSubTab by remember { mutableIntStateOf(0) } // 0 = Lịch sử, 1 = Dấu trang
    var showClearDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    if (showClearDialog) {
        val clearingBookmarks = selectedSubTab == 1
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(if (clearingBookmarks) "Xóa dấu trang?" else "Xóa lịch sử đọc?") },
            text = {
                Text(
                    if (clearingBookmarks) "Xóa toàn bộ dấu trang trong khu vực riêng tư?"
                    else "Xóa toàn bộ lịch sử đọc trong khu vực riêng tư?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (clearingBookmarks) SecretBookmarkManager.clearAll()
                    else SecretReadingHistoryManager.clearAll()
                    showClearDialog = false
                }) {
                    Text("Xóa hết", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Hủy") }
            }
        )
    }

    val hasItemsInCurrentTab = if (selectedSubTab == 0) entries.isNotEmpty() else bookmarks.isNotEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Đọc gần đây",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasItemsInCurrentTab) {
                            IconButton(onClick = { showClearDialog = true }) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "Xóa hết")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedSubTab == 0,
                            onClick = { selectedSubTab = 0 },
                            label = { Text("Lịch sử") }
                        )
                        FilterChip(
                            selected = selectedSubTab == 1,
                            onClick = { selectedSubTab = 1 },
                            label = { Text("Dấu trang (${bookmarks.size})") }
                        )
                    }
                }
            }

            if (selectedSubTab == 0) {
                if (entries.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.outlineVariant
                            )
                            Text(
                                text = "Chưa có lịch sử đọc",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(entries, key = { it.galleryId }) { entry ->
                            SecretHistoryRow(
                                entry = entry,
                                onOpenReader = { onOpenReader(entry.galleryId, entry.currentPage) },
                                onOpenDetail = { onOpenDetail(entry.galleryId) },
                                onRemove = { SecretReadingHistoryManager.removeEntry(entry.galleryId) }
                            )
                        }
                    }
                }
            } else {
                if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.outlineVariant
                            )
                            Text(
                                text = "Chưa có dấu trang nào",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(bookmarks, key = { "${it.galleryId}:${it.pageIndex}" }) { bookmark ->
                            SecretBookmarkRow(
                                bookmark = bookmark,
                                onOpenReader = { onOpenReader(bookmark.galleryId, bookmark.pageIndex) },
                                onOpenDetail = { onOpenDetail(bookmark.galleryId) },
                                onRemove = {
                                    SecretBookmarkManager.delete(bookmark)
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Đã xóa dấu trang",
                                            actionLabel = "Hoàn tác",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            SecretBookmarkManager.save(bookmark)
                                        }
                                    }
                                }
                            )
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
private fun SecretBookmarkRow(
    bookmark: SecretBookmark,
    onOpenReader: () -> Unit,
    onOpenDetail: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { NhentaiImageLoader.get(context) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenReader),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = bookmark.coverUrl,
                imageLoader = imageLoader,
                contentDescription = bookmark.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenDetail)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = bookmark.title.ifBlank { "#${bookmark.galleryId}" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Trang ${bookmark.pageIndex + 1}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                if (bookmark.note.isNotBlank()) {
                    Text(
                        text = bookmark.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa")
            }
        }
    }
}

@Composable
private fun SecretHistoryRow(
    entry: SecretHistoryEntry,
    onOpenReader: () -> Unit,
    onOpenDetail: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { NhentaiImageLoader.get(context) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenReader),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = entry.coverUrl,
                imageLoader = imageLoader,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenDetail)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "#${entry.galleryId} • Trang ${entry.currentPage + 1}/${entry.numPages.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = formatRelativeTime(entry.lastReadAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa")
            }
        }
    }
}
