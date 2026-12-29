package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.ui.components.CoverGrid
import com.example.mymangadexreader.ui.components.CoverGridStyle
import com.example.mymangadexreader.ui.components.ErrorState
import com.example.mymangadexreader.ui.components.LanguagePickerDialog
import com.example.mymangadexreader.ui.components.LoadMoreEffect
import com.example.mymangadexreader.ui.components.MangaCard
import com.example.mymangadexreader.ui.components.loadMoreFooter
import com.example.mymangadexreader.ui.viewmodel.HomeSearchMode
import com.example.mymangadexreader.ui.viewmodel.HomeViewModel
import com.example.mymangadexreader.ui.viewmodel.MangaSortOption
import com.example.mymangadexreader.ui.viewmodel.shouldAutoLoadMore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllMangaTab(
    modifier: Modifier = Modifier,
    onMangaClick: (String) -> Unit,
    onAuthorClick: (authorId: String, authorName: String) -> Unit = { _, _ -> },
    onGroupClick: (groupId: String, groupName: String) -> Unit = { _, _ -> },
    onUpdatesClick: () -> Unit = {},
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val savedPresets by viewModel.savedPresets.collectAsStateWithLifecycle()
    val unreadUpdateCount by UpdateNotificationManager.unreadCountFlow.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    var showLangPicker by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var isSearchFocused by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    // Language picker dialog
    if (showLangPicker) {
        LanguagePickerDialog(
            currentLanguage = uiState.selectedLanguage,
            onLanguageSelected = { lang ->
                LanguagePreference.setLanguage(lang)
            },
            onDismiss = { showLangPicker = false }
        )
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            availableTags = uiState.availableTags,
            savedPresets = savedPresets,
            initialStatuses = uiState.selectedStatuses,
            initialTagIds = uiState.selectedTagIds,
            initialExcludedTagIds = uiState.excludedTagIds,
            initialOriginalLanguages = uiState.selectedOriginalLanguages,
            initialDemographics = uiState.selectedDemographics,
            initialSort = uiState.sortOption,
            onApply = { statuses, tagIds, excludedTagIds, origLangs, demographics, sort ->
                viewModel.applyFilters(statuses, tagIds, excludedTagIds, origLangs, demographics, sort)
                showFilterSheet = false
            },
            onSavePreset = { name, statuses, tagIds, excludedTagIds, origLangs, demographics, sort ->
                viewModel.saveCurrentFilterPreset(name, statuses, tagIds, excludedTagIds, origLangs, demographics, sort)
            },
            onApplyPreset = { preset ->
                viewModel.applySavedPreset(preset)
                showFilterSheet = false
            },
            onDeletePreset = { id -> viewModel.deleteSavedPreset(id) },
            onClear = {
                viewModel.clearFilters()
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    LoadMoreEffect(
        state = gridState,
        shouldLoad = { lastVisible, _ ->
            shouldAutoLoadMore(uiState.mangaList.size, lastVisible, uiState.hasMore, uiState.isLoadingMore, uiState.loadMoreFailed)
        },
        onLoadMore = viewModel::loadMore
    )

    LaunchedEffect(
        uiState.sortOption,
        uiState.selectedStatuses,
        uiState.selectedTagIds,
        uiState.excludedTagIds,
        uiState.selectedOriginalLanguages,
        uiState.selectedDemographics,
        uiState.searchQuery
    ) {
        if (gridState.firstVisibleItemIndex > 0) {
            gridState.scrollToItem(0)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Inline top bar
            Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Tất cả truyện",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.pickRandomManga(onMangaClick) },
                                enabled = !uiState.isPickingRandom
                            ) {
                                if (uiState.isPickingRandom) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        Icons.Default.Casino,
                                        contentDescription = "Truyện ngẫu nhiên"
                                    )
                                }
                            }
                            IconButton(onClick = onUpdatesClick) {
                            BadgedBox(
                                badge = {
                                    if (unreadUpdateCount > 0) {
                                        Badge { Text("$unreadUpdateCount") }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Default.Notifications,
                                    contentDescription = "Truyện mới cập nhật"
                                )
                            }
                        }
                        // Language button
                        FilledTonalButton(
                            onClick = { showLangPicker = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${uiState.selectedLanguage.flag} ${uiState.selectedLanguage.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.Language,
                                contentDescription = "Chọn ngôn ngữ",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::onSearchQueryChange,
                        placeholder = {
                            Text(
                                when (uiState.searchMode) {
                                    HomeSearchMode.MANGA -> "Tìm kiếm truyện..."
                                    HomeSearchMode.AUTHOR -> "Tìm tác giả / họa sĩ..."
                                    HomeSearchMode.GROUP -> "Tìm nhóm dịch..."
                                }
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Xóa")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isSearchFocused = it.isFocused },
                        shape = RoundedCornerShape(24.dp)
                    )
                    if (uiState.searchMode == HomeSearchMode.MANGA) {
                        FilledTonalIconButton(onClick = { showFilterSheet = true }) {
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
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeSearchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.searchMode == mode,
                            onClick = { viewModel.selectSearchMode(mode) },
                            label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (isSearchFocused && searchHistory.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = "Lịch sử tìm kiếm",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        searchHistory.forEach { query ->
                            InputChip(
                                selected = false,
                                onClick = { viewModel.selectSearchHistory(query) },
                                label = { Text(query, style = MaterialTheme.typography.labelSmall) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Xóa",
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { viewModel.removeSearchHistory(query) }
                                    )
                                }
                            )
                        }
                        TextButton(
                            onClick = { viewModel.clearSearchHistory() },
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            Text("Xóa hết", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (uiState.searchMode == HomeSearchMode.MANGA) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MangaSortOption.entries.forEach { option ->
                            FilterChip(
                                selected = uiState.sortOption == option,
                                onClick = { viewModel.selectSortOption(option) },
                                label = { Text(option.displayName) }
                            )
                        }
                        savedPresets.forEach { preset ->
                            AssistChip(
                                onClick = { viewModel.applySavedPreset(preset) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Bookmarks,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (uiState.searchMode) {
                HomeSearchMode.AUTHOR -> {
                    when {
                        uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        uiState.error != null -> ErrorState(
                            message = uiState.error ?: "Lỗi",
                            onRetry = viewModel::retry,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                            spacing = 16.dp
                        )
                        uiState.authorResults.isEmpty() -> Text(
                            "Không tìm thấy tác giả nào.",
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.authorResults, key = { it.id }) { author ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onAuthorClick(author.id, author.attributes.name) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(author.attributes.name, fontWeight = FontWeight.SemiBold)
                                            author.attributes.getBiographyText()?.let { bio ->
                                                Text(
                                                    text = bio,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HomeSearchMode.GROUP -> {
                    when {
                        uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        uiState.error != null -> ErrorState(
                            message = uiState.error ?: "Lỗi",
                            onRetry = viewModel::retry,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                            spacing = 16.dp
                        )
                        uiState.groupResults.isEmpty() -> Text(
                            "Không tìm thấy nhóm dịch nào.",
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(uiState.groupResults, key = { it.id }) { group ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onGroupClick(group.id, group.attributes.name) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(group.attributes.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            if (group.attributes.verified || group.attributes.official) {
                                                Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        group.attributes.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                HomeSearchMode.MANGA -> {
                    when {
                        uiState.isLoading && uiState.mangaList.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        uiState.error != null && uiState.mangaList.isEmpty() -> {
                            ErrorState(
                                message = uiState.error ?: "Lỗi không xác định",
                                onRetry = viewModel::retry,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                                spacing = 16.dp
                            )
                        }
                        uiState.mangaList.isEmpty() -> {
                            Text(
                                text = "Không tìm thấy truyện nào phù hợp.",
                                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            CoverGrid(
                                style = CoverGridStyle.Compact,
                                state = gridState
                            ) {
                                items(uiState.mangaList, key = { it.id }) { manga ->
                                    MangaCard(
                                        manga = manga,
                                        statistics = uiState.statisticsMap[manga.id],
                                        onClick = { onMangaClick(manga.id) }
                                    )
                                }
                                loadMoreFooter(
                                    isLoading = uiState.isLoadingMore,
                                    error = if (uiState.loadMoreFailed) uiState.error ?: "Không thể tải thêm truyện" else null,
                                    onRetry = viewModel::retryLoadMore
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
fun HomeScreen(
    onMangaClick: (String) -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    AllMangaTab(onMangaClick = onMangaClick, viewModel = viewModel)
}

