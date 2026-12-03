package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.secret.NhentaiSortOption
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.ui.viewmodel.secret.SecretTaggedViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretTaggedScreen(
    tagId: Long,
    tagName: String,
    onBack: () -> Unit,
    onGalleryClick: (Long) -> Unit,
    viewModel: SecretTaggedViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteArtists by SecretFavoritesManager.favoriteArtistsFlow.collectAsStateWithLifecycle()
    val isFavArtist = remember(favoriteArtists, tagId, tagName) {
        favoriteArtists.any { (tagId > 0L && it.tagId == tagId) || it.name.equals(tagName, ignoreCase = true) }
    }
    val gridState = rememberLazyGridState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showCloudflareDialog by remember { mutableStateOf(false) }

    LaunchedEffect(tagId, tagName) {
        viewModel.load(tagId, tagName)
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4 && uiState.hasMore && !uiState.isLoading && !uiState.isLoadingMore
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadMore()
    }

    if (showCloudflareDialog) {
        NhentaiCloudflareWebViewDialog(
            onDismiss = { showCloudflareDialog = false },
            onCompleted = {
                showCloudflareDialog = false
                viewModel.refresh()
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "#$tagName",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val added = SecretFavoritesManager.toggleFavoriteArtist(tagId, tagName)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (added) "Đã lưu \"$tagName\" vào Tác giả yêu thích"
                                else "Đã bỏ \"$tagName\" khỏi Tác giả yêu thích"
                            )
                        }
                    }) {
                        Icon(
                            imageVector = if (isFavArtist) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Lưu tác giả yêu thích"
                        )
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
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NhentaiSortOption.entries.forEach { option ->
                    FilterChip(
                        selected = uiState.sortOption == option,
                        onClick = { viewModel.selectSort(option) },
                        label = { Text(option.displayName) }
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    uiState.isLoading && uiState.galleries.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    uiState.error != null && uiState.galleries.isEmpty() -> {
                        SecretErrorState(
                            message = uiState.error ?: "Lỗi tải tag",
                            isCloudflareBlocked = uiState.isCloudflareBlocked,
                            onRetry = viewModel::refresh,
                            onOpenCloudflare = { showCloudflareDialog = true },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    uiState.galleries.isEmpty() -> {
                        Text(
                            text = "Không có kết quả nào",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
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
                            items(uiState.galleries, key = { it.id }) { gallery ->
                                SecretGalleryCard(
                                    item = gallery.toSummary(),
                                    onClick = { onGalleryClick(gallery.id) }
                                )
                            }
                            if (uiState.isLoadingMore) {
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
    }
}
