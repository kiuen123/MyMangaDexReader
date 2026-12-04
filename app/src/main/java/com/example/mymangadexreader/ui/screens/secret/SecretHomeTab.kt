package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.secret.NhentaiLanguageFilter
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiSortOption
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretTagCatalogManager
import com.example.mymangadexreader.ui.viewmodel.secret.SecretHomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretHomeTab(
    onGalleryClick: (Long) -> Unit,
    onLockClick: () -> Unit,
    onOpenCloudflare: () -> Unit,
    onOpenFilterTab: () -> Unit = {},
    viewModel: SecretHomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    var searchFocused by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Khám phá",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row {
                            IconButton(
                                onClick = { viewModel.pickRandomGallery(onGalleryClick) },
                                enabled = !uiState.isPickingRandom
                            ) {
                                if (uiState.isPickingRandom) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Casino, contentDescription = "Ngẫu nhiên")
                                }
                            }
                            IconButton(onClick = onOpenFilterTab) {
                                BadgedBox(
                                    badge = {
                                        if (uiState.activeFilterCount > 0) {
                                            Badge { Text("${uiState.activeFilterCount}") }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.FilterList, contentDescription = "Bộ lọc")
                                }
                            }
                            IconButton(onClick = onLockClick) {
                                Icon(Icons.Default.Lock, contentDescription = "Khóa ngay")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = {
                            searchFocused = true
                            viewModel.onQueryChange(it)
                        },
                        placeholder = { Text("Tìm tên, tag, hoặc nhập mã số (#)...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    viewModel.onQueryChange("")
                                    searchFocused = false
                                }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Xóa")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            focusManager.clearFocus()
                            searchFocused = false
                            viewModel.submitSearch()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )

                    uiState.directNumericId?.let { numericId ->
                        AssistChip(
                            onClick = {
                                focusManager.clearFocus()
                                searchFocused = false
                                onGalleryClick(numericId)
                            },
                            label = { Text("Mở trực tiếp mã #$numericId") },
                            leadingIcon = {
                                Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    if (searchFocused && uiState.searchQuery.isBlank() && searchHistory.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            searchHistory.take(8).forEach { hist ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        searchFocused = false
                                        focusManager.clearFocus()
                                        viewModel.submitSearch(hist)
                                    },
                                    label = { Text(hist, maxLines = 1) },
                                    leadingIcon = {
                                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Clear,
                                            contentDescription = "Xóa",
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { viewModel.removeSearchHistory(hist) }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NhentaiSortOption.entries.forEach { option ->
                            FilterChip(
                                selected = uiState.sortOption == option,
                                onClick = { viewModel.selectSortOption(option) },
                                label = { Text(option.displayName) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NhentaiLanguageFilter.entries.forEach { lang ->
                            FilterChip(
                                selected = uiState.languageFilter == lang,
                                onClick = { viewModel.selectLanguageFilter(lang) },
                                label = { Text(lang.displayName) }
                            )
                        }
                    }
                }
            }

            if (uiState.isLoading && uiState.galleries.isNotEmpty()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (uiState.error != null && uiState.galleries.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                            message = uiState.error ?: "Lỗi kết nối",
                            isCloudflareBlocked = uiState.isCloudflareBlocked,
                            onRetry = viewModel::refresh,
                            onOpenCloudflare = onOpenCloudflare,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    uiState.galleries.isEmpty() -> {
                        Text(
                            text = "Không tìm thấy kết quả phù hợp",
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
                                    onClick = { onGalleryClick(gallery.id) },
                                    isBlacklisted = NhentaiRepository.isGalleryBlacklisted(gallery)
                                )
                            }
                            if (uiState.isLoadingMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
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
