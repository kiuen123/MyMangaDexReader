package com.example.mymangadexreader.ui.screens.secret

import android.app.Activity
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.request.ImageRequest
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.SecretBookmark
import com.example.mymangadexreader.data.secret.SecretBookmarkManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import com.example.mymangadexreader.ui.reader.PageImageActionsHelper
import com.example.mymangadexreader.ui.reader.PageReadingMode
import com.example.mymangadexreader.ui.reader.ReaderSettingSwitchRow
import com.example.mymangadexreader.ui.reader.ReaderWindowEffect
import com.example.mymangadexreader.ui.reader.ReaderSettingsBottomSheet
import com.example.mymangadexreader.ui.reader.ScrollReadingMode
import com.example.mymangadexreader.ui.reader.rememberGalleryPermission
import com.example.mymangadexreader.ui.viewmodel.ReadingMode
import com.example.mymangadexreader.ui.viewmodel.secret.SecretReaderViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretReaderScreen(
    galleryId: Long,
    initialPage: Int = -1,
    onBack: () -> Unit,
    onLockExit: () -> Unit,
    viewModel: SecretReaderViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val imageLoader = remember(context) { NhentaiImageLoader.get(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCloudflareDialog by remember { mutableStateOf(false) }
    var longPressedPage by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val withGalleryPermission = rememberGalleryPermission()

    LaunchedEffect(galleryId, initialPage) {
        viewModel.loadGallery(galleryId, initialPage)
    }

    ReaderWindowEffect(brightness = uiState.readerBrightness, keepScreenOn = uiState.keepScreenOn)

    DisposableEffect(uiState.showControls, view) {
        val window = (context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        if (insetsController != null) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (uiState.showControls) {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(uiState.volumeKeyNavigation, view) {
        val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event ->
            if (!uiState.volumeKeyNavigation) return@OnUnhandledKeyEventListenerCompat false
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        viewModel.goToNextPage(); true
                    }
                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        viewModel.goToPrevPage(); true
                    }
                    else -> false
                }
            } else if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
            ) {
                true
            } else {
                false
            }
        }
        ViewCompat.addOnUnhandledKeyEventListener(view, listener)
        onDispose { ViewCompat.removeOnUnhandledKeyEventListener(view, listener) }
    }

    // Preload next 3 pages into isolated NhentaiImageLoader
    LaunchedEffect(uiState.currentPage, uiState.pages) {
        if (uiState.pages.isEmpty()) return@LaunchedEffect
        val start = (uiState.currentPage + 1).coerceAtMost(uiState.pages.size)
        val end = (uiState.currentPage + 3).coerceAtMost(uiState.pages.size - 1)
        for (i in start..end) {
            imageLoader.enqueue(ImageRequest.Builder(context).data(uiState.pages[i]).build())
        }
    }

    if (showCloudflareDialog) {
        NhentaiCloudflareWebViewDialog(
            onDismiss = { showCloudflareDialog = false },
            onCompleted = {
                showCloudflareDialog = false
                viewModel.loadGallery(galleryId, initialPage)
            }
        )
    }

    if (longPressedPage != null) {
        val (pageNum, pageUrl) = longPressedPage!!
        val pageIndex = pageNum - 1
        val bookmarks by SecretBookmarkManager.bookmarksFlow.collectAsStateWithLifecycle()
        val existingBookmark = remember(bookmarks, uiState.galleryId, pageIndex) {
            bookmarks.firstOrNull { it.galleryId == uiState.galleryId && it.pageIndex == pageIndex }
        }
        var noteText by remember(uiState.galleryId, pageIndex) {
            mutableStateOf(existingBookmark?.note.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { longPressedPage = null },
            title = { Text("Trang $pageNum") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.galleryId > 0L) {
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it.take(200) },
                            label = { Text("Ghi chú (không bắt buộc)") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (existingBookmark == null) {
                            Button(
                                onClick = {
                                    SecretBookmarkManager.save(
                                        SecretBookmark(
                                            galleryId = uiState.galleryId,
                                            pageIndex = pageIndex,
                                            title = uiState.title.ifBlank { "#${uiState.galleryId}" },
                                            coverUrl = uiState.coverUrl,
                                            note = noteText
                                        )
                                    )
                                    longPressedPage = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã đánh dấu trang $pageNum")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Đánh dấu trang")
                            }
                        } else {
                            Button(
                                onClick = {
                                    SecretBookmarkManager.save(
                                        existingBookmark.copy(
                                            title = uiState.title.ifBlank { existingBookmark.title },
                                            coverUrl = uiState.coverUrl.ifBlank { existingBookmark.coverUrl },
                                            note = noteText
                                        )
                                    )
                                    longPressedPage = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã lưu ghi chú")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Lưu ghi chú")
                            }
                            OutlinedButton(
                                onClick = {
                                    SecretBookmarkManager.delete(existingBookmark)
                                    longPressedPage = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã bỏ đánh dấu trang $pageNum")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.BookmarkRemove, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Bỏ đánh dấu")
                            }
                        }
                        HorizontalDivider()
                    }
                    if (uiState.allowSaveToGallery) {
                        FilledTonalButton(
                            onClick = {
                                longPressedPage = null
                                withGalleryPermission {
                                    scope.launch {
                                        val res = PageImageActionsHelper.savePageToGallery(
                                            context = context,
                                            imageUrl = pageUrl,
                                            chapterTitle = "g_${uiState.galleryId}",
                                            pageNumber = pageNum,
                                            imageLoader = imageLoader,
                                            filePrefix = "vault",
                                            picturesSubdir = "PrivateVault"
                                        )
                                        snackbarHostState.showSnackbar(
                                            if (res.isSuccess) "Đã lưu trang $pageNum"
                                            else "Lưu thất bại: ${res.exceptionOrNull()?.localizedMessage}"
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Lưu ảnh vào thư viện")
                        }
                    } else {
                        Text(
                            text = "Lưu ảnh về máy đang tắt để bảo vệ quyền riêng tư (có thể bật trong Cài đặt trình đọc).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            longPressedPage = null
                            SecretModeManager.suppressNextAutoLock()
                            scope.launch {
                                val res = PageImageActionsHelper.sharePageImage(
                                    context = context,
                                    imageUrl = pageUrl,
                                    pageNumber = pageNum,
                                    imageLoader = imageLoader
                                )
                                if (res.isFailure) {
                                    snackbarHostState.showSnackbar(
                                        "Chia sẻ thất bại: ${res.exceptionOrNull()?.localizedMessage}"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Chia sẻ ảnh")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressedPage = null }) { Text("Đóng") }
            }
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsBottomSheet(
            readingMode = uiState.readingMode,
            readingDirection = uiState.readingDirection,
            doublePageSpread = uiState.doublePageSpread,
            autoCropBorders = uiState.autoCropBorders,
            hasMangaId = false,
            perMangaSettingsEnabled = false,
            dataSaver = false,
            keepScreenOn = uiState.keepScreenOn,
            volumeKeyNavigation = uiState.volumeKeyNavigation,
            blueLightFilter = uiState.blueLightFilter,
            readerBrightness = uiState.readerBrightness,
            autoScrollSpeed = uiState.autoScrollSpeed,
            onTogglePerMangaSettings = {},
            onToggleReadingMode = viewModel::toggleReadingMode,
            onToggleReadingDirection = viewModel::toggleReadingDirection,
            onToggleDoublePageSpread = viewModel::toggleDoublePageSpread,
            onToggleAutoCropBorders = viewModel::toggleAutoCropBorders,
            onToggleDataSaver = {},
            onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
            onToggleVolumeKeyNav = viewModel::toggleVolumeKeyNavigation,
            onToggleBlueLightFilter = viewModel::toggleBlueLightFilter,
            onBrightnessChange = viewModel::setReaderBrightness,
            onAutoScrollSpeedChange = viewModel::setAutoScrollSpeed,
            showDataSaverOption = false,
            showReportOption = false,
            onDismiss = { showSettingsSheet = false },
            extraContent = {
                ReaderSettingSwitchRow(
                    title = "Cho phép lưu ảnh về thư viện máy",
                    subtitle = "Tắt mặc định để không để lộ ảnh trong thư viện thiết bị",
                    checked = uiState.allowSaveToGallery,
                    onCheckedChange = { viewModel.toggleAllowSaveToGallery() }
                )
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            uiState.isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            uiState.error != null -> {
                SecretErrorState(
                    message = uiState.error ?: "Lỗi tải trang",
                    isCloudflareBlocked = uiState.isCloudflareBlocked,
                    onRetry = { viewModel.loadGallery(galleryId, initialPage) },
                    onOpenCloudflare = { showCloudflareDialog = true },
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            uiState.pages.isEmpty() -> {
                Text(
                    text = "Không tìm thấy trang nào.",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            uiState.readingMode == ReadingMode.SCROLL -> {
                key(uiState.galleryId) {
                    ScrollReadingMode(
                        pages = uiState.pages,
                        currentPage = uiState.currentPage,
                        autoScrollEnabled = uiState.autoScrollEnabled,
                        autoScrollSpeed = uiState.autoScrollSpeed,
                        autoCropBorders = uiState.autoCropBorders,
                        hasNextChapter = false,
                        nextChapterTitle = "",
                        commentThreadId = null,
                        commentRepliesCount = 0,
                        onOpenComments = {},
                        onPageChange = viewModel::setCurrentPage,
                        onToggleControls = viewModel::toggleControls,
                        onLongPressPage = { pageNum, url -> longPressedPage = pageNum to url },
                        onNextChapter = {},
                        imageLoader = imageLoader
                    )
                }
            }
            else -> {
                key(uiState.galleryId, uiState.doublePageSpread) {
                    PageReadingMode(
                        pages = uiState.pages,
                        currentPage = uiState.currentPage,
                        readingDirection = uiState.readingDirection,
                        doublePageSpread = uiState.doublePageSpread,
                        autoCropBorders = uiState.autoCropBorders,
                        hasNextChapter = false,
                        nextChapterTitle = "",
                        commentThreadId = null,
                        commentRepliesCount = 0,
                        onOpenComments = {},
                        onPageChange = viewModel::setCurrentPage,
                        onToggleControls = viewModel::toggleControls,
                        onLongPressPage = { pageNum, url -> longPressedPage = pageNum to url },
                        onNextChapter = {},
                        imageLoader = imageLoader
                    )
                }
            }
        }

        if (uiState.blueLightFilter) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x2EFF9800))
            )
        }

        AnimatedVisibility(
            visible = uiState.showControls,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = uiState.title.ifBlank { "#$galleryId" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.pages.isNotEmpty()) {
                            Text(
                                text = "Trang ${uiState.currentPage + 1} / ${uiState.pages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
                    }
                },
                actions = {
                    if (uiState.readingMode == ReadingMode.SCROLL && uiState.pages.isNotEmpty()) {
                        IconButton(onClick = viewModel::toggleAutoScroll) {
                            Icon(
                                imageVector = if (uiState.autoScrollEnabled) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                contentDescription = "Tự động cuộn",
                                tint = if (uiState.autoScrollEnabled) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                    IconButton(onClick = viewModel::toggleReadingMode) {
                        Icon(
                            imageVector = if (uiState.readingMode == ReadingMode.SCROLL) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.ViewStream,
                            contentDescription = "Đổi chế độ đọc",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(Icons.Default.Tune, contentDescription = "Cài đặt", tint = Color.White)
                    }
                    IconButton(onClick = {
                        SecretModeManager.lock(context)
                        onLockExit()
                    }) {
                        Icon(Icons.Default.Lock, contentDescription = "Khóa ngay", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.82f),
                    titleContentColor = Color.White
                )
            )
        }

        AnimatedVisibility(
            visible = uiState.showControls && uiState.pages.isNotEmpty(),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = viewModel::goToPrevPage,
                        enabled = uiState.currentPage > 0
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBackIos,
                            contentDescription = "Trang trước",
                            tint = if (uiState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Trang ${uiState.currentPage + 1} / ${uiState.pages.size}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (uiState.pages.size > 1) {
                            Slider(
                                value = uiState.currentPage.toFloat(),
                                onValueChange = { viewModel.setCurrentPage(it.roundToInt()) },
                                valueRange = 0f..(uiState.pages.size - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = viewModel::goToNextPage,
                        enabled = uiState.currentPage < uiState.pages.size - 1
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = "Trang sau",
                            tint = if (uiState.currentPage < uiState.pages.size - 1) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp)
        )
    }
}
