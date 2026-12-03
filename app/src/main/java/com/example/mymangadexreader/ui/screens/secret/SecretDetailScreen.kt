package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.secret.NhentaiCommentDto
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.NhentaiTagDto
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.data.secret.SecretFavoritesManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.data.secret.SecretReadingStatus
import com.example.mymangadexreader.ui.screens.formatRelativeTime
import com.example.mymangadexreader.ui.viewmodel.secret.SecretDetailViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SecretDetailScreen(
    galleryId: Long,
    onBack: () -> Unit,
    onOpenReader: (galleryId: Long, initialPage: Int) -> Unit,
    onOpenGallery: (Long) -> Unit,
    onOpenTag: (tagId: Long, tagName: String) -> Unit,
    onLockExit: () -> Unit,
    viewModel: SecretDetailViewModel = viewModel()
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { NhentaiImageLoader.get(context) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteArtists by SecretFavoritesManager.favoriteArtistsFlow.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showCommentsSheet by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showCloudflareDialog by remember { mutableStateOf(false) }
    var tagToBlacklist by remember { mutableStateOf<NhentaiTagDto?>(null) }
    var showAllPreviews by remember { mutableStateOf(false) }

    LaunchedEffect(galleryId) {
        viewModel.loadGallery(galleryId)
    }

    LaunchedEffect(uiState.actionMessage) {
        val msg = uiState.actionMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearActionMessage()
    }

    if (showCloudflareDialog) {
        NhentaiCloudflareWebViewDialog(
            onDismiss = { showCloudflareDialog = false },
            onCompleted = {
                showCloudflareDialog = false
                viewModel.loadGallery(galleryId, forceRefresh = true)
            }
        )
    }

    tagToBlacklist?.let { tag ->
        val isArtistTag = tag.type.equals("artist", ignoreCase = true)
        val isAlreadyFavArtist = isArtistTag && favoriteArtists.any {
            (tag.id > 0L && it.tagId == tag.id) || it.name.equals(tag.name, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { tagToBlacklist = null },
            title = { Text(tag.name) },
            text = {
                Text(
                    if (isArtistTag) "Bạn muốn lưu tác giả này vào danh sách yêu thích trên máy hay thêm vào Blacklist?"
                    else "Thêm \"${tag.name}\" vào Blacklist tài khoản nHentai?"
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isArtistTag) {
                        Button(onClick = {
                            tagToBlacklist = null
                            val added = SecretFavoritesManager.toggleFavoriteArtist(tag.id, tag.name)
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (added) "Đã lưu tác giả \"${tag.name}\" trên máy"
                                    else "Đã bỏ tác giả \"${tag.name}\""
                                )
                            }
                        }) {
                            Text(if (isAlreadyFavArtist) "Bỏ lưu tác giả" else "Lưu tác giả")
                        }
                    }
                    TextButton(onClick = {
                        tagToBlacklist = null
                        viewModel.addTagToBlacklist(tag.id, tag.name)
                    }) { Text("Chặn") }
                }
            },
            dismissButton = {
                TextButton(onClick = { tagToBlacklist = null }) { Text("Hủy") }
            }
        )
    }

    if (showCollectionDialog && uiState.gallery != null) {
        AddToCollectionDialog(
            galleryId = galleryId,
            collections = uiState.collections,
            onToggleCollection = viewModel::toggleInCollection,
            onCreateAndAdd = viewModel::createAndAddCollection,
            onDismiss = { showCollectionDialog = false }
        )
    }

    if (showCommentsSheet) {
        CommentsBottomSheet(
            comments = uiState.comments,
            isLoggedIn = uiState.isLoggedIn,
            isPosting = uiState.isPostingComment,
            onPostComment = viewModel::postComment,
            onDismiss = { showCommentsSheet = false }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.gallery?.displayTitle() ?: "#$galleryId",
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
                    IconButton(onClick = { viewModel.loadGallery(galleryId, forceRefresh = true) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                    }
                    IconButton(onClick = {
                        SecretModeManager.lock(context)
                        onLockExit()
                    }) {
                        Icon(Icons.Default.Lock, contentDescription = "Khóa ngay")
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
                uiState.isLoading && uiState.gallery == null -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.error != null && uiState.gallery == null -> {
                    SecretErrorState(
                        message = uiState.error ?: "Lỗi tải thông tin",
                        isCloudflareBlocked = uiState.isCloudflareBlocked,
                        onRetry = { viewModel.loadGallery(galleryId, forceRefresh = true) },
                        onOpenCloudflare = { showCloudflareDialog = true },
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                uiState.gallery != null -> {
                    val gallery = uiState.gallery!!
                    val thumbs = remember(gallery) { gallery.thumbnailUrls() }
                    val visibleThumbs = if (showAllPreviews) thumbs else thumbs.take(16)
                    val groupedTags = remember(gallery.tags) {
                        gallery.tags.groupBy { (it.type ?: "tag").lowercase() }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Header Cover + Metadata
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                AsyncImage(
                                    model = gallery.coverUrl(),
                                    imageLoader = imageLoader,
                                    contentDescription = gallery.displayTitle(),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(125.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = gallery.displayTitle(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val subTitle = gallery.fullTitle()
                                    if (subTitle != gallery.displayTitle()) {
                                        Text(
                                            text = subTitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "#${gallery.id} • ${gallery.effectiveNumPages()} trang",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if ((gallery.numFavorites ?: 0) > 0) {
                                        Text(
                                            text = "♥ ${formatCompactCount(gallery.numFavorites ?: 0)} lượt thích",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    gallery.uploadDate?.let { ts ->
                                        val dateStr = remember(ts) {
                                            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                                                .format(Date(ts * 1000L))
                                        }
                                        Text(
                                            text = "Đăng ngày: $dateStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Action Buttons
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onOpenReader(gallery.id, uiState.savedPage) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (uiState.savedPage > 0) "Đọc tiếp (Trang ${uiState.savedPage + 1})"
                                        else "Đọc ngay (${gallery.effectiveNumPages()} trang)"
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = viewModel::toggleFavorite,
                                        enabled = !uiState.isTogglingFavorite,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (uiState.isFavorite) "Đã thích" else "Yêu thích")
                                    }
                                    OutlinedButton(
                                        onClick = { showCollectionDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Bộ sưu tập")
                                    }
                                    OutlinedButton(onClick = { showCommentsSheet = true }) {
                                        Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("${uiState.comments.size}")
                                    }
                                }

                                // Reading status chips
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    SecretReadingStatus.entries.forEach { st ->
                                        val selected = uiState.readingStatus == st
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                viewModel.setReadingStatus(if (selected) null else st)
                                            },
                                            label = { Text("${st.emoji} ${st.display}") }
                                        )
                                    }
                                }
                            }
                        }

                        // Grouped Tags
                        if (groupedTags.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Thẻ phân loại", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val order = listOf("parody", "character", "tag", "artist", "group", "language", "category")
                                    val sortedGroups = groupedTags.entries.sortedBy {
                                        val idx = order.indexOf(it.key)
                                        if (idx >= 0) idx else 99
                                    }
                                    sortedGroups.forEach { (typeKey, tagList) ->
                                        Text(
                                            text = tagGroupLabel(typeKey),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            tagList.forEach { tag ->
                                                val isFavArtist = typeKey == "artist" && favoriteArtists.any {
                                                    (tag.id > 0L && it.tagId == tag.id) || it.name.equals(tag.name, ignoreCase = true)
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier.combinedClickable(
                                                        onClick = { onOpenTag(tag.id, tag.name) },
                                                        onLongClick = { tagToBlacklist = tag }
                                                    )
                                                ) {
                                                    val baseLabel = if (tag.count > 0) "${tag.name} (${formatCompactCount(tag.count)})" else tag.name
                                                    Text(
                                                        text = if (isFavArtist) "❤️ $baseLabel" else baseLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Page Thumbnails Preview
                        if (visibleThumbs.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Xem trước trang (${thumbs.size})",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (thumbs.size > 16) {
                                            TextButton(onClick = { showAllPreviews = !showAllPreviews }) {
                                                Text(if (showAllPreviews) "Thu gọn" else "Xem tất cả")
                                            }
                                        }
                                    }
                                    val chunked = visibleThumbs.chunked(4)
                                    chunked.forEachIndexed { rowIdx, rowUrls ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowUrls.forEachIndexed { colIdx, thumbUrl ->
                                                val pageIdx = rowIdx * 4 + colIdx
                                                AsyncImage(
                                                    model = thumbUrl,
                                                    imageLoader = imageLoader,
                                                    contentDescription = "Trang ${pageIdx + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(2f / 3f)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable { onOpenReader(gallery.id, pageIdx) }
                                                )
                                            }
                                            repeat(4 - rowUrls.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Related Galleries
                        if (uiState.relatedGalleries.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Truyện liên quan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(uiState.relatedGalleries, key = { it.id }) { rel ->
                                            Box(modifier = Modifier.width(136.dp)) {
                                                SecretGalleryCard(
                                                    item = rel.toSummary(),
                                                    onClick = { onOpenGallery(rel.id) }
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

private fun tagGroupLabel(typeKey: String): String = when (typeKey.lowercase()) {
    "parody" -> "Parodies"
    "character" -> "Nhân vật"
    "tag" -> "Thể loại / Tags"
    "artist" -> "Tác giả (Artists)"
    "group" -> "Nhóm (Groups)"
    "language" -> "Ngôn ngữ"
    "category" -> "Danh mục"
    else -> typeKey.replaceFirstChar { it.uppercase() }
}

@Composable
private fun AddToCollectionDialog(
    galleryId: Long,
    collections: List<SecretCollection>,
    onToggleCollection: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm vào bộ sưu tập", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                collections.forEach { col ->
                    val checked = col.items.any { it.id == galleryId }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleCollection(col.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleCollection(col.id) })
                        Text("${col.name} (${col.items.size})", modifier = Modifier.weight(1f))
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Tạo bộ sưu tập mới") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            onCreateAndAdd(newName)
                            newName = ""
                        }
                    ) { Text("Tạo") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsBottomSheet(
    comments: List<NhentaiCommentDto>,
    isLoggedIn: Boolean,
    isPosting: Boolean,
    onPostComment: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Bình luận (${comments.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            if (isLoggedIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Viết bình luận...") },
                        maxLines = 3,
                        enabled = !isPosting,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = draft.isNotBlank() && !isPosting,
                        onClick = {
                            onPostComment(draft)
                            draft = ""
                        }
                    ) {
                        if (isPosting) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi")
                    }
                }
            } else {
                Text(
                    "Nhập Auth Token ở Hồ sơ để gửi bình luận.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            if (comments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Chưa có bình luận nào", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(comments, key = { it.id }) { comment ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = comment.poster?.username ?: "Ẩn danh",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    comment.postDate?.let { ts ->
                                        Text(
                                            text = formatRelativeTime(ts * 1000L),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(comment.body, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
