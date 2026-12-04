package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.SecretCatalogSyncState
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretTagCatalogManager
import com.example.mymangadexreader.ui.viewmodel.secret.SecretHomeViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TriFilterState { NEUTRAL, INCLUDED, EXCLUDED }

private val DEFAULT_POPULAR_TAGS = listOf(
    "full color", "sole female", "sole male", "uncensored", "translated",
    "mosaic censorship", "vanilla", "romance", "comedy", "schoolgirl uniform",
    "stockings", "glasses", "swimsuit", "maid", "elf", "milf", "big breasts",
    "petite", "anal", "group", "harem", "netorare", "yuri", "yaoi",
    "mind break", "ahegao", "defloration", "nakadashi", "futanari",
    "bdsm", "tentacles", "monster", "incest", "dark skin", "kemonomimi",
    "fantasy", "anthology", "doujinshi", "manga"
)

private val DEFAULT_POPULAR_ARTISTS = listOf(
    "asanagi", "alp", "hisasi", "shindo la", "nanashi", "tsukudani norio",
    "pochi", "fue", "mizuryu kei", "michiking", "oyster", "takeda hiromitsu",
    "homunculus", "cuvie", "distance"
)

private val SECTION_INDEX_LABELS: List<String> =
    listOf("#", "0-9") + ('A'..'Z').map { it.toString() }

private sealed interface SectionedGridItem {
    val stableKey: String
    data class Header(val title: String, val count: Int) : SectionedGridItem {
        override val stableKey: String = "header_$title"
    }
    data class Entry(val name: String) : SectionedGridItem {
        override val stableKey: String = "entry_$name"
    }
}

private fun sectionKeyFor(name: String): String {
    val c = name.trim().firstOrNull() ?: return "#"
    return when {
        !c.isLetterOrDigit() -> "#"
        c.isDigit() -> "0-9"
        else -> c.uppercaseChar().toString()
    }
}

private fun sectionSortWeight(key: String): Int = when (key) {
    "#" -> 0
    "0-9" -> 1
    else -> 2 + (key.firstOrNull()?.code ?: 0)
}

private fun buildSectionedItems(
    items: List<String>
): Pair<List<SectionedGridItem>, Map<String, Int>> {
    val grouped = items.groupBy { sectionKeyFor(it) }
    val sortedKeys = grouped.keys.sortedBy { sectionSortWeight(it) }
    val flat = ArrayList<SectionedGridItem>(items.size + sortedKeys.size)
    val indexMap = LinkedHashMap<String, Int>(sortedKeys.size)
    for (key in sortedKeys) {
        val groupItems = grouped[key].orEmpty().sorted()
        indexMap[key] = flat.size
        flat.add(SectionedGridItem.Header(key, groupItems.size))
        for (item in groupItems) {
            flat.add(SectionedGridItem.Entry(item))
        }
    }
    return flat to indexMap
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretFilterTab(
    viewModel: SecretHomeViewModel,
    onOpenResults: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteArtists by SecretFavoritesManager.favoriteArtistsFlow.collectAsStateWithLifecycle()
    val dbTags by SecretTagCatalogManager.tagsFlow.collectAsStateWithLifecycle()
    val dbArtists by SecretTagCatalogManager.artistsFlow.collectAsStateWithLifecycle()
    val dbTagCount by SecretTagCatalogManager.tagCountFlow.collectAsStateWithLifecycle()
    val dbArtistCount by SecretTagCatalogManager.artistCountFlow.collectAsStateWithLifecycle()
    val syncState by SecretTagCatalogManager.syncStateFlow.collectAsStateWithLifecycle()

    var filterTab by remember { mutableIntStateOf(0) } // 0 = Đang chọn, 1 = Tag, 2 = Tác giả
    var tagSearchQuery by remember { mutableStateOf("") }
    var artistSearchQuery by remember { mutableStateOf("") }
    var serverTagMatches by remember { mutableStateOf<List<String>>(emptyList()) }
    var serverArtistMatches by remember { mutableStateOf<List<String>>(emptyList()) }
    var showSyncDialog by remember { mutableStateOf(false) }

    LaunchedEffect(tagSearchQuery) {
        val q = tagSearchQuery.trim()
        if (q.length < 2) {
            serverTagMatches = emptyList()
            return@LaunchedEffect
        }
        delay(350L)
        val res = NhentaiRepository.searchTagsServer(type = "tag", query = q, limit = 30)
        if (res is NhentaiResult.Success) {
            serverTagMatches = res.data.map { it.name.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        }
    }

    LaunchedEffect(artistSearchQuery) {
        val q = artistSearchQuery.trim()
        if (q.length < 2) {
            serverArtistMatches = emptyList()
            return@LaunchedEffect
        }
        delay(350L)
        val res = NhentaiRepository.searchTagsServer(type = "artist", query = q, limit = 30)
        if (res is NhentaiResult.Success) {
            serverArtistMatches = res.data.map { it.name.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        }
    }

    val allTags = remember(dbTags, uiState.discoveredTags, uiState.includedTags, uiState.excludedTags, serverTagMatches) {
        (uiState.includedTags + uiState.excludedTags + uiState.discoveredTags + serverTagMatches + dbTags + DEFAULT_POPULAR_TAGS)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedWith(compareBy({ sectionSortWeight(sectionKeyFor(it)) }, { it }))
    }

    val allArtists = remember(
        dbArtists,
        favoriteArtists,
        uiState.discoveredArtists,
        uiState.includedArtists,
        uiState.excludedArtists,
        serverArtistMatches
    ) {
        val favNames = favoriteArtists.map { it.name }
        (uiState.includedArtists + uiState.excludedArtists + favNames + uiState.discoveredArtists + serverArtistMatches + dbArtists + DEFAULT_POPULAR_ARTISTS)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedWith(compareBy({ sectionSortWeight(sectionKeyFor(it)) }, { it }))
    }

    val visibleTags = remember(tagSearchQuery, allTags) {
        val q = tagSearchQuery.trim().lowercase()
        if (q.isBlank()) allTags else allTags.filter { it.contains(q) }
    }

    val visibleArtists = remember(artistSearchQuery, allArtists) {
        val q = artistSearchQuery.trim().lowercase()
        if (q.isBlank()) allArtists else allArtists.filter { it.contains(q) }
    }

    val activeTagArtistCount = uiState.includedTags.size + uiState.excludedTags.size +
        uiState.includedArtists.size + uiState.excludedArtists.size

    if (showSyncDialog) {
        CatalogSyncProgressDialog(
            syncState = syncState,
            dbTagCount = dbTagCount,
            dbArtistCount = dbArtistCount,
            onStartSync = { SecretTagCatalogManager.startFullManualSync() },
            onCancelSync = { SecretTagCatalogManager.cancelSync() },
            onDismiss = { showSyncDialog = false }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bộ lọc tìm kiếm",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (uiState.isLoading) {
                            "Đang tải lại kết quả..."
                        } else {
                            "DB: $dbTagCount tag • $dbArtistCount tác giả • ${uiState.galleries.size} truyện"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uiState.activeFilterCount > 0) {
                        TextButton(onClick = { viewModel.clearAllFilters() }) {
                            Text("Đặt lại")
                        }
                    }
                    IconButton(
                        onClick = {
                            if (!syncState.isSyncing) {
                                SecretTagCatalogManager.startFullManualSync()
                            }
                            showSyncDialog = true
                        }
                    ) {
                        if (syncState.isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Cập nhật Tag & Tác giả")
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenResults,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Xem kết quả")
                    }
                }
            }
        }

        // 3-tab selector pushed to the very top
        PrimaryTabRow(selectedTabIndex = filterTab) {
            Tab(
                selected = filterTab == 0,
                onClick = { filterTab = 0 },
                text = { Text("Đang chọn ($activeTagArtistCount)", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
            Tab(
                selected = filterTab == 1,
                onClick = { filterTab = 1 },
                text = { Text("Tag (${visibleTags.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
            Tab(
                selected = filterTab == 2,
                onClick = { filterTab = 2 },
                text = { Text("Tác giả (${visibleArtists.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }

        when (filterTab) {
            0 -> {
                // Tab 1: Only selected & excluded tags/artists
                val activeTags = (uiState.includedTags + uiState.excludedTags).sorted()
                val activeArtists = (uiState.includedArtists + uiState.excludedArtists).sorted()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Bấm 1 lần: ✓ Chọn (xanh) • Bấm 2 lần: ✕ Bỏ (đỏ) • Bấm 3 lần: Mặc định",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (activeTags.isEmpty() && activeArtists.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Chưa có tag hoặc tác giả nào đang được chọn / bị loại.\nChuyển sang tab Tag hoặc Tác giả để chọn.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        if (activeTags.isNotEmpty()) {
                            Text(
                                text = "Tag đang lọc (${activeTags.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            ResponsiveChipGrid(
                                items = activeTags,
                                included = uiState.includedTags,
                                excluded = uiState.excludedTags,
                                onItemClick = { viewModel.toggleTagTriState(it) }
                            )
                        }
                        if (activeArtists.isNotEmpty()) {
                            Text(
                                text = "Tác giả đang lọc (${activeArtists.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            ResponsiveChipGrid(
                                items = activeArtists,
                                included = uiState.includedArtists,
                                excluded = uiState.excludedArtists,
                                onItemClick = { viewModel.toggleArtistTriState(it) }
                            )
                        }
                    }
                }
            }

            1 -> {
                // Tab 2: All Tags with # -> 0-9 -> A..Z index scrollbar
                SectionedFilterGridPage(
                    query = tagSearchQuery,
                    placeholder = "Tìm hoặc thêm tag...",
                    onQueryChange = { tagSearchQuery = it },
                    onAdd = { clean ->
                        viewModel.addAndIncludeTag(clean)
                        tagSearchQuery = ""
                    },
                    items = visibleTags,
                    included = uiState.includedTags,
                    excluded = uiState.excludedTags,
                    onItemClick = { viewModel.toggleTagTriState(it) }
                )
            }

            else -> {
                // Tab 3: All Artists with # -> 0-9 -> A..Z index scrollbar
                SectionedFilterGridPage(
                    query = artistSearchQuery,
                    placeholder = "Tìm hoặc thêm tác giả...",
                    onQueryChange = { artistSearchQuery = it },
                    onAdd = { clean ->
                        viewModel.addAndIncludeArtist(clean)
                        artistSearchQuery = ""
                    },
                    items = visibleArtists,
                    included = uiState.includedArtists,
                    excluded = uiState.excludedArtists,
                    onItemClick = { viewModel.toggleArtistTriState(it) }
                )
            }
        }
    }
}

@Composable
private fun SectionedFilterGridPage(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onAdd: (String) -> Unit,
    items: List<String>,
    included: Set<String>,
    excluded: Set<String>,
    onItemClick: (String) -> Unit
) {
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val (sectionedItems, sectionStartIndexMap) = remember(items) { buildSectionedItems(items) }
    var activeDragSection by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            FilterSearchAddRow(
                query = query,
                placeholder = placeholder,
                onQueryChange = onQueryChange,
                onAdd = onAdd
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val columns = when {
                maxWidth >= 720.dp -> 4
                maxWidth >= 480.dp -> 3
                else -> 2
            }

            Row(modifier = Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 16.dp, end = 6.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    items(
                        items = sectionedItems,
                        key = { it.stableKey },
                        span = { item ->
                            when (item) {
                                is SectionedGridItem.Header -> GridItemSpan(maxLineSpan)
                                is SectionedGridItem.Entry -> GridItemSpan(1)
                            }
                        }
                    ) { item ->
                        when (item) {
                            is SectionedGridItem.Header -> {
                                Text(
                                    text = "${item.title} (${item.count})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            is SectionedGridItem.Entry -> {
                                val state = when {
                                    item.name in included -> TriFilterState.INCLUDED
                                    item.name in excluded -> TriFilterState.EXCLUDED
                                    else -> TriFilterState.NEUTRAL
                                }
                                TriStateFilterChip(
                                    label = item.name,
                                    state = state,
                                    onClick = { onItemClick(item.name) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                SectionIndexScrollbar(
                    sectionStartIndexMap = sectionStartIndexMap,
                    onSelectSection = { label ->
                        activeDragSection = label
                        val target = sectionStartIndexMap[label]
                        if (target != null) {
                            coroutineScope.launch {
                                gridState.scrollToItem(target)
                            }
                        }
                    },
                    onDragEnd = { activeDragSection = null }
                )
            }

            activeDragSection?.let { label ->
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 44.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionIndexScrollbar(
    sectionStartIndexMap: Map<String, Int>,
    onSelectSection: (String) -> Unit,
    onDragEnd: () -> Unit
) {
    var containerHeightPx by remember { mutableIntStateOf(0) }

    fun pickSectionAt(y: Float): String? {
        if (containerHeightPx <= 0 || SECTION_INDEX_LABELS.isEmpty()) return null
        val ratio = (y / containerHeightPx.toFloat()).coerceIn(0f, 0.999f)
        val idx = (ratio * SECTION_INDEX_LABELS.size).toInt().coerceIn(0, SECTION_INDEX_LABELS.lastIndex)
        return SECTION_INDEX_LABELS[idx]
    }

    Column(
        modifier = Modifier
            .width(30.dp)
            .fillMaxHeight()
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .onSizeChanged { containerHeightPx = it.height }
            .pointerInput(sectionStartIndexMap) {
                detectTapGestures { offset ->
                    pickSectionAt(offset.y)?.let { label ->
                        onSelectSection(label)
                    }
                    onDragEnd()
                }
            }
            .pointerInput(sectionStartIndexMap) {
                detectVerticalDragGestures(
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        pickSectionAt(change.position.y)?.let(onSelectSection)
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        SECTION_INDEX_LABELS.forEach { label ->
            val hasItems = label in sectionStartIndexMap
            Text(
                text = label,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = if (hasItems) FontWeight.Bold else FontWeight.Normal,
                color = if (hasItems) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable(enabled = hasItems) {
                    onSelectSection(label)
                    onDragEnd()
                }
            )
        }
    }
}

@Composable
private fun CatalogSyncProgressDialog(
    syncState: SecretCatalogSyncState,
    dbTagCount: Int,
    dbArtistCount: Int,
    onStartSync: () -> Unit,
    onCancelSync: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Cập nhật Tag & Tác giả",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "DB hiện có: $dbTagCount tag • $dbArtistCount tác giả",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (syncState.isSyncing) {
                    val progress = if (syncState.totalPages > 0) {
                        (syncState.currentPage.toFloat() / syncState.totalPages.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Đang tải ${syncState.currentTypeLabel}: trang ${syncState.currentPage}/${syncState.totalPages.coerceAtLeast(1)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Đã lưu trong lần này: ${syncState.savedInCurrentRun} mục",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (syncState.error != null) {
                    Text(
                        text = syncState.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = "Hoàn tất cập nhật! Đã lưu ${syncState.savedInCurrentRun} mục.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF2E7D32)
                    )
                }
            }
        },
        confirmButton = {
            if (syncState.isSyncing) {
                TextButton(onClick = onDismiss) {
                    Text("Ẩn")
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("Đóng")
                }
            }
        },
        dismissButton = {
            if (syncState.isSyncing) {
                OutlinedButton(onClick = onCancelSync) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Dừng")
                }
            } else {
                TextButton(onClick = onStartSync) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cập nhật lại")
                }
            }
        }
    )
}

@Composable
private fun ResponsiveChipGrid(
    items: List<String>,
    included: Set<String>,
    excluded: Set<String>,
    onItemClick: (String) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth >= 720.dp -> 4
            maxWidth >= 480.dp -> 3
            else -> 2
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { item ->
                        val state = when {
                            item in included -> TriFilterState.INCLUDED
                            item in excluded -> TriFilterState.EXCLUDED
                            else -> TriFilterState.NEUTRAL
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            TriStateFilterChip(
                                label = item,
                                state = state,
                                onClick = { onItemClick(item) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSearchAddRow(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onAdd: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(placeholder) },
            singleLine = true,
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Xóa")
                    }
                }
            },
            modifier = Modifier.weight(1f)
        )
        val clean = query.trim().lowercase()
        if (clean.isNotBlank()) {
            FilledTonalIconButton(onClick = { onAdd(clean) }) {
                Icon(Icons.Default.Add, contentDescription = "Thêm & Chọn")
            }
        }
    }
}

@Composable
private fun TriStateFilterChip(
    label: String,
    state: TriFilterState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val includeGreen = Color(0xFF2E7D32)
    val excludeRed = Color(0xFFC62828)

    FilterChip(
        selected = state != TriFilterState.NEUTRAL,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = when (state) {
            TriFilterState.INCLUDED -> {
                {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Đã chọn",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            TriFilterState.EXCLUDED -> {
                {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Đã bỏ",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            TriFilterState.NEUTRAL -> null
        },
        colors = when (state) {
            TriFilterState.INCLUDED -> FilterChipDefaults.filterChipColors(
                selectedContainerColor = includeGreen,
                selectedLabelColor = Color.White,
                selectedLeadingIconColor = Color.White
            )
            TriFilterState.EXCLUDED -> FilterChipDefaults.filterChipColors(
                selectedContainerColor = excludeRed,
                selectedLabelColor = Color.White,
                selectedLeadingIconColor = Color.White
            )
            TriFilterState.NEUTRAL -> FilterChipDefaults.filterChipColors()
        }
    )
}
