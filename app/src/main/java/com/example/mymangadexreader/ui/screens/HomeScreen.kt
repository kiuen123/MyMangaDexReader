package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.SavedFilterPreset
import com.example.mymangadexreader.data.UpdateNotificationManager
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.data.model.buildCoverUrl
import com.example.mymangadexreader.ui.components.LanguagePickerDialog
import com.example.mymangadexreader.ui.viewmodel.HomeSearchMode
import com.example.mymangadexreader.ui.viewmodel.HomeViewModel
import com.example.mymangadexreader.ui.viewmodel.MangaDemographic
import com.example.mymangadexreader.ui.viewmodel.MangaOriginalLang
import com.example.mymangadexreader.ui.viewmodel.MangaPubStatus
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

    val shouldLoadMore by remember(uiState.mangaList.size, uiState.hasMore, uiState.isLoadingMore, uiState.loadMoreFailed) {
        derivedStateOf {
            val totalItems = uiState.mangaList.size
            val visibleItems = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            shouldAutoLoadMore(totalItems, visibleItems, uiState.hasMore, uiState.isLoadingMore, uiState.loadMoreFailed)
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadMore()
        }
    }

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
                        uiState.error != null -> Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(uiState.error ?: "Lỗi", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                            Button(onClick = viewModel::retry) { Text("Thử lại") }
                        }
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
                        uiState.error != null -> Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(uiState.error ?: "Lỗi", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                            Button(onClick = viewModel::retry) { Text("Thử lại") }
                        }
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
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = uiState.error ?: "Lỗi không xác định",
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(16.dp)
                                )
                                Button(onClick = viewModel::retry) { Text("Thử lại") }
                            }
                        }
                        uiState.mangaList.isEmpty() -> {
                            Text(
                                text = "Không tìm thấy truyện nào phù hợp.",
                                modifier = Modifier.align(Alignment.Center).padding(16.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 150.dp),
                                state = gridState,
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(uiState.mangaList, key = { it.id }) { manga ->
                                    MangaCard(
                                        manga = manga,
                                        statistics = uiState.statisticsMap[manga.id],
                                        onClick = { onMangaClick(manga.id) }
                                    )
                                }
                                if (uiState.isLoadingMore) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                        }
                                    }
                                } else if (uiState.loadMoreFailed) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = uiState.error ?: "Không thể tải thêm truyện",
                                                color = MaterialTheme.colorScheme.error,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Button(onClick = viewModel::retryLoadMore) {
                                                Text("Thử lại")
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterBottomSheet(
    availableTags: List<Tag>,
    savedPresets: List<SavedFilterPreset>,
    initialStatuses: Set<MangaPubStatus>,
    initialTagIds: Set<String>,
    initialExcludedTagIds: Set<String>,
    initialOriginalLanguages: Set<MangaOriginalLang>,
    initialDemographics: Set<MangaDemographic>,
    initialSort: MangaSortOption,
    onApply: (
        Set<MangaPubStatus>,
        Set<String>,
        Set<String>,
        Set<MangaOriginalLang>,
        Set<MangaDemographic>,
        MangaSortOption
    ) -> Unit,
    onSavePreset: (
        String,
        Set<MangaPubStatus>,
        Set<String>,
        Set<String>,
        Set<MangaOriginalLang>,
        Set<MangaDemographic>,
        MangaSortOption
    ) -> Unit,
    onApplyPreset: (SavedFilterPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStatuses by remember { mutableStateOf(initialStatuses) }
    var selectedTagIds by remember { mutableStateOf(initialTagIds) }
    var excludedTagIds by remember { mutableStateOf(initialExcludedTagIds) }
    var selectedOriginalLanguages by remember { mutableStateOf(initialOriginalLanguages) }
    var selectedDemographics by remember { mutableStateOf(initialDemographics) }
    var selectedSort by remember { mutableStateOf(initialSort) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Lưu bộ lọc") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Tên bộ lọc (vd: Manga Hành động)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePreset(
                            presetName,
                            selectedStatuses,
                            selectedTagIds,
                            excludedTagIds,
                            selectedOriginalLanguages,
                            selectedDemographics,
                            selectedSort
                        )
                        presetName = ""
                        showSavePresetDialog = false
                    },
                    enabled = presetName.isNotBlank()
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Hủy") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bộ lọc & Sắp xếp",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { showSavePresetDialog = true }) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lưu bộ lọc")
                }
            }

            if (savedPresets.isNotEmpty()) {
                Text(
                    text = "Bộ lọc đã lưu",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    savedPresets.forEach { preset ->
                        InputChip(
                            selected = false,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.name) },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Xóa bộ lọc",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onDeletePreset(preset.id) }
                                )
                            }
                        )
                    }
                }
            }

            Text(
                text = "Sắp xếp theo",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaSortOption.entries.forEach { option ->
                    FilterChip(
                        selected = selectedSort == option,
                        onClick = { selectedSort = option },
                        label = { Text(option.displayName) }
                    )
                }
            }

            Text(
                text = "Trạng thái phát hành",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaPubStatus.entries.forEach { status ->
                    val isSelected = status in selectedStatuses
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedStatuses = if (isSelected) selectedStatuses - status else selectedStatuses + status
                        },
                        label = { Text(status.displayName) }
                    )
                }
            }

            Text(
                text = "Quốc gia / Ngôn ngữ gốc",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaOriginalLang.entries.forEach { lang ->
                    val isSelected = lang in selectedOriginalLanguages
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedOriginalLanguages = if (isSelected) {
                                selectedOriginalLanguages - lang
                            } else {
                                selectedOriginalLanguages + lang
                            }
                        },
                        label = { Text(lang.displayName) }
                    )
                }
            }

            Text(
                text = "Nhóm độc giả",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaDemographic.entries.forEach { demo ->
                    val isSelected = demo in selectedDemographics
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedDemographics = if (isSelected) {
                                selectedDemographics - demo
                            } else {
                                selectedDemographics + demo
                            }
                        },
                        label = { Text(demo.displayName) }
                    )
                }
            }

            if (availableTags.isNotEmpty()) {
                Text(
                    text = "Thể loại (${selectedTagIds.size} chọn • ${excludedTagIds.size} loại trừ)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Chạm 1 lần để chọn, chạm lần 2 để loại trừ, lần 3 để bỏ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableTags.forEach { tag ->
                        val tagName = tag.attributes?.getName().orEmpty()
                        if (tagName.isNotEmpty()) {
                            val isIncluded = tag.id in selectedTagIds
                            val isExcluded = tag.id in excludedTagIds
                            FilterChip(
                                selected = isIncluded || isExcluded,
                                onClick = {
                                    when {
                                        !isIncluded && !isExcluded -> selectedTagIds = selectedTagIds + tag.id
                                        isIncluded -> {
                                            selectedTagIds = selectedTagIds - tag.id
                                            excludedTagIds = excludedTagIds + tag.id
                                        }
                                        else -> excludedTagIds = excludedTagIds - tag.id
                                    }
                                },
                                label = {
                                    Text(if (isExcluded) "✕ $tagName" else tagName)
                                },
                                colors = if (isExcluded) {
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                } else {
                                    FilterChipDefaults.filterChipColors()
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Đặt lại")
                }
                Button(
                    onClick = {
                        onApply(
                            selectedStatuses,
                            selectedTagIds,
                            excludedTagIds,
                            selectedOriginalLanguages,
                            selectedDemographics,
                            selectedSort
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Áp dụng")
                }
            }
        }
    }
}

@Composable
internal fun MangaCard(
    manga: MangaData,
    statistics: MangaStatisticsData? = null,
    onClick: () -> Unit
) {
    val coverRel = manga.relationships.firstOrNull { it.type == "cover_art" }
    val coverUrl = coverRel?.attributes?.fileName?.let { buildCoverUrl(manga.id, it) }
    val selectedLang = LanguagePreference.selectedLanguage
    val availableLangs = manga.attributes.availableTranslatedLanguages
        ?.filterNotNull() ?: emptyList()
    val lastChapter = manga.attributes.lastChapter

    // When a specific language is selected the list is already API-filtered by that
    // language, so we can always show its flag. Only "all" uses availableTranslatedLanguages.
    val langFlag: String? = if (selectedLang.code == "all") null else selectedLang.flag

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column {
            AsyncImage(
                model = coverUrl,
                contentDescription = manga.attributes.getTitle(),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            )
            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = manga.attributes.getTitle(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // Chapter + language row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (!lastChapter.isNullOrBlank()) {
                        Text(
                            text = "Ch.$lastChapter",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (selectedLang.code == "all") {
                        // Show up to 4 flag emojis of available languages
                        val flags = availableLangs.take(4).mapNotNull { code ->
                            LanguagePreference.supportedLanguages
                                .firstOrNull { it.code == code }?.flag
                        }
                        if (flags.isNotEmpty()) {
                            Text(
                                text = flags.joinToString(""),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    } else if (langFlag != null) {
                        Text(
                            text = langFlag,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    manga.attributes.status?.let { status ->
                        if (lastChapter.isNullOrBlank() && langFlag == null) {
                            Text(
                                text = status.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                // Show status only when chapter info is present
                if (!lastChapter.isNullOrBlank() || langFlag != null) {
                    manga.attributes.status?.let { status ->
                        Text(
                            text = status.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                statistics?.let { stats ->
                    val score = stats.rating?.bayesian ?: stats.rating?.average
                    val scoreText = score?.let { String.format(java.util.Locale.US, "%.1f", it) }
                    val followsText = formatCompactFollows(stats.follows)
                    if (scoreText != null || stats.follows > 0) {
                        Text(
                            text = buildString {
                                if (scoreText != null) append("⭐ $scoreText")
                                if (scoreText != null && stats.follows > 0) append(" • ")
                                if (stats.follows > 0) append(followsText)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

    }
}

private fun formatCompactFollows(count: Int): String = when {
    count >= 1_000_000 -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

