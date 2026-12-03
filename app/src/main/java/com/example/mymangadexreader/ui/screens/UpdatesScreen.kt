package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.buildCoverUrl
import com.example.mymangadexreader.data.repository.TrackedMangaItem
import com.example.mymangadexreader.ui.components.GuestLoginPrompt
import com.example.mymangadexreader.ui.viewmodel.UpdatesSourceFilter
import com.example.mymangadexreader.ui.viewmodel.UpdatesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    onMangaClick: (String) -> Unit,
    onGroupClick: (groupId: String, groupName: String) -> Unit = { _, _ -> },
    onLoginClick: () -> Unit = {},
    onBack: () -> Unit,
    viewModel: UpdatesViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val unreadIds by viewModel.unreadUpdatedIds.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Truyện mới cập nhật",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (uiState.selectedFilter == UpdatesSourceFilter.PUBLIC_LATEST)
                                "Chương mới đăng toàn MangaDex"
                            else
                                "Từ Thư viện & MDList",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    if (unreadIds.isNotEmpty()) {
                        IconButton(onClick = { viewModel.markAllAsRead() }) {
                            Icon(Icons.Default.DoneAll, contentDescription = "Đánh dấu đã xem")
                        }
                    }
                    IconButton(onClick = { viewModel.loadUpdates(context) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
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
            // Source filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UpdatesSourceFilter.entries.forEach { filter ->
                    val count = uiState.countFor(filter)
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = {
                            val suffix = if (count > 0) " ($count)" else ""
                            Text("${filter.displayName}$suffix")
                        }
                    )
                }
            }

            // Notification banner when there are newly updated manga
            if (uiState.isLoggedIn && unreadIds.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Có ${unreadIds.size} truyện vừa cập nhật chương mới!",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.markAllAsRead() }) {
                            Text("Đã xem")
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    uiState.selectedFilter == UpdatesSourceFilter.PUBLIC_LATEST -> {
                        ChapterFeedList(
                            chapters = uiState.publicLatestChapters,
                            isLoading = uiState.isPublicLoading,
                            error = uiState.publicError,
                            emptyText = "Chưa có chương mới nào",
                            onRetry = { viewModel.loadPublicLatest() },
                            onMangaClick = onMangaClick,
                            onGroupClick = onGroupClick
                        )
                    }
                    !uiState.isLoggedIn -> {
                        GuestLoginPrompt(
                            title = "Cập nhật từ Thư viện & Theo dõi",
                            description = "Đăng nhập tài khoản MangaDex để theo dõi chương mới từ Thư viện, MDList và Follow Feed, hoặc chọn \"Mới toàn sàn\" để xem không cần đăng nhập.",
                            onLoginClick = onLoginClick
                        )
                    }
                    uiState.selectedFilter == UpdatesSourceFilter.FOLLOW_FEED -> {
                        ChapterFeedList(
                            chapters = uiState.followFeedChapters,
                            isLoading = uiState.isFeedLoading,
                            error = uiState.feedError,
                            emptyText = "Chưa có chương mới trong Follow Feed",
                            onRetry = { viewModel.loadFollowFeed() },
                            onMangaClick = onMangaClick,
                            onGroupClick = onGroupClick
                        )
                    }
                    uiState.isLoading && uiState.allItems.isEmpty() -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    uiState.error != null && uiState.allItems.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = uiState.error ?: "Lỗi không xác định",
                                color = MaterialTheme.colorScheme.error
                            )
                            Button(onClick = { viewModel.loadUpdates(context) }) {
                                Text("Thử lại")
                            }
                        }
                    }
                    uiState.filteredItems.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Update,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Chưa có truyện nào trong mục này",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(uiState.filteredItems, key = { it.manga.id }) { item ->
                                TrackedMangaUpdateCard(
                                    item = item,
                                    isNewlyUpdated = item.manga.id in unreadIds,
                                    onClick = {
                                        viewModel.markMangaAsRead(item.manga.id)
                                        onMangaClick(item.manga.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterFeedList(
    chapters: List<ChapterData>,
    isLoading: Boolean,
    error: String?,
    emptyText: String,
    onRetry: () -> Unit,
    onMangaClick: (String) -> Unit,
    onGroupClick: (groupId: String, groupName: String) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            error != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = error, color = MaterialTheme.colorScheme.error)
                    Button(onClick = onRetry) { Text("Thử lại") }
                }
            }
            chapters.isEmpty() -> {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(chapters, key = { it.id }) { chapter ->
                        val mangaRel = chapter.relationships.firstOrNull { it.type == "manga" }
                        val groupRel = chapter.relationships.firstOrNull { it.type == "scanlation_group" }
                        FollowFeedChapterCard(
                            chapter = chapter,
                            mangaTitle = mangaRel?.attributes?.getMangaTitle(),
                            onClick = {
                                if (mangaRel != null) {
                                    onMangaClick(mangaRel.id)
                                }
                            },
                            onGroupClick = {
                                val gName = groupRel?.attributes?.name
                                if (groupRel != null && !gName.isNullOrBlank()) {
                                    onGroupClick(groupRel.id, gName)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackedMangaUpdateCard(
    item: TrackedMangaItem,
    isNewlyUpdated: Boolean,
    onClick: () -> Unit
) {
    val manga = item.manga
    val coverRel = manga.relationships.firstOrNull { it.type == "cover_art" }
    val coverUrl = coverRel?.attributes?.fileName?.let { buildCoverUrl(manga.id, it) }
    val lastChapter = manga.attributes.lastChapter
    val updatedDate = manga.attributes.updatedAt?.take(10)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isNewlyUpdated) 4.dp else 1.dp),
        colors = if (isNewlyUpdated) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = manga.attributes.getTitle(),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(64.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(8.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = manga.attributes.getTitle(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isNewlyUpdated) {
                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                            Text("MỚI", color = MaterialTheme.colorScheme.onError)
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!lastChapter.isNullOrBlank()) {
                        Text(
                            text = "Ch.$lastChapter",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!updatedDate.isNullOrBlank()) {
                        Text(
                            text = "Cập nhật: $updatedDate",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.inLibrary) {
                        SuggestionChip(
                            onClick = onClick,
                            label = { Text("Thư viện", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    if (item.inMdList) {
                        val label = if (item.mdListNames.size == 1) {
                            "MDList: ${item.mdListNames.first()}"
                        } else {
                            "MDList (${item.mdListNames.size})"
                        }
                        SuggestionChip(
                            onClick = onClick,
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FollowFeedChapterCard(
    chapter: ChapterData,
    mangaTitle: String? = null,
    onClick: () -> Unit,
    onGroupClick: () -> Unit = {}
) {
    val uploader = chapter.getUploaderDisplay()
    val hasGroup = chapter.relationships.any { it.type == "scanlation_group" && !it.attributes?.name.isNullOrBlank() }
    val date = chapter.attributes.publishAt?.take(10)
    val lang = chapter.attributes.translatedLanguage?.uppercase() ?: ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!mangaTitle.isNullOrBlank()) {
                Text(
                    text = mangaTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = chapter.attributes.getDisplayTitle(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (lang.isNotBlank()) {
                    Text(
                        text = lang,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!uploader.isNullOrBlank()) {
                    Text(
                        text = "👤 $uploader",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(if (hasGroup) Modifier.clickable(onClick = onGroupClick) else Modifier)
                    )
                }
                if (date != null) {
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
