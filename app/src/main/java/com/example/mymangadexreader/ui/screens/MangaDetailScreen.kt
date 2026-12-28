package com.example.mymangadexreader.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.worker.ChapterDownloadWorker
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.CoverData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.MangaStatus
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.ReadingHistoryManager
import com.example.mymangadexreader.data.model.buildCoverUrl
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.LanguageOption
import com.example.mymangadexreader.ui.components.LanguagePickerDialog
import com.example.mymangadexreader.ui.components.ReportDialog
import com.example.mymangadexreader.ui.reader.PageImageActionsHelper
import com.example.mymangadexreader.ui.reader.rememberGalleryPermission
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import com.example.mymangadexreader.ui.viewmodel.CHAPTERS_PER_PAGE
import com.example.mymangadexreader.ui.viewmodel.MangaDetailViewModel
import com.example.mymangadexreader.ui.viewmodel.toChapterInfo
import com.example.mymangadexreader.ui.viewmodel.RelatedMangaItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaDetailScreen(
    mangaId: String,
    onChapterClick: (chapterId: String, chapterTitle: String) -> Unit,
    onMangaClick: (String) -> Unit = {},
    onAuthorClick: (authorId: String, authorName: String) -> Unit = { _, _ -> },
    onGroupClick: (groupId: String, groupName: String) -> Unit = { _, _ -> },
    onLoginClick: () -> Unit = {},
    onBack: () -> Unit,
    viewModel: MangaDetailViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showLangPicker by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }
    var showListDialog by remember { mutableStateOf(false) }
    var showRatingDialog by remember { mutableStateOf(false) }
    var showCoverGallery by remember { mutableStateOf(false) }
    val withGalleryPermission = rememberGalleryPermission()
    var showReportDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(mangaId) { viewModel.loadManga(mangaId) }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    if (uiState.showAuthRequiredDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissAuthRequiredDialog() },
            title = { Text("Yêu cầu đăng nhập") },
            text = { Text("Tính năng Follow, Chấm điểm, Thư viện và MDList cần tài khoản MangaDex. Bạn có muốn đăng nhập không?") },
            confirmButton = {
                Button(onClick = {
                    viewModel.dismissAuthRequiredDialog()
                    onLoginClick()
                }) { Text("Đăng nhập") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissAuthRequiredDialog() }) { Text("Để sau") }
            }
        )
    }

    if (showRatingDialog) {
        RatingPickerDialog(
            currentRating = uiState.userRating,
            onSelectRating = { score ->
                viewModel.setRating(score)
                showRatingDialog = false
            },
            onDismiss = { showRatingDialog = false }
        )
    }

    if (showCoverGallery) {
        CoverGalleryDialog(
            mangaId = mangaId,
            mangaTitle = uiState.manga?.attributes?.getTitle() ?: "Ảnh bìa",
            covers = uiState.covers,
            isLoading = uiState.isCoversLoading,
            onSaveCover = { url, volLabel ->
                withGalleryPermission {
                    scope.launch {
                        val res = PageImageActionsHelper.savePageToGallery(
                            context = context,
                            imageUrl = url,
                            chapterTitle = "cover_${volLabel}",
                            pageNumber = 1
                        )
                        snackbarHostState.showSnackbar(
                            if (res.isSuccess) "Đã lưu ảnh bìa vào thư viện" else "Lưu thất bại"
                        )
                    }
                }
            },
            onShareCover = { url ->
                scope.launch { PageImageActionsHelper.sharePageImage(context, url, 1) }
            },
            onDismiss = { showCoverGallery = false }
        )
    }

    if (showLangPicker) {
        LanguagePickerDialog(
            currentLanguage = uiState.selectedLanguage,
            onLanguageSelected = { lang -> viewModel.setLanguage(lang) },
            onDismiss = { showLangPicker = false }
        )
    }

    if (showListDialog) {
        MdListSelectionDialog(
            mangaId = mangaId,
            userLists = uiState.userLists,
            isLoading = uiState.isListsLoading,
            error = uiState.listsError,
            onToggleList = { viewModel.toggleMangaInList(it) },
            onCreateList = { name, vis -> viewModel.createListAndAddManga(name, vis) },
            onDismiss = { showListDialog = false }
        )
    }

    if (showReportDialog) {
        ReportDialog(
            category = "manga",
            objectId = mangaId,
            targetLabel = uiState.manga?.attributes?.getTitle() ?: "Truyện",
            onLoginClick = onLoginClick,
            onResultMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showReportDialog = false }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            uiState.manga?.attributes?.getTitle() ?: "Đang tải...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val langCode = uiState.selectedLanguage.code
                        val chapterCount = uiState.chapters.size
                        val isAllLang = langCode == "all"
                        if (!uiState.isChaptersLoading && chapterCount > 0) {
                            Text(
                                text = if (isAllLang)
                                    "$chapterCount chương"
                                else
                                    "$chapterCount chương • ${uiState.selectedLanguage.flag} ${uiState.selectedLanguage.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    // Status button
                    Box {
                        IconButton(onClick = {
                            if (!viewModel.promptAuthIfNeeded()) {
                                showStatusMenu = true
                            }
                        }) {
                            if (uiState.isSettingStatus) {
                                CircularProgressIndicator(modifier = androidx.compose.ui.Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = if (uiState.mangaStatus != null) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                    contentDescription = "Trạng thái đọc",
                                    tint = if (uiState.mangaStatus != null)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showStatusMenu,
                            onDismissRequest = { showStatusMenu = false }
                        ) {
                            Text(
                                text = "Trạng thái đọc",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = androidx.compose.ui.Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                            HorizontalDivider()
                            MangaStatus.all.forEach { status ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(status.emoji)
                                            Text(status.display)
                                            if (uiState.mangaStatus == status) {
                                                Spacer(modifier = androidx.compose.ui.Modifier.weight(1f))
                                                Icon(Icons.Default.Bookmark, contentDescription = null, modifier = androidx.compose.ui.Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    },
                                    onClick = {
                                        viewModel.setMangaStatus(status)
                                        showStatusMenu = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("🚫  Xóa trạng thái", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    viewModel.setMangaStatus(null)
                                    showStatusMenu = false
                                },
                                enabled = uiState.mangaStatus != null
                            )
                        }
                    }
                    // MDList button
                    IconButton(onClick = {
                        if (!viewModel.promptAuthIfNeeded()) {
                            showListDialog = true
                            viewModel.loadUserLists()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Thêm vào danh sách")
                    }
                    // Report manga button
                    IconButton(onClick = { showReportDialog = true }) {
                        Icon(Icons.Default.Flag, contentDescription = "Báo cáo truyện")
                    }
                    // Language picker button
                    TextButton(
                        onClick = { showLangPicker = true },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(
                            "${uiState.selectedLanguage.flag} ${uiState.selectedLanguage.code.uppercase()}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            Icons.Default.Language,
                            contentDescription = "Ngôn ngữ",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.error != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = uiState.error ?: "Lỗi không xác định",
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(onClick = { viewModel.loadManga(mangaId) }) {
                            Text("Thử lại")
                        }
                    }
                }
                uiState.manga != null -> {
                    MangaDetailContent(
                        manga = uiState.manga!!,
                        statistics = uiState.statistics,
                        relatedManga = uiState.relatedManga,
                        missingChapters = uiState.missingChapters,
                        isFollowing = uiState.isFollowing,
                        isTogglingFollow = uiState.isTogglingFollow,
                        userRating = uiState.userRating,
                        isSettingRating = uiState.isSettingRating,
                        chapters = uiState.chapters,
                        isChaptersLoading = uiState.isChaptersLoading,
                        chaptersError = uiState.chaptersError,
                        selectedLanguageCode = uiState.selectedLanguage.code,
                        selectedLanguageDisplay = "${uiState.selectedLanguage.flag} ${uiState.selectedLanguage.displayName}",
                        readChapterIds = uiState.readChapterIds,
                        lastReadChapterId = uiState.lastReadChapterId,
                        lastReadChapterTitle = uiState.lastReadChapterTitle,
                        sortDescending = uiState.sortDescending,
                        selectedVolume = uiState.selectedVolume,
                        onToggleFollow = { viewModel.toggleFollow() },
                        onRateClick = {
                            if (!viewModel.promptAuthIfNeeded()) {
                                showRatingDialog = true
                            }
                        },
                        onRelatedMangaClick = onMangaClick,
                        onAuthorClick = onAuthorClick,
                        onGroupClick = onGroupClick,
                        onOpenCoverGallery = {
                            viewModel.loadCovers()
                            showCoverGallery = true
                        },
                        onToggleSort = { viewModel.toggleSortOrder() },
                        onVolumeSelect = { viewModel.setVolume(it) },
                        onMarkChaptersRead = { viewModel.markChaptersRead(it) },
                        onMarkChaptersUnread = { viewModel.markChaptersUnread(it) },
                        onMarkReadUpTo = { targetId, navList -> viewModel.markReadUpTo(targetId, navList) },
                        onChapterClick = onChapterClick,
                        onPickLanguage = { showLangPicker = true },
                        onSetLanguage = { lang -> viewModel.setLanguage(lang) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MangaDetailContent(
    manga: MangaData,
    statistics: MangaStatisticsData?,
    relatedManga: List<RelatedMangaItem>,
    missingChapters: List<Int>,
    isFollowing: Boolean,
    isTogglingFollow: Boolean,
    userRating: Int?,
    isSettingRating: Boolean,
    chapters: List<ChapterData>,
    isChaptersLoading: Boolean,
    chaptersError: String?,
    selectedLanguageCode: String,
    selectedLanguageDisplay: String,
    readChapterIds: Set<String>,
    lastReadChapterId: String?,
    lastReadChapterTitle: String?,
    sortDescending: Boolean,
    selectedVolume: String?,
    onToggleFollow: () -> Unit,
    onRateClick: () -> Unit,
    onRelatedMangaClick: (String) -> Unit,
    onAuthorClick: (authorId: String, authorName: String) -> Unit,
    onGroupClick: (groupId: String, groupName: String) -> Unit,
    onOpenCoverGallery: () -> Unit,
    onToggleSort: () -> Unit,
    onVolumeSelect: (String?) -> Unit,
    onMarkChaptersRead: (List<String>) -> Unit,
    onMarkChaptersUnread: (List<String>) -> Unit,
    onMarkReadUpTo: (String, List<ChapterData>) -> Unit,
    onChapterClick: (chapterId: String, chapterTitle: String) -> Unit,
    onPickLanguage: () -> Unit,
    onSetLanguage: (LanguageOption) -> Unit
) {
    val context = LocalContext.current
    val downloadedMap by DownloadManager.downloadedChaptersFlow.collectAsStateWithLifecycle()
    val downloadingIds by DownloadManager.downloadingIdsFlow.collectAsStateWithLifecycle()
    var isMultiSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedForDownload by rememberSaveable(
        stateSaver = listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() }
        )
    ) { mutableStateOf(emptySet()) }
    var chapterContextMenuTarget by remember { mutableStateOf<ChapterData?>(null) }

    val coverRel = manga.relationships.firstOrNull { it.type == "cover_art" }
    val coverUrl = coverRel?.attributes?.fileName?.let { buildCoverUrl(manga.id, it, 512) }
    val creators = remember(manga.relationships) {
        manga.relationships
            .filter { (it.type == "author" || it.type == "artist") && !it.attributes?.name.isNullOrBlank() }
            .distinctBy { it.id }
    }

    // Chapters sorted ascending by chapter number (for navigation)
    val navChapters = remember(chapters) {
        chapters.sortedBy { it.attributes.chapter?.toFloatOrNull() ?: Float.MAX_VALUE }
    }
    // Chapters sorted for display based on user preference
    val displayChapters = remember(chapters, sortDescending) {
        if (sortDescending)
            chapters.sortedByDescending { it.attributes.chapter?.toFloatOrNull() ?: -1f }
        else
            chapters.sortedBy { it.attributes.chapter?.toFloatOrNull() ?: Float.MAX_VALUE }
    }

    // Volume grouping: key = volume string (empty string = no volume info)
    // Sorted numerically ascending so Vol.1, Vol.2 ... Vol.N, then unknown
    val volumeKeys: List<String> = remember(displayChapters) {
        displayChapters
            .map { it.attributes.volume?.trim() ?: "" }
            .distinct()
            .sortedWith(compareBy(
                { it.toFloatOrNull() == null },   // known volumes first
                { it.toFloatOrNull() ?: Float.MAX_VALUE },
                { it }
            ))
    }
    val hasVolumes = remember(volumeKeys) { volumeKeys.any { it.isNotBlank() } }

    // Chapters shown for the selected volume (null = all)
    val filteredChapters = remember(displayChapters, selectedVolume, hasVolumes) {
        if (!hasVolumes || selectedVolume == null) displayChapters
        else displayChapters.filter { (it.attributes.volume?.trim() ?: "") == selectedVolume }
    }

    if (chapterContextMenuTarget != null) {
        val target = chapterContextMenuTarget!!
        val targetIsRead = target.id in readChapterIds
        AlertDialog(
            onDismissRequest = { chapterContextMenuTarget = null },
            title = { Text(target.attributes.getDisplayTitle(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            if (targetIsRead) onMarkChaptersUnread(listOf(target.id))
                            else onMarkChaptersRead(listOf(target.id))
                            chapterContextMenuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (targetIsRead) "Đánh dấu chưa đọc" else "Đánh dấu đã đọc")
                    }
                    FilledTonalButton(
                        onClick = {
                            onMarkReadUpTo(target.id, navChapters)
                            chapterContextMenuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Đã đọc đến chương này")
                    }
                    OutlinedButton(
                        onClick = {
                            isMultiSelectMode = true
                            selectedForDownload = selectedForDownload + target.id
                            chapterContextMenuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Chọn nhiều chương")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { chapterContextMenuTarget = null }) { Text("Đóng") }
            }
        )
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        // Cover + Info
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(130.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenCoverGallery() }
                ) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = manga.attributes.getTitle(),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(topStart = 8.dp),
                        modifier = Modifier.align(Alignment.BottomEnd)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Thư viện ảnh bìa",
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Bìa",
                                style = MaterialTheme.typography.labelSmall,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(manga.attributes.getTitle(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    if (creators.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(creators, key = { it.id }) { creator ->
                                val creatorName = creator.attributes?.name ?: return@items
                                AssistChip(
                                    onClick = { onAuthorClick(creator.id, creatorName) },
                                    label = {
                                        Text(
                                            text = creatorName,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    manga.attributes.status?.let {
                        AssistChip(onClick = {}, label = { Text(it.replaceFirstChar { c -> c.uppercase() }) })
                    }
                    manga.attributes.year?.let {
                        Text("Năm: $it", style = MaterialTheme.typography.labelSmall)
                    }
                    statistics?.let { stats ->
                        val score = stats.rating?.bayesian ?: stats.rating?.average
                        val scoreText = score?.let { String.format(java.util.Locale.US, "%.2f", it) }
                        if (scoreText != null || stats.follows > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    if (scoreText != null) append("⭐ $scoreText")
                                    if (scoreText != null && stats.follows > 0) append(" • ")
                                    if (stats.follows > 0) append("${stats.follows} theo dõi")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Follow & Rating action buttons
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onToggleFollow,
                    enabled = !isTogglingFollow,
                    modifier = Modifier.weight(1f),
                    colors = if (isFollowing) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    }
                ) {
                    if (isTogglingFollow) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = if (isFollowing) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isFollowing) "Đang theo dõi" else "Theo dõi")
                }

                OutlinedButton(
                    onClick = onRateClick,
                    enabled = !isSettingRating,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSettingRating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = if (userRating != null) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (userRating != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (userRating != null) "Đã chấm: $userRating/10" else "Chấm điểm")
                }
            }
        }

        val commentThreadId = statistics?.comments?.threadId
        if (commentThreadId != null) {
            item {
                val forumContext = LocalContext.current
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://forums.mangadex.org/threads/$commentThreadId")
                            )
                            forumContext.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp)
                ) {
                    Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Thảo luận trên MangaDex Forum (${statistics.comments.repliesCount})")
                }
            }
        }

        // Tags
        val tags = manga.attributes.tags?.filter { it.attributes != null }
        if (!tags.isNullOrEmpty()) {
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.take(5).forEach { tag ->
                        SuggestionChip(onClick = {}, label = {
                            Text(
                                text = tag.attributes!!.getName(),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        })
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Description
        item {
            val desc = manga.attributes.getDescription()
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Related Manga section
        if (relatedManga.isNotEmpty()) {
            item {
                Text(
                    text = "Truyện liên quan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(relatedManga, key = { it.manga.id }) { item ->
                        val relCover = item.manga.relationships.firstOrNull { it.type == "cover_art" }
                        val relCoverUrl = relCover?.attributes?.fileName?.let { buildCoverUrl(item.manga.id, it, 256) }
                        Card(
                            onClick = { onRelatedMangaClick(item.manga.id) },
                            modifier = Modifier.width(116.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column {
                                AsyncImage(
                                    model = relCoverUrl,
                                    contentDescription = item.manga.attributes.getTitle(),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f)
                                )
                                Column(modifier = Modifier.padding(6.dp)) {
                                    Text(
                                        text = item.relationLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.manga.attributes.getTitle(),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // Continue reading card
        if (lastReadChapterId != null && lastReadChapterTitle != null) {
            item {
                ContinueReadingCard(
                    chapterTitle = lastReadChapterTitle,
                    onClick = {
                        val chapter = navChapters.firstOrNull { it.id == lastReadChapterId } ?: return@ContinueReadingCard
                        ChapterNavigationManager.setChapterList(
                            list = navChapters.map { c ->
                                c.toChapterInfo()
                            },
                            clickedChapterId = chapter.id,
                            mangaId = manga.id,
                            mangaTitle = manga.attributes.getTitle(),
                            mangaTags = manga.attributes.tags?.mapNotNull { it.attributes?.getName() }.orEmpty()
                        )
                        onChapterClick(chapter.id, chapter.attributes.getDisplayTitle())
                    }
                )
            }
        }

        // Chapter list header with language selector + sort
        item {
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    val isAllLanguages = selectedLanguageCode == "all"
                    val langFlag = selectedLanguageDisplay.trim().split(" ").firstOrNull() ?: ""
                    Text(
                        text = when {
                            isChaptersLoading -> "Đang tải..."
                            isAllLanguages -> "Danh sách chương"
                            else -> "${chapters.size} chương • $langFlag"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (filteredChapters.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                isMultiSelectMode = !isMultiSelectMode
                                if (!isMultiSelectMode) selectedForDownload = emptySet()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = "Chọn nhiều chương để tải",
                                tint = if (isMultiSelectMode) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    // Sort order toggle button
                    IconButton(onClick = onToggleSort) {
                        Icon(
                            imageVector = if (sortDescending) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (sortDescending) "Mới nhất trước" else "Cũ nhất trước",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    // Per-manga language picker
                    OutlinedButton(
                        onClick = onPickLanguage,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(selectedLanguageDisplay, style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
            HorizontalDivider()
            if (missingChapters.isNotEmpty()) {
                val preview = missingChapters.take(8).joinToString(", ") { "Ch.$it" }
                val suffix = if (missingChapters.size > 8) "… (+${missingChapters.size - 8})" else ""
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Thiếu ${missingChapters.size} chương ở ngôn ngữ này: $preview$suffix",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
            if (isMultiSelectMode && filteredChapters.isNotEmpty()) {
                val unreadNotDownloaded = filteredChapters.filter {
                    it.id !in readChapterIds && it.id !in downloadedMap && it.id !in downloadingIds
                }
                Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(
                                    onClick = {
                                        selectedForDownload = unreadNotDownloaded.map { it.id }.toSet()
                                    }
                                ) {
                                    Text("Chưa đọc (${unreadNotDownloaded.size})", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = {
                                        selectedForDownload = filteredChapters.map { it.id }.toSet()
                                    }
                                ) {
                                    Text("Tất cả", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { selectedForDownload = emptySet() }) {
                                    Text("Bỏ chọn", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Button(
                                onClick = {
                                    val targets = filteredChapters.filter { it.id in selectedForDownload }
                                    targets.forEach { ch ->
                                        ChapterDownloadWorker.enqueue(
                                            context = context,
                                            chapterId = ch.id,
                                            chapterTitle = ch.attributes.getDisplayTitle(),
                                            mangaId = manga.id,
                                            mangaTitle = manga.attributes.getTitle(),
                                            dataSaver = AppPreferences.dataSaver
                                        )
                                    }
                                    selectedForDownload = emptySet()
                                    isMultiSelectMode = false
                                },
                                enabled = selectedForDownload.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Tải (${selectedForDownload.size})", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (selectedForDownload.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onMarkChaptersRead(selectedForDownload.toList())
                                        selectedForDownload = emptySet()
                                        isMultiSelectMode = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text("Đánh dấu đã đọc", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = {
                                        onMarkChaptersUnread(selectedForDownload.toList())
                                        selectedForDownload = emptySet()
                                        isMultiSelectMode = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text("Chưa đọc", style = MaterialTheme.typography.labelSmall)
                                }
                                if (selectedForDownload.size == 1) {
                                    OutlinedButton(
                                        onClick = {
                                            onMarkReadUpTo(selectedForDownload.first(), navChapters)
                                            selectedForDownload = emptySet()
                                            isMultiSelectMode = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                    ) {
                                        Text("Đọc đến đây", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Loading chapters
        if (isChaptersLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                }
            }
        } else if (chaptersError != null) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "⚠️ Không thể tải danh sách chương:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = chaptersError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (chapters.isEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "Không tìm thấy chương cho ngôn ngữ \"$selectedLanguageDisplay\".",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // Show available languages from manga metadata
                    val availLangs = remember(manga.id) {
                        manga.attributes.availableTranslatedLanguages
                            ?.filterNotNull()
                            ?.mapNotNull { code ->
                                LanguagePreference.supportedLanguages.firstOrNull { it.code == code }
                            }
                            ?: emptyList()
                    }
                    if (availLangs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Ngôn ngữ có thể có chương:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            availLangs.forEach { lang ->
                                SuggestionChip(
                                    onClick = { onSetLanguage(lang) },
                                    label = {
                                        Text(
                                            text = "${lang.flag} ${lang.displayName}",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Volume selector row (only when volumes exist)
            if (hasVolumes && volumeKeys.size > 1) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // "Tất cả" chip
                        item {
                            FilterChip(
                                selected = selectedVolume == null,
                                onClick = { onVolumeSelect(null) },
                                label = { Text("Tất cả", style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                        items(volumeKeys) { volKey ->
                            val label = if (volKey.isBlank()) "?" else "Vol.$volKey"
                            FilterChip(
                                selected = selectedVolume == volKey,
                                onClick = { onVolumeSelect(volKey) },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }

            items(filteredChapters, key = { it.id }) { chapter ->
                val isSelected = chapter.id in selectedForDownload
                ChapterItem(
                    chapter = chapter,
                    isRead = chapter.id in readChapterIds,
                    isDownloaded = chapter.id in downloadedMap,
                    isDownloading = chapter.id in downloadingIds,
                    isSelectionMode = isMultiSelectMode,
                    isSelected = isSelected,
                    onDownloadClick = {
                        if (chapter.id in downloadedMap) {
                            DownloadManager.deleteChapter(chapter.id)
                        } else if (chapter.id !in downloadingIds) {
                            ChapterDownloadWorker.enqueue(
                                context = context,
                                chapterId = chapter.id,
                                chapterTitle = chapter.attributes.getDisplayTitle(),
                                mangaId = manga.id,
                                mangaTitle = manga.attributes.getTitle(),
                                dataSaver = AppPreferences.dataSaver
                            )
                        }
                    },
                    onClick = {
                        if (isMultiSelectMode) {
                            selectedForDownload = if (isSelected) {
                                selectedForDownload - chapter.id
                            } else {
                                selectedForDownload + chapter.id
                            }
                            return@ChapterItem
                        }
                        ChapterNavigationManager.setChapterList(
                            list = navChapters.map { c ->
                                c.toChapterInfo()
                            },
                            clickedChapterId = chapter.id,
                            mangaId = manga.id,
                            mangaTitle = manga.attributes.getTitle(),
                            mangaTags = manga.attributes.tags?.mapNotNull { it.attributes?.getName() }.orEmpty()
                        )
                        ReadingHistoryManager.saveEntry(
                            ReadingHistoryEntry(
                                mangaId = manga.id,
                                mangaTitle = manga.attributes.getTitle(),
                                coverUrl = coverUrl,
                                chapterId = chapter.id,
                                chapterTitle = chapter.attributes.getDisplayTitle(),
                                totalPages = chapter.attributes.pages
                            )
                        )
                        onChapterClick(chapter.id, chapter.attributes.getDisplayTitle())
                    },
                    onLongClick = {
                        if (!isMultiSelectMode) {
                            chapterContextMenuTarget = chapter
                        }
                    },
                    onGroupClick = { groupId, groupName ->
                        onGroupClick(groupId, groupName)
                    }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
private fun ContinueReadingCard(
    chapterTitle: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tiếp tục đọc",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = chapterTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Tiếp tục",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}


@Composable
private fun MdListSelectionDialog(
    mangaId: String,
    userLists: List<MdListData>,
    isLoading: Boolean,
    error: String?,
    onToggleList: (String) -> Unit,
    onCreateList: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateInline by remember { mutableStateOf(false) }
    var newListName by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm vào danh sách") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    when {
                        isLoading && userLists.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        error != null -> {
                            Text(error, color = MaterialTheme.colorScheme.error)
                        }
                        userLists.isEmpty() -> {
                            Text("Bạn chưa có danh sách nào.")
                        }
                        else -> {
                            LazyColumn {
                                items(userLists) { list ->
                                    val isInList = list.relationships
                                        .any { it.type == "manga" && it.id == mangaId }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleList(list.id) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isInList,
                                            onCheckedChange = { onToggleList(list.id) }
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = list.attributes.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                if (showCreateInline) {
                    OutlinedTextField(
                        value = newListName,
                        onValueChange = { newListName = it },
                        label = { Text("Tên danh sách mới") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = isPublic, onCheckedChange = { isPublic = it })
                            Text("Công khai", style = MaterialTheme.typography.bodySmall)
                        }
                        Row {
                            TextButton(onClick = { showCreateInline = false }) { Text("Hủy") }
                            Button(
                                onClick = {
                                    onCreateList(newListName, if (isPublic) "public" else "private")
                                    newListName = ""
                                    isPublic = false
                                    showCreateInline = false
                                },
                                enabled = newListName.isNotBlank()
                            ) {
                                Text("Tạo")
                            }
                        }
                    }
                } else {
                    TextButton(onClick = { showCreateInline = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tạo danh sách mới")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Xong") }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterItem(
    chapter: ChapterData,
    isRead: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onDownloadClick: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onGroupClick: (groupId: String, groupName: String) -> Unit = { _, _ -> }
) {
    val uploaderDisplay = chapter.getUploaderDisplay()
    val groupRel = chapter.relationships.firstOrNull { it.type == "scanlation_group" }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        color = if (isRead)
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else
            MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // Title row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = chapter.attributes.getDisplayTitle(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                        color = if (isRead)
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        else
                            MaterialTheme.colorScheme.onSurface
                    )
                    if (isRead) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Đã đọc",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                // Uploader / scanlation group + date row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (uploaderDisplay != null) {
                        val gId = groupRel?.id
                        val gName = groupRel?.attributes?.name
                        Text(
                            text = "👤 $uploaderDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .then(
                                    if (gId != null && !gName.isNullOrBlank()) {
                                        Modifier.clickable { onGroupClick(gId, gName) }
                                    } else Modifier
                                )
                        )
                    }
                    chapter.attributes.publishAt?.let { date ->
                        Text(
                            text = date.take(10),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${chapter.attributes.pages}tr",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() }
                )
            } else {
                IconButton(
                    onClick = onDownloadClick
                ) {
                    when {
                        isDownloading -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        isDownloaded -> Icon(
                            imageVector = Icons.Default.DownloadDone,
                            contentDescription = "Đã tải (nhấn để xóa)",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    else -> Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Tải xuống đọc offline",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
}

@Composable
private fun RatingPickerDialog(
    currentRating: Int?,
    onSelectRating: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableIntStateOf(currentRating ?: 8) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chấm điểm truyện") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "$selected / 10 ⭐",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = selected.toFloat(),
                    onValueChange = { selected = it.toInt().coerceIn(1, 10) },
                    valueRange = 1f..10f,
                    steps = 8
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("1 (Rất tệ)", style = MaterialTheme.typography.labelSmall)
                    Text("10 (Tuyệt vời)", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSelectRating(selected) }) {
                Text("Gửi đánh giá")
            }
        },
        dismissButton = {
            Row {
                if (currentRating != null) {
                    TextButton(
                        onClick = { onSelectRating(null) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Xóa")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        }
    )
}

@Composable
private fun CoverGalleryDialog(
    mangaId: String,
    mangaTitle: String,
    covers: List<CoverData>,
    isLoading: Boolean,
    onSaveCover: (url: String, volLabel: String) -> Unit,
    onShareCover: (url: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCover by remember { mutableStateOf<CoverData?>(null) }

    if (selectedCover != null) {
        val cover = selectedCover!!
        val fullUrl = "https://uploads.mangadex.org/covers/$mangaId/${cover.attributes.fileName}"
        val volLabel = cover.attributes.volume?.let { "Vol.$it" } ?: "Bìa"
        AlertDialog(
            onDismissRequest = { selectedCover = null },
            title = { Text("$mangaTitle • $volLabel", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = fullUrl,
                        contentDescription = volLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    if (!cover.attributes.description.isNullOrBlank()) {
                        Text(
                            text = cover.attributes.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { onSaveCover(fullUrl, volLabel) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Lưu ảnh")
                        }
                        OutlinedButton(
                            onClick = { onShareCover(fullUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Chia sẻ")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedCover = null }) { Text("Đóng") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thư viện ảnh bìa") },
        text = {
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 440.dp)) {
                when {
                    isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    covers.isEmpty() -> Text(
                        "Không có ảnh bìa nào.",
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(covers, key = { it.id }) { cover ->
                                val thumbUrl = buildCoverUrl(mangaId, cover.attributes.fileName, 256)
                                val volLabel = cover.attributes.volume?.let { "Vol.$it" } ?: "Không rõ tập"
                                Card(
                                    onClick = { selectedCover = cover },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Box {
                                        AsyncImage(
                                            model = thumbUrl,
                                            contentDescription = volLabel,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(2f / 3f)
                                        )
                                        Surface(
                                            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                        ) {
                                            Text(
                                                text = volLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = androidx.compose.ui.graphics.Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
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

